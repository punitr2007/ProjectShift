package local.nfsshift.recomp;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.util.Log;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * The player's copy of the game: a folder they chose with Android's picker, which is read where it is, or one that was
 * copied into the app with adb.
 */
final class GameFiles {
    static final String PROGRAM = "default.xex";
    static final String DATA = "PakFiles";
    /** So much of the program is needed to tell which version it is. */
    static final int HEADER = 0x8000;

    /** The digest of the code in the European disc's default.xex. The app has that code in it and runs with no other. */
    private static final String DIGEST = "542e1e2a94291e2196488bae5e1b40c1fa501762";

    private static final String KEY = "game";

    private final Context context;
    private final ContentResolver resolver;
    private final SharedPreferences store;

    /** One file or folder. */
    static final class Item {
        final String id;
        final String name;
        final boolean isFolder;
        final long size;

        Item(String id, String name, String type, long size) {
            this.id = id;
            this.name = name;
            isFolder = Document.MIME_TYPE_DIR.equals(type);
            this.size = isFolder ? -1 : size;
        }
    }

    GameFiles(Context context) {
        this.context = context;
        resolver = context.getContentResolver();
        store = context.getSharedPreferences("options", Context.MODE_PRIVATE);
    }

    /** The folder the player chose, null for none. */
    Uri getFolder() {
        String folder = store.getString(KEY, null);
        return folder == null ? null : Uri.parse(folder);
    }

    /** The path of the chosen folder, such as /storage/emulated/0/Shift/game. Null for none. */
    String getPlace() {
        Uri folder = getFolder();
        if (folder == null) {
            return null;
        }
        String id = DocumentsContract.getDocumentId(folder);  // Such as primary:Shift/game, or 1A2B-3C4D:Shift on an SD card.
        int colon = id.indexOf(':');
        String path = id.substring(colon + 1);
        if (path.startsWith("/")) {
            return path;
        }
        String own = Environment.getExternalStorageDirectory().getPath();
        if (!"com.android.externalstorage.documents".equals(folder.getAuthority())) {
            // Chosen through the list Downloads, which has only numbers.
            return own + "/" + Environment.DIRECTORY_DOWNLOADS + "/…/" + getName(folder);
        }
        String volume = id.substring(0, Math.max(colon, 0));
        return (volume.equals("primary") ? own : volume.equals("home") ? own + "/" + Environment.DIRECTORY_DOCUMENTS
                : "/storage/" + volume) + "/" + path;
    }

    private String getName(Uri document) {
        try (Cursor row = resolver.query(document, new String[] {Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            return row != null && row.moveToFirst() ? row.getString(0) : "";
        } catch (RuntimeException e) {
            return "";  // It is gone.
        }
    }

    /** A copy in the app's own folders, null for none. */
    File getCopy() {
        for (File root : new File[] {context.getFilesDir(), context.getExternalFilesDir(null)}) {
            File game = new File(root, "game");
            if (new File(game, PROGRAM).canRead()) {
                return game;
            }
        }
        return null;
    }

    /** Whether the chosen folder can be read now. It may have been moved, or be on a card that is not there. */
    boolean isFolderThere() {
        Uri folder = getFolder();
        return folder != null && find(list(folder, DocumentsContract.getDocumentId(folder)), PROGRAM) != null;
    }

    boolean isThere() {
        return isFolderThere() || getCopy() != null;
    }

    /**
     * Looks for the game in what the player chose, also one folder further down, and remembers it.
     *
     * @return What is wrong with it, or null.
     */
    String choose(Uri tree) {
        String id = DocumentsContract.getTreeDocumentId(tree);
        List<Item> items = list(tree, id);
        Item program = find(items, PROGRAM);
        for (Item item : new ArrayList<>(items)) {
            if (program == null && item.isFolder) {
                id = item.id;
                items = list(tree, id);
                program = find(items, PROGRAM);
            }
        }
        if (program == null) {
            return "The folder you chose has no default.xex.";
        }
        if (find(items, DATA) == null) {
            return "The folder you chose has default.xex but not PakFiles. Copy everything from the disc.";
        }
        try {
            if (!isRightProgram(tree, program)) {
                return "The folder you chose has another version of the game. The app runs only with the European disc.";
            }
        } catch (IOException | RuntimeException e) {
            Log.w("nfsshift", "cannot read " + PROGRAM, e);
            return "The default.xex in the folder you chose cannot be read. It may not be copied completely.";
        }
        remember(tree, id);
        return null;
    }

    /** Takes a folder in the tree for the game. */
    void remember(Uri tree, String id) {
        resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        store.edit().putString(KEY, DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()).commit();
    }

    boolean isRightProgram(Uri tree, Item program) throws IOException {
        byte[] header = new byte[HEADER];
        try (DataInputStream stream = new DataInputStream(
                resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, program.id)))) {
            stream.readFully(header);
        }
        return isRightProgram(header);
    }

