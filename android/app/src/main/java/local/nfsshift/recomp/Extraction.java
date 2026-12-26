package local.nfsshift.recomp;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.system.ErrnoException;
import android.system.Os;
import android.system.StructStatVfs;
import android.text.format.Formatter;
import android.util.Log;

import java.io.EOFException;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.ClosedByInterruptException;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Takes the game out of a disc image and puts it into a folder. Remembers what it works on, so that it can go on after a
 * stop, also when the app was closed.
 *
 * <p>It can use up the image, for devices without space for both. Then it copies the files from the end of the image and
 * cuts off what is copied. The idea is from HatchZip, https://github.com/xevrion/hatchzip.
 */
final class Extraction {
    /** The game goes into a folder with this name, inside the one the player chooses. */
    private static final String FOLDER = "game";
    /** The program's name until everything is there, because a folder counts as the game as soon as it has the program. */
    private static final String PART = GameFiles.PROGRAM + ".part";
    /** So much is copied at once. */
    private static final int STEP = 1 << 23;
    /** So much stays free, for the device to go on working. */
    private static final long SPARE = 1 << 28;

    private static final String IMAGE = "image";
    private static final String MARK = "mark";
    private static final String INDEX = "index";
    private static final String PLACE = "place";
    private static final String USES_UP = "usesUp";
    private static final String IS_CUT = "isCut";

    private final Context context;
    private final ContentResolver resolver;
    private final GameFiles files;
    private final SharedPreferences store;

    /** How many bytes are extracted, of how many, and how many files are still to do. */
    volatile long done;
    volatile long total = 1;
    volatile int filesLeft;

    /** The folder the player chose, and what is in the one of the game. That itself has an empty path. */
    private Uri tree;
    private SortedMap<String, GameFiles.Item> there;

    Extraction(Context context, GameFiles files) {
        this.context = context;
        this.files = files;
        resolver = context.getContentResolver();
        store = context.getSharedPreferences("extraction", Context.MODE_PRIVATE);
    }

    /** Whether the player chose a disc image that is not extracted yet. */
    boolean hasImage() {
        return store.contains(IMAGE);
    }

    /** Whether run() can go on without begin(). */
    boolean isBegun() {
        return store.contains(PLACE);
    }

    /** Whether the disc image is cut shorter on the way, and deleted at the end. */
    boolean usesUpImage() {
        return store.getBoolean(USES_UP, false);
    }

    /** Whether a part of the disc image is gone already. */
    boolean isCut() {
        return store.getBoolean(IS_CUT, false);
    }

    /**
     * Looks whether a file is an image of the right disc, and remembers it.
     *
     * @param modes The flags of the intent with the permissions for the file.
     * @return What is wrong with it, or null.
     */
    String check(Uri image, int modes) {
        try (FileInputStream stream = open(image, "r")) {
            FileChannel channel = stream.getChannel();
            SortedMap<String, DiscImage.Item> disc = DiscImage.list(channel);
            if (disc.isEmpty()) {
                return "The file you chose is not a disc image for the Xbox 360. If it is a .zip, .rar or .7z file, unpack "
                        + "that first.";
            }
            DiscImage.Item program = disc.get(GameFiles.PROGRAM);
            if (program == null
                    || !GameFiles.isRightProgram(DiscImage.read(channel, program.start, GameFiles.HEADER).array())) {
                return "The ISO file you chose has another game, or another version of it. The app runs only with the "
                        + "European disc of Need for Speed: SHIFT.";
            }
            resolver.takePersistableUriPermission(image, modes);
            store.edit().clear().putString(IMAGE, image.toString()).putLong(MARK, DiscImage.getMark(channel))
                    .putString(INDEX, DiscImage.toText(disc.values())).commit();
            return null;
        } catch (EOFException e) {
            Log.w("nfsshift", "disc image is cut off", e);
            return "The end of the ISO file you chose is missing. Copy it to this device again.";
        } catch (IOException | RuntimeException e) {
            Log.w("nfsshift", "cannot read disc image", e);
            return "The ISO file you chose cannot be read. Copy it to the storage of this device first.";
        }
    }

