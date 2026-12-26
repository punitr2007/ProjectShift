package local.nfsshift.recomp;

import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Checks the reader of disc images on a PC, in the folder of the app:
 * <pre>
 * javac -d out/tests app/src/main/java/local/nfsshift/recomp/DiscImage.java tests/DiscImageTest.java
 * java -cp out/tests local.nfsshift.recomp.DiscImageTest [real.iso folder-with-its-files]
 * </pre>
 */
final class DiscImageTest {
    private static final int SECTOR = 2048;
    /** Where the game starts on a disc of the XGD3 kind. */
    private static final long START = 0x2080000;

    public static void main(String[] args) throws IOException {
        testNeed();
        Path file = Files.createTempFile("disc", ".iso");
        try {
            testSmallImage(file);
            testNoImage(file);
        } finally {
            Files.delete(file);
        }
        if (args.length == 2) {
            testRealImage(Path.of(args[0]), Path.of(args[1]));
        }
        System.out.println("PASS");
    }

    private static void testSmallImage(Path file) throws IOException {
        try (RandomAccessFile image = new RandomAccessFile(file.toFile(), "rw")) {
            ByteBuffer descriptor = table();
            descriptor.put("MICROSOFT*XBOX*MEDIA".getBytes(StandardCharsets.ISO_8859_1)).putInt(40).putInt(SECTOR);
            write(image, 32, descriptor);
            // The top: default.xex with PakFiles on its right, which has Empty on its left.
            ByteBuffer top = table();
            addEntry(top, 0, 0, 8, 50, 5, 0x80, "default.xex");
            addEntry(top, 32, 16, 0, 41, SECTOR, 0x90, "PakFiles");
            addEntry(top, 64, 0, 24, 0, 0, 0x90, "Empty");
            addEntry(top, 96, 0, 0, 42, SECTOR, 0x90, "Filler");
            write(image, 40, top);
            ByteBuffer pak = table();
            addEntry(pak, 0, 0, 0, 51, 3000, 0x80, "cars.bff");
            write(image, 41, pak);
            ByteBuffer filler = table();
            while (filler.hasRemaining()) {
                filler.put((byte) 0xFF);
            }
            write(image, 42, filler);
            write(image, 50, table().put("hello".getBytes(StandardCharsets.ISO_8859_1)));
            image.setLength(START + 51 * SECTOR + 3000);

            Map<String, DiscImage.Item> items = DiscImage.list(image.getChannel());
            check(List.copyOf(items.keySet()).equals(List.of("default.xex", "Empty", "Filler", "PakFiles", "PakFiles\\cars.bff")),
                    "wrong files: " + items.keySet());
            check(items.get("pakfiles").size == -1 && items.get("Empty").size == -1, "a folder has a size");
            check(items.get("PakFiles\\cars.bff").size == 3000, "wrong size");
            DiscImage.Item program = items.get("default.xex");
            byte[] text = DiscImage.read(image.getChannel(), program.start, (int) program.size).array();
            check(new String(text, StandardCharsets.ISO_8859_1).equals("hello"), "wrong place");

            String index = DiscImage.toText(items.values());
            check(index.equals(DiscImage.toText(DiscImage.fromText(index).values())), "text and back");
            check(index.equals(index.trim()), "blanks around the text");

            // Damage, each time in an image that is right otherwise. First an entry that comes after itself.
            addEntry(top, 32, 8, 0, 41, SECTOR, 0x90, "PakFiles");
            write(image, 40, top);
            expect(IOException.class, image.getChannel());
            addEntry(top, 32, 16, 0, 41, SECTOR, 0x90, "PakFiles");
            addEntry(top, 0, 0, 8, 50, 5, 0x80, "../bad.file");
            write(image, 40, top);
            expect(IOException.class, image.getChannel());
            addEntry(top, 0, 0, 8, 50, 5, 0x80, "default.xex");
            write(image, 40, top);
            // A folder that is inside itself.
            addEntry(pak, 0, 0, 0, 41, SECTOR, 0x90, "cars.bff");
            write(image, 41, pak);
            expect(IOException.class, image.getChannel());
            addEntry(pak, 0, 0, 0, 51, 3000, 0x80, "cars.bff");
            write(image, 41, pak);
            check(DiscImage.list(image.getChannel()).size() == 5, "not repaired");
            long mark = DiscImage.getMark(image.getChannel());
            image.setLength(image.length() - 1);
            check(mark != 0 && mark == DiscImage.getMark(image.getChannel()), "cutting changed the mark");
            expect(EOFException.class, image.getChannel());
        }
    }