    /** Whether a program that begins like this is from the European disc. */
    static boolean isRightProgram(byte[] header) throws IOException {
        ByteBuffer words = ByteBuffer.wrap(header);
        if (words.getInt(0) != 0x58455832) {  // "XEX2"
            throw new IOException("not an Xbox 360 program");
        }
        StringBuilder digest = new StringBuilder();
        int security = words.getInt(16);
        for (int i = 0; i < 20; ++i) {
            digest.append(String.format("%02x", words.get(security + 0x114 + i)));
        }
        return DIGEST.equals(digest.toString());
    }

    /**
     * Gives the chosen folder to the game, which is about to start.
     *
     * @return False when there is none, or it cannot be read.
     */
    boolean giveToGame() {
        if (!isFolderThere()) {
            return false;
        }
        Uri folder = getFolder();
        SortedMap<String, Item> items = listAll(folder, DocumentsContract.getDocumentId(folder));
        setDocuments(items.keySet().toArray(new String[0]),
                items.values().stream().map(item -> item.id).toArray(String[]::new),
                items.values().stream().mapToLong(item -> item.size).toArray());
        Thread opener = new Thread(() -> openWanted(folder), "Game files");
        opener.setDaemon(true);
        opener.start();
        return true;
    }

    /** Everything in a folder by its path in there, which has backslashes. A folder comes before what is in it. */
    SortedMap<String, Item> listAll(Uri tree, String id) {
        SortedMap<String, Item> items = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        addAll(tree, id, "", items);
        return items;
    }

    private void addAll(Uri folder, String id, String path, SortedMap<String, Item> items) {
        for (Item item : list(folder, id)) {
            items.put(path + item.name, item);
            if (item.isFolder) {
                addAll(folder, item.id, path + item.name + "\\", items);
            }
        }
    }

    /** Opens documents for the game as long as it runs. */
    private void openWanted(Uri folder) {
        while (true) {
            String id = awaitWanted();
            int descriptor = -1;
            try (ParcelFileDescriptor document = resolver.openFileDescriptor(
                    DocumentsContract.buildDocumentUriUsingTree(folder, id), "r")) {
                // Not detachFd() on the document itself: that keeps hold of Android's file provider, and when Android ends
                // the provider to free memory, it ends the game with it.
                descriptor = ParcelFileDescriptor.dup(document.getFileDescriptor()).detachFd();
            } catch (IOException | RuntimeException e) {
                Log.w("nfsshift", "cannot open " + id, e);
            }
            setOpened(descriptor);
        }
    }

    /** What is in a folder, nothing when it cannot be read. */
    List<Item> list(Uri tree, String id) {
        List<Item> items = new ArrayList<>();
        String[] columns = {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE};
        try (Cursor rows = resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), columns, null, null,
                null)) {
            while (rows != null && rows.moveToNext()) {
                items.add(new Item(rows.getString(0), rows.getString(1), rows.getString(2), rows.getLong(3)));
            }
        } catch (RuntimeException e) {
            Log.w("nfsshift", "cannot list " + id, e);
        }
        return items;
    }

    static Item find(List<Item> items, String name) {
        for (Item item : items) {
            if (name.equalsIgnoreCase(item.name)) {
                return item;
            }
        }
        return null;
    }

    /** Every file and folder of the game. A path has backslashes and comes after that of its folder, whose size is -1. */
    private static native void setDocuments(String[] paths, String[] ids, long[] sizes);

    /** Waits until the game wants a document, and returns its id. */
    private static native String awaitWanted();

    /** The answer to awaitWanted: a file descriptor that the game closes, or -1. */
    private static native void setOpened(int descriptor);
}
