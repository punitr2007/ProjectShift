package local.nfsshift.recomp;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.util.DisplayMetrics;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;

/** What helps to find a fault, in one text file: the device, the settings, how the app ended, and the last logs. */
final class Report {
    /** The logs of so many starts of the game. */
    private static final int LOGS = 3;
    /** What is kept of a long log. Its beginning tells about the GPU, its end about the fault. */
    static final int HEAD = 16 << 10;
    static final int TAIL = 256 << 10;

    final Uri uri;
    final String name;

    private Report(Uri uri, String name) {
        this.uri = uri;
        this.name = name;
    }

    /** Writes a report into the Download folder. */
    static Report save(Context context) throws IOException {
        String name = "ProjectShift-report-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".txt";
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        byte[] text = collect(context);
        Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new IOException("no Download folder");
        }
        try (OutputStream stream = context.getContentResolver().openOutputStream(uri)) {
            stream.write(text);
        }
        return new Report(uri, name);
    }

    /** One line about the device and the app. */
    static String getDevice(Context context) {
        try {
            return "ProjectShift " + context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName + ", "
                    + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);  // This app is installed.
        }
    }

    private static byte[] collect(Context context) throws IOException {
        ByteArrayOutputStream report = new ByteArrayOutputStream();
        ActivityManager manager = context.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        manager.getMemoryInfo(memory);
        DisplayMetrics screen = context.getResources().getDisplayMetrics();
        Options options = new Options(context);
        GameFiles files = new GameFiles(context);
        add(report, getDevice(context) + " (API " + Build.VERSION.SDK_INT + ", " + Build.DISPLAY + ")");
        add(report, "Chip: " + Build.HARDWARE + (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? " " + Build.SOC_MODEL : ""));
        Gpu gpu = new Gpu();
        add(report, "GPU: " + gpu.name + (gpu.isSupported() ? "" : ", not supported, lacks " + gpu.missing));
        add(report, "Memory: " + (memory.totalMem >> 20) + " MB, free " + (memory.availMem >> 20) + " MB, Android ends apps below "
                + (memory.threshold >> 20) + " MB");
        add(report, "Free storage: " + (context.getFilesDir().getUsableSpace() >> 20) + " MB");
        add(report, "Heat: level " + context.getSystemService(PowerManager.class).getCurrentThermalStatus() + " of 6");
        add(report, "Screen: " + screen.widthPixels + "x" + screen.heightPixels);
        add(report, "Game: " + (files.isFolderThere() ? "in a folder" : files.getCopy() != null ? "inside the app" : "not there"));
        add(report, "Settings: " + String.join(" ", options.getArguments()));
        add(report, "Measured speed: " + options.getSpeed());

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            add(report, "\n===== How the app ended, last first");
            for (ApplicationExitInfo end : manager.getHistoricalProcessExitReasons(null, 0, 10)) {
                add(report, end.toString());
            }
        }

        File[] logs = new File(context.getExternalFilesDir(null), "config/nfs_shift/logs").listFiles();
        if (logs != null) {
            Arrays.sort(logs, Comparator.comparingLong(File::lastModified).reversed());
            for (File log : Arrays.copyOf(logs, Math.min(logs.length, LOGS))) {
                add(report, "\n===== " + log.getName());
                report.write(shorten(Files.readAllBytes(log.toPath())));
            }
        }

        // An app gets only its own lines here, with those of its crashes. The game's own log is above already.
        add(report, "\n===== Warnings and crashes in Android's log");
        Process logcat = new ProcessBuilder("logcat", "-d", "-v", "threadtime", "-b", "main,crash", "*:W")
                .redirectErrorStream(true).start();
        try (InputStream lines = logcat.getInputStream()) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buffer = new byte[1 << 16];
            for (int count = lines.read(buffer); count >= 0; count = lines.read(buffer)) {
                all.write(buffer, 0, count);
            }
            report.write(shorten(all.toByteArray()));
        }
        return report.toByteArray();
    }

    /** The beginning and the end of a long text. */
    static byte[] shorten(byte[] text) {
        if (text.length <= HEAD + TAIL) {
            return text;
        }
        byte[] cut = ("\n[" + (text.length - HEAD - TAIL) + " bytes left out]\n").getBytes(StandardCharsets.UTF_8);
        byte[] result = Arrays.copyOf(text, HEAD + cut.length + TAIL);
        System.arraycopy(cut, 0, result, HEAD, cut.length);
        System.arraycopy(text, text.length - TAIL, result, HEAD + cut.length, TAIL);
        return result;
    }

    private static void add(ByteArrayOutputStream report, String line) throws IOException {
        report.write((line + "\n").getBytes(StandardCharsets.UTF_8));
    }
}