    /**
     * Remembers where the game goes. The extraction itself is run().
     *
     * @param modes The flags of the intent with the permissions for the folder.
     */
    void begin(Uri folder, int modes, boolean usesUpImage) {
        resolver.takePersistableUriPermission(folder, modes);
        store.edit().putString(PLACE, folder.toString()).putBoolean(USES_UP, usesUpImage).commit();
    }

    /** Gives the disc image back. */
    void forget() {
        Uri image = Uri.parse(store.getString(IMAGE, ""));
        store.edit().clear().commit();
        resolver.releasePersistableUriPermission(image,
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    }

    /**
     * Copies what is not in the folder yet. Can take minutes. Interrupt the thread to stop it.
     *
     * @return Why it is not finished, or null.
     */
    String run() {
        Uri image = Uri.parse(store.getString(IMAGE, ""));
        try (FileInputStream stream = open(image, usesUpImage() ? "rw" : "r")) {
            if (DiscImage.getMark(stream.getChannel()) != store.getLong(MARK, 0)) {
                return "The ISO file is not the one you chose before.";
            }
            tree = Uri.parse(store.getString(PLACE, ""));
            GameFiles.Item top = findFolder();
            there = files.listAll(tree, top.id);
            there.put("", top);
            SortedMap<String, DiscImage.Item> disc = DiscImage.fromText(store.getString(INDEX, ""));
            GameFiles.Item program = there.get(GameFiles.PROGRAM);
            if (program == null) {
                DiscImage.Item from = disc.remove(GameFiles.PROGRAM);
                disc.put(PART, new DiscImage.Item(PART, from.start, from.size));
            } else if (program.size >= GameFiles.HEADER && !files.isRightProgram(tree, program)) {
                store.edit().remove(PLACE).commit();
                return "The folder you chose has another version of the game in it. Choose a different folder.";
            }

            List<DiscImage.Item> left = new ArrayList<>();
            long length = stream.getChannel().size();
            long all = 0;
            long missing = 0;
            for (DiscImage.Item from : disc.values()) {
                GameFiles.Item to = there.get(from.path);
                if (from.size < 0) {
                    if (to == null) {
                        create(from.path, Document.MIME_TYPE_DIR);
                    }
                    continue;
                }
                all += from.size;
                // After a loss of power, a file can have its size but not its bytes. So what is still in the image is copied
                // again before that is cut.
                if (to == null || to.size != from.size || usesUpImage() && from.start + from.size <= length) {
                    missing += from.size;
                    left.add(from);
                }
            }
            total = all;
            done = all - missing;
            left.sort(Comparator.comparingLong(item -> item.start));
            for (; !left.isEmpty(); left.remove(left.size() - 1)) {
                filesLeft = left.size();
                String problem = copyLast(left, stream);
                if (problem != null) {
                    return problem;
                }
            }

            GameFiles.Item part = there.get(PART);
            if (part != null) {
                Uri renamed = DocumentsContract.renameDocument(resolver, getUri(part), GameFiles.PROGRAM);
                if (renamed == null) {
                    throw new IOException("cannot rename " + PART);
                }
                try (ParcelFileDescriptor file = resolver.openFileDescriptor(renamed, "rw")) {
                    file.getFileDescriptor().sync();  // The new name too has to be there before the image goes.
                }
            }
            files.remember(tree, top.id);
            if (usesUpImage()) {
                store.edit().clear().commit();
                delete(image, stream);
            } else {
                forget();
            }
            return null;
        } catch (ClosedByInterruptException e) {
            return "Stopped.";
        } catch (FileNotFoundException e) {
            Log.w("nfsshift", "cannot open", e);
            return "The ISO file or the folder cannot be opened. Put it back where it was, or cancel and choose again.";
        } catch (IOException | ErrnoException | RuntimeException e) {
            Log.w("nfsshift", "cannot extract", e);
            return "Stopped by an error: " + e;
        }
    }

    /** Where the game goes: a folder of its own in the chosen one, or that itself if it has the game or a part of it. */
    private GameFiles.Item findFolder() throws IOException {
        String id = DocumentsContract.getTreeDocumentId(tree);
        GameFiles.Item chosen = new GameFiles.Item(id, "", Document.MIME_TYPE_DIR, 0);
        List<GameFiles.Item> items = files.list(tree, chosen.id);
        if (GameFiles.find(items, GameFiles.PROGRAM) != null || GameFiles.find(items, GameFiles.DATA) != null) {
            return chosen;
        }
        there = new TreeMap<>();
        there.put("", chosen);
        GameFiles.Item folder = GameFiles.find(items, FOLDER);
        return folder != null ? folder : create(FOLDER, Document.MIME_TYPE_DIR);
    }

    /** Creates a file or folder in one that is there. */
    private GameFiles.Item create(String path, String type) throws IOException {
        int end = path.lastIndexOf('\\');
        String name = path.substring(end + 1);
        GameFiles.Item folder = there.get(path.substring(0, Math.max(0, end)));
        Uri created = DocumentsContract.createDocument(resolver, getUri(folder), type, name);
        if (created == null) {
            throw new IOException("cannot create " + path);
        }
        GameFiles.Item item = new GameFiles.Item(DocumentsContract.getDocumentId(created), name, type, 0);
        there.put(path, item);
        return item;
    }

    /**
     * Copies the last of the files that are left. What comes after it in the image is copied already.
     *
     * @return Why that is not possible, or null.
     */
    private String copyLast(List<DiscImage.Item> left, FileInputStream image) throws IOException, ErrnoException {
        DiscImage.Item from = left.get(left.size() - 1);
        GameFiles.Item to = there.get(from.path);
        if (to == null) {
            to = create(from.path, "application/octet-stream");
        }
        FileChannel channel = image.getChannel();
        try (FileOutputStream stream = new ParcelFileDescriptor.AutoCloseOutputStream(
                resolver.openFileDescriptor(getUri(to), "wt"))) {
            long length = channel.size();
            long end = DiscImage.getEnd(left);
            if (end > length) {
                return "The ISO file is too short for what is missing in the folder. Copy it to this device again.";
            }
            // Cutting the image makes room for the game only on the same storage. Android can show that as two file systems
            // with different numbers, but the size is the same.
            StructStatVfs space = Os.fstatvfs(stream.getFD());
            boolean makesRoom = usesUpImage() && space.f_blocks == Os.fstatvfs(image.getFD()).f_blocks;
            long missing = DiscImage.getNeed(left, makesRoom ? length : 0) + SPARE - space.f_bavail * space.f_frsize;
            if (missing > 0) {
                if (!isCut()) {
                    store.edit().remove(PLACE).commit();  // The player can choose anew.
                }
                return "There is not enough free space. Free " + Formatter.formatShortFileSize(context, missing) + " more"
                        + (usesUpImage() ? "." : ", or do not keep the ISO file.");
            }
            if (usesUpImage() && end < length) {
                if (!isCut()) {
                    store.edit().putBoolean(IS_CUT, true).commit();
                }
                Os.ftruncate(image.getFD(), end);
            }
            for (long copied = 0; copied < from.size;) {
                long most = Math.min(STEP, from.size - copied);
                long count = channel.transferTo(from.start + copied, most, stream.getChannel());
                if (count == 0) {
                    throw new EOFException("the ISO file ends too early");
                }
                copied += count;
                done += count;
            }
            stream.getFD().sync();  // The next cut can take away the only other copy.
        }
        return null;
    }

    private void delete(Uri image, FileInputStream stream) {
        try {
            Os.ftruncate(stream.getFD(), 0);
            DocumentsContract.deleteDocument(resolver, image);
        } catch (IOException | ErrnoException | RuntimeException e) {
            Log.w("nfsshift", "cannot delete disc image", e);
        }
    }

    private Uri getUri(GameFiles.Item item) {
        return DocumentsContract.buildDocumentUriUsingTree(tree, item.id);
    }

    private FileInputStream open(Uri image, String mode) throws IOException {
        return new ParcelFileDescriptor.AutoCloseInputStream(resolver.openFileDescriptor(image, mode));
    }
}
