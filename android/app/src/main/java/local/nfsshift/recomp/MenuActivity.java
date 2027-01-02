package local.nfsshift.recomp;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.text.format.Formatter;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.nio.file.Files;
import java.util.Scanner;

/** The first screen: start the game, change its settings, measure the phone. Works with touch and with a gamepad. */
public final class MenuActivity extends Activity {
    /** A pit garage: painted wall, chalk on the board, and the red of the kerbs. The dial has the racing line's colours. */
    static final int WALL = 0xFF26343B;
    static final int PANEL = 0xFF33464F;
    static final int CHALK = 0xFFEDF1EE;
    static final int WORN = 0xFFB4C2C4;
    static final int KERB = 0xFFD8352A;
    static final int SLOW = 0xFFF2B233;
    static final int FAST = 0xFF9CCB3B;
    /** Tall and narrow, like the numbers of the game's own display. */
    static final Typeface NARROW = Typeface.create("sans-serif-condensed", Typeface.BOLD);

    private static final int CHOOSE_FOLDER = 1;
    private static final int CHOOSE_IMAGE = 2;
    private static final int CHOOSE_PLACE = 3;
    private static final int CHOOSE_PLACE_AND_USE_UP = 4;
    /** The pages after those with options. */
    private static final int FILES = 3;
    private static final int SUPPORTED = 4;
    private static final int REPORT = 5;
    private static final int ABOUT = 6;

    private static final String SOURCE = "https://github.com/punitr2007/ProjectShift";
    private static final String UPI_ID = "punitr2007@okaxis";
    /** Also in res/drawable-nodpi/donate.png, as a QR code. */
    private static final String UPI_LINK = "upi://pay?pa=" + UPI_ID + "&pn=Punit%20Ranjan&cu=INR";

    /** The free space to extract the game: with the disc image kept, and with it used up. The game itself has 4.13 GB. */
    private static final long SPACE = 4_400_000_000L;
    private static final long LEAST_SPACE = 400_000_000;

    /** The share of the limit that is good enough. */
    private static final float NEARLY = 0.94f;

