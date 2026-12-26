package local.nfsshift.recomp;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.zip.CRC32;

/** Finds the files in an image of an Xbox 360 disc. */
final class DiscImage {
    private static final int SECTOR = 2048;
    /** Here, counted from the start of the game, are the mark and the place of the top folder. */
    private static final int DESCRIPTOR = 32 * SECTOR;
    private static final String MARK = "MICROSOFT*XBOX*MEDIA";
    /** Where the game can start. Most discs have a part for DVD players before it. The same places as in the SDK. */
    private static final long[] STARTS = {0, 0xFB20, 0x20600, 0x2080000, 0xFD90000};
    private static final int FOLDER = 0x10;
    /** Far more than a disc has. A damaged image could otherwise go on forever. */
    private static final int MOST_ITEMS = 100_000;
    private static final int LONGEST_PATH = 255;
    private static final int LARGEST_TABLE = 1 << 25;

    /** One file or folder. */
    static final class Item {
        /** With backslashes. */
        final String path;
        /** The position in the image. */
        final long start;
        /** In bytes, -1 for a folder. */
        final long size;

        Item(String path, long start, long size) {
            this.path = path;
            this.start = start;
            this.size = size;
        }
    }

    private DiscImage() {
    }

    /**
     * Every file and folder of the game by its path. A folder comes before what is in it.
     *
     * @return Nothing when this is no image of such a disc.
     * @throws EOFException When the end of the image is missing.
     */
    static SortedMap<String, Item> list(FileChannel image) throws IOException {
        SortedMap<String, Item> items = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        long start = findStart(image);
        if (start >= 0) {
            ByteBuffer descriptor = read(image, start + DESCRIPTOR, SECTOR);
            addFolder(image, start, "", descriptor.getInt(20), descriptor.getInt(24), items);
        }
        return items;
    }

    /** A number that differs from disc to disc. It stays the same when the end of the image is cut off. */
    static long getMark(FileChannel image) throws IOException {
        CRC32 sum = new CRC32();
        long start = findStart(image);
        if (start >= 0) {
            sum.update(read(image, start + DESCRIPTOR, SECTOR));
        }
        return sum.getValue();
    }

    private static long findStart(FileChannel image) throws IOException {
        for (long start : STARTS) {
            if (start + DESCRIPTOR + SECTOR <= image.size()
                    && MARK.equals(getText(read(image, start + DESCRIPTOR, MARK.length()), 0, MARK.length()))) {
                return start;
            }
        }
        return -1;
    }

    /** Reads a folder's table. Its entries are a binary tree: each has the places of two others, 0 for none. */
    private static void addFolder(FileChannel image, long start, String folder, int sector, int size,
            SortedMap<String, Item> items) throws IOException {
        if (size < 0 || size > LARGEST_TABLE) {
            throw new IOException("damaged table of " + folder);
        }
        ByteBuffer table = read(image, start + Integer.toUnsignedLong(sector) * SECTOR, size);
        Deque<Integer> places = new ArrayDeque<>();
        if (size > 0) {
            places.push(0);
        }
        while (!places.isEmpty()) {
            int at = places.pop();
            int left = Short.toUnsignedInt(table.getShort(at));
            int right = Short.toUnsignedInt(table.getShort(at + 2));
            if (left == 0xFFFF) {
                continue;  // Filler, the table of an empty folder.
            }
            int itemSector = table.getInt(at + 4);
            int itemSize = table.getInt(at + 8);
            boolean isFolder = (table.get(at + 12) & FOLDER) != 0;
            String name = getText(table, at + 14, Byte.toUnsignedInt(table.get(at + 13)));
            String path = folder + name;
            Item item = new Item(path, start + Integer.toUnsignedLong(itemSector) * SECTOR,
                    isFolder ? -1 : Integer.toUnsignedLong(itemSize));
            if (!name.matches("[^/\\\\\\p{Cntrl}]+") || path.length() > LONGEST_PATH || items.size() == MOST_ITEMS
                    || items.put(path, item) != null) {
                throw new IOException("damaged entry in " + folder);
            }
            if (isFolder) {
                addFolder(image, start, path + "\\", itemSector, itemSize, items);
            } else if (item.start + item.size > image.size()) {
                throw new EOFException(path + " is missing");
            }
            if (left != 0) {
                places.push(left * 4);
            }
            if (right != 0) {
                places.push(right * 4);
            }
        }
    }

    /** Up to where the image is needed for some files. */
    static long getEnd(Collection<Item> files) {
        return files.stream().mapToLong(file -> file.start + file.size).max().orElse(0);
    }

    /**
     * How much free space it takes to copy files.
     *
     * @param files In the order of their places in the image. The last one is copied first.
     * @param length The length of the image if it is cut to getEnd() before each file, 0 if it is kept.
     */
    static long getNeed(List<Item> files, long length) {
        long[] ends = new long[files.size()];
        long end = 0;
        for (int i = 0; i < ends.length; ++i) {
            end = Math.max(end, files.get(i).start + files.get(i).size);
            ends[i] = end;
        }
        long need = 0;
        long written = 0;
        for (int i = ends.length - 1; i >= 0; --i) {
            written += files.get(i).size;
            need = Math.max(need, length == 0 ? written : written - (length - ends[i]));
        }
        return need;
    }

    /** Without a line break at the end, as Android's preferences would add blanks after that. */
    static String toText(Collection<Item> items) {
        return items.stream().map(item -> item.start + " " + item.size + " " + item.path).collect(Collectors.joining("\n"));
    }

    static SortedMap<String, Item> fromText(String text) {
        SortedMap<String, Item> items = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String line : text.split("\n")) {
            String[] parts = line.split(" ", 3);
            items.put(parts[2], new Item(parts[2], Long.parseLong(parts[0]), Long.parseLong(parts[1])));
        }
        return items;
    }

    private static String getText(ByteBuffer bytes, int at, int length) {
        return new String(bytes.array(), at, length, StandardCharsets.ISO_8859_1);
    }

    static ByteBuffer read(FileChannel image, long position, int size) throws IOException {
        ByteBuffer bytes = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        while (bytes.hasRemaining()) {
            if (image.read(bytes, position + bytes.position()) < 0) {
                throw new EOFException();
            }
        }
        bytes.flip();
        return bytes;
    }
}