    private static void testNeed() {
        // Files of 10, 30 and 20 bytes, with gaps, and 5 bytes after them.
        List<DiscImage.Item> files = List.of(new DiscImage.Item("a", 100, 10), new DiscImage.Item("b", 115, 30),
                new DiscImage.Item("c", 150, 20));
        check(DiscImage.getEnd(files) == 170 && DiscImage.getEnd(List.of()) == 0, "wrong end");
        check(DiscImage.getNeed(files, 0) == 60, "needs all when the image is kept");
        // Cut to 170, 20 written: 15 more. Cut to 145, 50 written: 20 more. Cut to 110, 60 written: 5 less.
        check(DiscImage.getNeed(files, 175) == 20, "wrong need");
        // Two entries for the same bytes: these have to stay until both are copied.
        List<DiscImage.Item> twice = List.of(new DiscImage.Item("a", 100, 10), new DiscImage.Item("b", 100, 10));
        check(DiscImage.getNeed(twice, 110) == 20, "cut too early");
    }

    private static void testNoImage(Path file) throws IOException {
        for (int size : new int[] {0, 100, 200000}) {
            Files.write(file, new byte[size]);
            try (FileChannel image = FileChannel.open(file)) {
                check(DiscImage.list(image).isEmpty() && DiscImage.getMark(image) == 0, "found files in no image");
            }
        }
    }

    /** Compares names, sizes, and the first and last bytes with files that another program extracted. */
    private static void testRealImage(Path image, Path folder) throws IOException {
        List<String> expected = new ArrayList<>();
        try (var paths = Files.walk(folder)) {
            paths.filter(path -> !path.equals(folder)).forEach(path -> expected.add(
                    folder.relativize(path).toString().replace('/', '\\')));
        }
        expected.sort(String.CASE_INSENSITIVE_ORDER);
        try (FileChannel channel = FileChannel.open(image)) {
            Map<String, DiscImage.Item> items = DiscImage.list(channel);
            check(expected.equals(List.copyOf(items.keySet())), "other files than in " + folder);
            for (Map.Entry<String, DiscImage.Item> entry : items.entrySet()) {
                DiscImage.Item item = entry.getValue();
                Path path = folder.resolve(entry.getKey().replace('\\', '/'));
                check(Files.isDirectory(path) == (item.size < 0), "folder or not: " + path);
                if (item.size > 0) {
                    try (FileChannel other = FileChannel.open(path)) {
                        check(other.size() == item.size, "size of " + path);
                        int length = (int) Math.min(item.size, 65536);
                        for (long at : new long[] {0, item.size - length}) {
                            check(DiscImage.read(channel, item.start + at, length).equals(DiscImage.read(other, at, length)),
                                    "bytes of " + path);
                        }
                    }
                }
            }
            System.out.println(items.size() + " files and folders are the same");
            List<DiscImage.Item> files = new ArrayList<>(items.values());
            files.removeIf(item -> item.size < 0);
            files.sort(Comparator.comparingLong(item -> item.start));
            System.out.println("free space needed: " + DiscImage.getNeed(files, 0) + " bytes, or "
                    + DiscImage.getNeed(files, channel.size()) + " when the image is cut");
        }
    }

    private static ByteBuffer table() {
        return ByteBuffer.allocate(SECTOR).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static void addEntry(ByteBuffer table, int at, int left, int right, int sector, int size, int attributes,
            String name) {
        table.position(at);
        table.putShort((short) left).putShort((short) right).putInt(sector).putInt(size).put((byte) attributes)
                .put((byte) name.length()).put(name.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static void write(RandomAccessFile image, int sector, ByteBuffer bytes) throws IOException {
        image.seek(START + (long) sector * SECTOR);
        image.write(bytes.array());
    }

    private static void expect(Class<? extends IOException> kind, FileChannel image) {
        try {
            DiscImage.list(image);
        } catch (IOException e) {
            check(e.getClass() == kind, "wrong exception: " + e);
            return;
        }
        check(false, "no exception");
    }

    private static void check(boolean isRight, String otherwise) {
        if (!isRight) {
            throw new AssertionError(otherwise);
        }
    }
}