    private Options options;
    private LinearLayout rows;
    private TextView[] pages;
    private Dial dial;
    private TextView verdict;
    private int page;
    private GameFiles files;
    private boolean hasGame;
    private TextView drive;
    private TextView measure;
    /** What is wrong with what the player chose last, or what happens with it now. */
    private String notice = "";
    private Extraction extraction;
    /** Not null while the game is being extracted. */
    private Thread extracting;
    /** Where the list of folders for the game starts. */
    private Uri place = getStorage("");
    private ProgressBar bar;
    private TextView amount;
    private final Runnable showProgress = this::showProgress;
    private Gpu gpu;
    /** What the player saved last, null for none. */
    private Report report;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getResources().getBoolean(R.bool.start_in_race)) {
            startActivity(new Intent(this, GameActivity.class));
            finish();
            return;
        }
        options = new Options(this);
        files = new GameFiles(this);
        extraction = new Extraction(this, files);
        gpu = new Gpu();
        page = !gpu.isSupported() ? SUPPORTED : files.isThere() ? 0 : FILES;

        getWindow().getAttributes().layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        getWindow().setBackgroundDrawable(new ColorDrawable(WALL));
        LinearLayout root = new LinearLayout(this);
        root.setPadding(px(40), px(isLow() ? 12 : 20), px(28), px(isLow() ? 12 : 20));
        root.addView(createNavigation(), new LinearLayout.LayoutParams(px(176), ViewGroup.LayoutParams.MATCH_PARENT));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        middle.setMargins(px(24), 0, px(24), 0);
        root.addView(scroll, middle);
        root.addView(createMeasurements(), new LinearLayout.LayoutParams(px(216), ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
        if (options != null) {
            hasGame = files.isThere();
            takeResult();
            showPage(page);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (extracting != null) {
            extracting.interrupt();
        }
    }

    private void chooseFolder() {
        choose(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(DocumentsContract.EXTRA_INITIAL_URI, files.getFolder()),
                CHOOSE_FOLDER);
    }

    private void chooseImage() {
        // Any type, as not every device knows .iso files.
        choose(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(DocumentsContract.EXTRA_INITIAL_URI, getStorage("Download")), CHOOSE_IMAGE);
    }

    private void choosePlace(int request) {
        choose(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(DocumentsContract.EXTRA_INITIAL_URI, place), request);
    }

    /** A folder of the device's own storage, for the list to start in. Without it, that starts with recent files. */
    private static Uri getStorage(String folder) {
        return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:" + folder);
    }

    private void choose(Intent intent, int request) {
        try {
            startActivityForResult(intent.putExtra(Intent.EXTRA_LOCAL_ONLY, true), request);
        } catch (ActivityNotFoundException e) {
            notice = "This device has no app to choose files with.";
            showPage(FILES);
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        page = FILES;
        Uri chosen = data.getData();
        int modes = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if (request == CHOOSE_PLACE || request == CHOOSE_PLACE_AND_USE_UP) {
            place = DocumentsContract.buildDocumentUriUsingTree(chosen, DocumentsContract.getTreeDocumentId(chosen));
            extraction.begin(chosen, modes, request == CHOOSE_PLACE_AND_USE_UP);
            extract();
            return;
        }
        notice = request == CHOOSE_IMAGE ? "Looking at the ISO file…" : "Looking at the folder…";
        new Thread(() -> {
            String problem = request == CHOOSE_IMAGE ? extraction.check(chosen, modes) : files.choose(chosen);
            runOnUiThread(() -> {
                notice = problem == null ? "" : problem;
                hasGame = files.isThere();
                showPage(FILES);
            });
        }).start();
    }

    private void extract() {
        String success = extraction.usesUpImage() ? "Done. The ISO file is gone." : "Done. You can delete the ISO file now.";
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        extracting = new Thread(() -> {
            String problem = extraction.run();
            runOnUiThread(() -> {
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                extracting = null;
                notice = problem == null ? success : problem;
                hasGame = files.isThere();
                showPage(page);
            });
        });
        extracting.start();
    }

    /** RecompLauncher opens the app again for every session, also when it is still there. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    private LinearLayout createNavigation() {
        LinearLayout navigation = new LinearLayout(this);
        navigation.setOrientation(LinearLayout.VERTICAL);
        boolean isLow = isLow();
        TextView title = text("SHIFT", isLow ? 26 : 34, CHALK, NARROW);
        navigation.addView(title);
        drive = button("Drive", KERB, 0xFFFFFFFF, 24);
        drive.setOnClickListener(v -> startActivity(new Intent(this, GameActivity.class)
                .putExtra(GameActivity.EXTRA_SESSION, getIntent().getStringExtra(GameActivity.EXTRA_SESSION))));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(isLow ? 44 : 64));
        wide.setMargins(0, px(isLow ? 2 : 12), 0, px(isLow ? 6 : 16));
        navigation.addView(drive, wide);
        drive.requestFocus();
        String[] names = {"Graphics", "Controls", "Sound, language", "Game files", "Supported", "Report a problem", "About"};
        pages = new TextView[names.length];
        // What the title, the button and the margins leave is for the pages.
        int height = Math.max(px(35), Math.min(px(48), (getScreenHeight() - px(isLow ? 112 : 180)) / names.length));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < names.length; ++i) {
            final int index = i;
            pages[i] = text(names[i], 17, CHALK, Typeface.DEFAULT);
            pages[i].setGravity(Gravity.CENTER_VERTICAL);
            pages[i].setPadding(px(14), 0, px(8), 0);
            pages[i].setFocusable(true);
            pages[i].setClickable(true);
            pages[i].setOnClickListener(v -> showPage(index));
            list.addView(pages[i], new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        navigation.addView(scroll);
        return navigation;
    }

    private int getScreenHeight() {
        DisplayMetrics screen = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(screen);
        return Math.min(screen.widthPixels, screen.heightPixels);
    }

    /** Phones differ in height, and on most the list of pages needs all there is. */
    private boolean isLow() {
        return getScreenHeight() < px(440);
    }

    private LinearLayout createMeasurements() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        dial = new Dial(this);
        column.addView(dial, new LinearLayout.LayoutParams(px(208), px(188)));
        verdict = text("", 14, WORN, Typeface.DEFAULT);
        verdict.setAutoSizeTextTypeUniformWithConfiguration(8, 14, 1, TypedValue.COMPLEX_UNIT_SP);
        verdict.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams stretch = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        column.addView(verdict, stretch);
        measure = button("Measure this phone", PANEL, CHALK, 16);
        measure.setOnClickListener(v -> startActivity(new Intent(this, GameActivity.class)
                .putExtra(GameActivity.EXTRA_MEASURE, true)));
        column.addView(measure, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(48)));
        return column;
    }

    private void showPage(int index) {
        page = index;
        for (int i = 0; i < pages.length; ++i) {
            pages[i].setBackground(i == page ? new Kerb(PANEL) : focusable(0));
        }
        rows.removeAllViews();
        if (page == FILES) {
            addFiles();
        } else if (page == SUPPORTED) {
            addSupported();
        } else if (page == REPORT) {
            addReport();
        } else if (page == ABOUT) {
            addAbout();
        } else {
            if (page == 0) {
                rows.addView(new Row(null));
            }
            for (Options.Option option : new Options.Option[][] {Options.GRAPHICS, Options.CONTROLS, Options.SOUND}[page]) {
                rows.addView(new Row(option));
            }
        }
        refresh();
    }

    private void addFiles() {
        if (extracting != null) {
            addText("Extracting the game", 20, CHALK, 12);
            bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000);
            bar.setProgressTintList(ColorStateList.valueOf(KERB));
            rows.addView(bar);
            amount = addText("", 16, CHALK, 12);
            addText("Keep the app open until this is done.", 15, WORN, 16);
            addButton(rows, "Stop", PANEL, CHALK).setOnClickListener(v -> extracting.interrupt());
            showProgress();
        } else if (extraction.isBegun()) {
            addTitle("The game is not complete yet");
            boolean isCut = extraction.isCut();
            addText(isCut ? "What is extracted stays. Continue from there: a part of the ISO file is gone already, and only the "
                    + "app can still use the rest." : "What is extracted stays, and the app can continue from there.", 15, WORN,
                    16);
            LinearLayout line = addLine();
            addButton(line, "Continue", KERB, 0xFFFFFFFF).setOnClickListener(v -> {
                extract();
                showPage(FILES);
            });
            addCancel(line, isCut ? "Give up" : "Cancel");
        } else if (extraction.hasImage()) {
            long free = new StatFs(getFilesDir().getPath()).getAvailableBytes();
            addTitle("This is the right disc");
            addText("Next, tap \"Create new folder\", name it Shift and tap \"Use this folder\".", 15, WORN, 12);
            addButton(rows, "Extract and keep the ISO", free > SPACE ? KERB : PANEL, CHALK)
                    .setOnClickListener(v -> choosePlace(CHOOSE_PLACE));
            addText("Needs " + Formatter.formatShortFileSize(this, SPACE) + " of free space. This device has "
                    + Formatter.formatShortFileSize(this, free) + ".", 15, WORN, 12);
            addButton(rows, "Extract and delete the ISO", PANEL, CHALK)
                    .setOnClickListener(v -> choosePlace(CHOOSE_PLACE_AND_USE_UP));
            addText("Needs only " + Formatter.formatShortFileSize(this, LEAST_SPACE)
                    + ", as each extracted piece is cut off the ISO file. That cannot be undone.", 15, WORN, 16);
            addCancel(addLine(), "Cancel");
        } else {
            addChoices();
        }
    }

    /** The two ways to get the game into the app. */
    private void addChoices() {
        String place = hasGame && !files.isFolderThere() ? files.getCopy().getPath() : files.getPlace();
        addTitle(hasGame ? "The game is set up" : place != null ? "The game is not in its folder any more" : "Add your game");
        if (place != null) {
            addText(place, 17, CHALK, 8).setTypeface(NARROW);
        }
        addText(hasGame
                ? "The files stay where they are, and the app only reads them. If you move the folder, choose it again."
                : "You need your own Need for Speed: SHIFT disc for the Xbox 360, the European version. The app runs with no "
                + "other.", 15, WORN, 16);
        TextView extract = addButton(rows, "Extract an ISO file", hasGame ? PANEL : KERB, CHALK);
        extract.setOnClickListener(v -> chooseImage());
        if (hasGame) {
            extract.setEnabled(false);
            extract.setAlpha(0.4f);
        } else {
            extract.requestFocus();
        }
        addText(hasGame ? "Not needed, as the game is extracted already."
                : "For a disc image. The app takes the game out of it and puts it into a folder.", 15, WORN, 16);
        addButton(rows, hasGame ? "Choose another folder" : "Choose folder", PANEL, CHALK)
                .setOnClickListener(v -> chooseFolder());
        addText("For a game that is extracted already. The folder has default.xex and PakFiles in it.", 15, WORN, 0);
    }

    private void addTitle(String title) {
        addText(title, 20, CHALK, 8);
        if (!notice.isEmpty()) {
            addText(notice, 16, SLOW, 10);
        }
    }

    private void addCancel(LinearLayout parent, String label) {
        addButton(parent, label, PANEL, CHALK).setOnClickListener(v -> {
            extraction.forget();
            notice = "";
            showPage(FILES);
        });
    }

    private void showProgress() {
        rows.removeCallbacks(showProgress);
        if (extracting != null && page == FILES) {
            bar.setProgress((int) (1000 * extraction.done / extraction.total));
            amount.setText(Formatter.formatShortFileSize(this, extraction.done) + " of "
                    + Formatter.formatShortFileSize(this, extraction.total) + ", " + extraction.filesLeft + " files to go");
            rows.postDelayed(showProgress, 250);
        }
    }

    private void addSupported() {
        addText("What this app supports", 20, CHALK, 8);
        addFact("This phone", gpu.describe());
        addFact("Phones", "64-bit, with Android 10 or newer and one of these GPUs:\n"
                + "• Adreno 600 series and newer, in Snapdragon chips: supported. Tested on an iQOO Neo 10R (Adreno 735), and on a "
                + "Galaxy S21 FE (Adreno 660), which is slower.\n"
                + "• Xclipse in newer Exynos chips, and PowerVR: not tested. The line above tells whether yours can work.\n"
                + "• Mali, Immortalis and Maleoon, in most MediaTek, Google Tensor, Kirin and older Exynos chips: not supported.\n"
                + "Both tested phones have 8 GB of memory. Less may not be enough.");
        addFact("Game", "Need for Speed: SHIFT for the Xbox 360, the European (PAL) disc. Not supported: discs of other regions, the "
                + "PlayStation 3, PSP and PC versions, SHIFT 2, title updates and downloadable content.");
        addFact("Files", "An .iso file of the disc, or a folder with default.xex and PakFiles. Unpack .zip, .rar and .7z files "
                + "first.");
        addFact("Controls", "Touch, tilting the phone, or a gamepad. Gamepads were not tested with real hardware.");
        addFact("Tested so far", "The menus, the test lap and the first race of the career. Later races may have problems. Please "
                + "report them.");
    }

    private void addFact(String name, String text) {
        addText(name, 16, CHALK, 2);
        addText(text, 15, name.equals("This phone") && !gpu.isSupported() ? SLOW : WORN, 12);
    }

    private void addReport() {
        addText("Report a problem", 20, CHALK, 8);
        addText("Play until it goes wrong, then come back here. A report is a text file with the game's last logs, how the app "
                + "ended, your settings, and the model, Android version and memory of this device. It has no game files and "
                + "nothing from your accounts or other files, and it goes nowhere until you send it.", 15, WORN, 16);
        if (report == null) {
            TextView save = addButton(rows, "Save a report", KERB, 0xFFFFFFFF);
            save.setOnClickListener(v -> {
                save.setEnabled(false);
                saveReport();
            });
            return;
        }
        addText("Saved in the folder Download as", 15, WORN, 2);
        addText(report.name, 17, CHALK, 12).setTypeface(NARROW);
        LinearLayout line = addLine();
        addButton(line, "Open GitHub", KERB, 0xFFFFFFFF).setOnClickListener(v -> open(SOURCE + "/issues/new?body="
                + Uri.encode("**What went wrong?**\n\n\n**Where in the game?**\n\n\n" + Report.getDevice(this)
                        + "\n\n<!-- Attach " + report.name + " from the folder Download here. -->"), "There is no browser on this device."));
        addButton(line, "Send it another way", PANEL, CHALK).setOnClickListener(v -> startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, report.uri)
                        .putExtra(Intent.EXTRA_SUBJECT, report.name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)));
        addText("On GitHub, say what went wrong and attach the file. Everyone can read it there. You need a free account.", 15,
                WORN, 16);
        addButton(rows, "Save a new report", PANEL, CHALK).setOnClickListener(v -> saveReport());
    }

    private void saveReport() {
        new Thread(() -> {
            Report saved = null;
            try {
                saved = Report.save(this);
            } catch (java.io.IOException | RuntimeException e) {
                android.util.Log.w("nfsshift", "no report", e);
            }
            Report result = saved;
            runOnUiThread(() -> {
                report = result;
                if (result == null) {
                    Toast.makeText(this, "The report could not be saved. Is the storage full?", Toast.LENGTH_LONG).show();
                }
                showPage(page);
            });
        }).start();
    }

    private void addAbout() {
        addText("Made by Punit Ranjan", 20, CHALK, 4);
        addText("I am a student and build ProjectShift alone, in the free time my studies leave me. New versions come when I "
                + "find that time.", 15, WORN, 18);
        addText("Support my work", 20, CHALK, 8);
        LinearLayout support = addLine();
        ImageView code = new ImageView(this);
        code.setImageResource(R.drawable.donate);
        code.setContentDescription("QR code to pay " + UPI_ID);
        support.addView(code, new LinearLayout.LayoutParams(px(148), px(148)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(px(16), 0, 0, 0);
        words.addView(text("If you like the app and want to give something, you can, with any UPI app from India. You never have "
                + "to: everything in the app is free, and I go on with it either way.", 15, WORN, Typeface.DEFAULT));
        support.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        addText(UPI_ID, 20, CHALK, 8).setTypeface(NARROW);
        LinearLayout ways = addLine();
        TextView copy = addButton(ways, "Copy UPI ID", PANEL, CHALK);
        copy.setOnClickListener(v -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("UPI ID", UPI_ID));
            copy.setText("Copied");
        });
        addButton(ways, "Open UPI app", PANEL, CHALK).setOnClickListener(v -> open(UPI_LINK, "There is no UPI app on this phone."));
        addText("ProjectShift " + getString(R.string.version) + " is an unofficial fan project, not affiliated with Electronic Arts or "
                + "Slightly Mad Studios. Gifts are for my work on it, not for the game.", 13, WORN, 8);
        LinearLayout more = addLine();
        addButton(more, "Source code", PANEL, CHALK).setOnClickListener(v -> open(SOURCE, "There is no browser on this device."));
        addButton(more, "Licenses", PANEL, CHALK).setOnClickListener(v -> showLicenses());
    }

    private void open(String address, String otherwise) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, otherwise, Toast.LENGTH_LONG).show();
        }
    }

    private LinearLayout addLine() {
        LinearLayout line = new LinearLayout(this);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        place.setMargins(0, 0, 0, px(12));
        rows.addView(line, place);
        return line;
    }

    private TextView addButton(LinearLayout parent, String label, int color, int textColor) {
        TextView view = button(label, color, textColor, 16);
        view.setPadding(px(20), 0, px(20), 0);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(48));
        place.setMargins(0, 0, px(12), 0);
        parent.addView(view, place);
        return view;
    }

    private TextView addText(String text, int size, int color, int below) {
        TextView view = text(text, size, color, Typeface.DEFAULT);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        place.setMargins(0, 0, 0, px(below));
        rows.addView(view, place);
        return view;
    }

    /** The licenses of everything in the app, collected by build-apk.sh. */
    private void showLicenses() {
        rows.removeAllViews();
        try (Scanner scanner = new Scanner(getAssets().open("licenses.txt"), "UTF-8").useDelimiter("\\A")) {
            addText(scanner.next(), 12, WORN, 0);
        } catch (java.io.IOException e) {
            addText("This build came without licenses.txt.", 15, WORN, 0);
        }
    }

    private void refresh() {
        for (int i = 0; i < rows.getChildCount(); ++i) {
            if (rows.getChildAt(i) instanceof Row) {
                ((Row) rows.getChildAt(i)).refresh();
            }
        }
        for (View start : new View[] {drive, measure}) {
            start.setEnabled(hasGame && extracting == null && gpu.isSupported());
            start.setAlpha(start.isEnabled() ? 1 : 0.4f);
        }
        float expected = options.getExpectedFrameRate();
        int limit = options.getInt(Options.FRAME_RATE);
        dial.show(expected, limit);
        if (!gpu.isSupported()) {
            verdict.setText(gpu.name + " cannot run the game. See Supported.");
        } else if (expected == 0) {
            verdict.setText("Not measured yet. Measuring takes about a minute, and the car drives by itself. "
                    + "Then the best settings are chosen for you.");
        } else if (expected >= limit) {
            verdict.setText("Expected with these settings. The limit of " + limit + " should hold most of the time.");
        } else if (expected >= NEARLY * limit) {
            verdict.setText("Expected with these settings. That is close to your limit of " + limit + ".");
        } else {
            verdict.setText("Expected with these settings. Lower the resolution or the limit for a steady picture.");
        }
    }

    /** After a measurement: remembers how fast the phone is and chooses the best settings that hold their limit. */
    private void takeResult() {
        File result = GameActivity.getResultFile(this);
        if (!result.exists()) {
            return;
        }
        float average = 0;
        try (Scanner scanner = new Scanner(new String(Files.readAllBytes(result.toPath())))) {
            scanner.useLocale(java.util.Locale.ROOT);
            average = scanner.hasNextFloat() ? scanner.nextFloat() : 0;
        } catch (java.io.IOException e) {
            android.util.Log.w("nfsshift", "no result", e);
        }
        result.delete();
        if (average <= 0) {
            return;
        }
        GameActivity.setMeasuredOptions(options);
        options.setSpeed(Load.getSpeed(options, average));
        for (String limit : new String[] {"60", "40", "30"}) {
            options.set(Options.FRAME_RATE, limit);
            for (int preset = Options.PRESET_NAMES.length - 1; preset >= 0; --preset) {
                options.setPreset(preset);
                if (options.getExpectedFrameRate() >= NEARLY * Integer.parseInt(limit)) {
                    showPage(0);
                    return;
                }
            }
        }
    }

    int px(float dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private TextView text(String text, int size, int color, Typeface face) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(face);
        return view;
    }

    private TextView button(String label, int color, int textColor, int size) {
        TextView view = text(label, size, textColor, NARROW);
        view.setGravity(Gravity.CENTER);
        view.setBackground(focusable(color));
        view.setFocusable(true);
        view.setClickable(true);
        return view;
    }

    /** A plain area with a chalk outline while a gamepad or keyboard has it. */
    private StateListDrawable focusable(int color) {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(color);
        focused.setCornerRadius(px(4));
        focused.setStroke(px(2), CHALK);
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(color == 0 ? PANEL : color);
        pressed.setCornerRadius(px(4));
        pressed.setAlpha(180);
        GradientDrawable plain = new GradientDrawable();
        plain.setColor(color);
        plain.setCornerRadius(px(4));
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, pressed);
        states.addState(new int[] {android.R.attr.state_focused}, focused);
        states.addState(new int[0], plain);
        return states;
    }

    /** One setting: name and help on the left, the value between two arrows on the right. Without an option: the quality. */
    private final class Row extends LinearLayout {
        private final Options.Option option;
        private final TextView value;
        private final TextView back;
        private final TextView forward;

        Row(Options.Option option) {
            super(MenuActivity.this);
            this.option = option;
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(px(12), px(6), px(4), px(6));
            setMinimumHeight(px(60));
            setFocusable(true);
            setBackground(focusable(0));
            LinearLayout words = new LinearLayout(MenuActivity.this);
            words.setOrientation(VERTICAL);
            words.addView(text(option == null ? "Quality" : option.label, 17, CHALK, Typeface.DEFAULT));
            String help = option == null ? "Sets resolution, shadows, mirrors, reflections, blur and filter together."
                    : option.help;
            if (!help.isEmpty()) {
                words.addView(text(help, 13, WORN, Typeface.DEFAULT));
            }
            addView(words, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
            back = arrow("‹", -1);
            value = text("", 18, CHALK, NARROW);
            value.setGravity(Gravity.CENTER);
            addView(value, new LayoutParams(px(132), px(48)));
            forward = arrow("›", 1);
        }

        private TextView arrow(String sign, int by) {
            TextView view = text(sign, 28, CHALK, Typeface.DEFAULT);
            view.setGravity(Gravity.CENTER);
            view.setBackground(focusable(PANEL));
            view.setContentDescription(by < 0 ? "Lower" : "Higher");
            view.setOnClickListener(v -> step(by));
            addView(view, new LayoutParams(px(48), px(48)));
            return view;
        }

        private void step(int by) {
            if (option != null) {
                options.step(option, by);
            } else {
                int preset = options.getPreset();
                int last = Options.PRESET_NAMES.length - 1;
                options.setPreset(preset < 0 ? 1 : Math.max(0, Math.min(preset + by, last)));
            }
            MenuActivity.this.refresh();
        }

        void refresh() {
            int index = option == null ? options.getPreset() : Options.indexOf(option.values, options.get(option));
            int count = option == null ? Options.PRESET_NAMES.length : option.values.length;
            value.setText(option != null ? option.names[index] : index < 0 ? "Your own" : Options.PRESET_NAMES[index]);
            back.setAlpha(index == 0 ? 0.3f : 1);
            forward.setAlpha(index == count - 1 ? 0.3f : 1);
        }

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                int by = keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                // At the first value, left goes on to the pages.
                if (by > 0 || back.getAlpha() == 1) {
                    step(by);
                    return true;
                }
            }
            return super.onKeyDown(keyCode, event);
        }
    }

    /** Marks the open page with a piece of kerb. */
    private final class Kerb extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;

        Kerb(int color) {
            this.color = color;
        }

        @Override
        public void draw(Canvas canvas) {
            RectF area = new RectF(getBounds());
            paint.setColor(color);
            canvas.drawRoundRect(area, px(4), px(4), paint);
            float height = area.height() / 6;
            for (int i = 0; i < 6; ++i) {
                paint.setColor(i % 2 == 0 ? KERB : CHALK);
                canvas.drawRect(area.left, area.top + i * height, area.left + px(6), area.top + (i + 1) * height, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter filter) {
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    /** A rev counter for frames per second: the needle drops when a setting asks too much of the phone. */
    private final class Dial extends View {
        private static final float START = 150;
        private static final float SWEEP = 240;
        private static final int MOST = 90;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float expected;
        private float needle;
        private int limit = 60;

        Dial(Context context) {
            super(context);
        }

        void show(float expected, int limit) {
            this.expected = expected;
            this.limit = limit;
            ValueAnimator animator = ValueAnimator.ofFloat(needle, Math.min(expected, MOST));
            animator.setDuration(250);
            animator.addUpdateListener(a -> {
                needle = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
            setContentDescription(expected == 0 ? "Not measured" : Math.round(expected) + " frames per second expected");
        }

        private float angle(float rate) {
            return START + SWEEP * rate / MOST;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float x = getWidth() / 2f;
            float radius = getWidth() / 2f - px(8);
            float y = radius + px(8);
            RectF rim = new RectF(x - radius, y - radius, x + radius, y + radius);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(px(6));
            int[] colors = {KERB, SLOW, FAST};
            float[] ends = {0, Math.min(30, limit - 1), limit, MOST};
            for (int i = 0; i < colors.length; ++i) {
                paint.setColor(colors[i]);
                canvas.drawArc(rim, angle(ends[i]), angle(ends[i + 1]) - angle(ends[i]), false, paint);
            }
            paint.setTypeface(NARROW);
            paint.setTextAlign(Paint.Align.CENTER);
            for (int rate = 0; rate <= MOST; rate += 5) {
                double a = Math.toRadians(angle(rate));
                float cos = (float) Math.cos(a);
                float sin = (float) Math.sin(a);
                boolean isLong = rate % 30 == 0;
                float inner = radius - px(isLong ? 18 : rate % 10 == 0 ? 13 : 9);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(px(isLong ? 2.5f : 1.2f));
                paint.setColor(CHALK);
                canvas.drawLine(x + cos * inner, y + sin * inner, x + cos * (radius - px(4)), y + sin * (radius - px(4)), paint);
                if (isLong) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setTextSize(px(15));
                    canvas.drawText(String.valueOf(rate), x + cos * (inner - px(13)), y + sin * (inner - px(13)) + px(5), paint);
                }
            }
            double a = Math.toRadians(angle(needle));
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(px(4));
            paint.setColor(expected == 0 ? WORN : KERB);
            canvas.drawLine(x - cos * px(10), y - sin * px(10), x + cos * (radius - px(20)), y + sin * (radius - px(20)), paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(PANEL);
            canvas.drawCircle(x, y, px(9), paint);
            paint.setColor(CHALK);
            paint.setTextSize(px(44));
            paint.setTextScaleX(0.85f);
            canvas.drawText(expected == 0 ? "?" : String.valueOf(Math.round(expected)), x, y + px(58), paint);
            paint.setTextScaleX(1);
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(px(12));
            paint.setColor(WORN);
            canvas.drawText("frames per second", x, y + px(76), paint);
        }
    }
}
