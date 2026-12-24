package local.nfsshift.recomp;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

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

    /** The share of the limit that is good enough. */
    private static final float NEARLY = 0.94f;

    private Options options;
    private LinearLayout rows;
    private TextView[] pages;
    private Dial dial;
    private TextView verdict;
    private int page;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getResources().getBoolean(R.bool.start_in_race)) {
            startActivity(new Intent(this, GameActivity.class));
            finish();
            return;
        }
        options = new Options(this);

        getWindow().getAttributes().layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        getWindow().setBackgroundDrawable(new ColorDrawable(WALL));
        LinearLayout root = new LinearLayout(this);
        root.setPadding(px(40), px(20), px(28), px(20));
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
        showPage(0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
        if (options != null) {
            takeResult();
            refresh();
        }
    }

    private LinearLayout createNavigation() {
        LinearLayout navigation = new LinearLayout(this);
        navigation.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("SHIFT", 34, CHALK, NARROW);
        navigation.addView(title);
        TextView drive = button("Drive", KERB, 0xFFFFFFFF, 24);
        drive.setOnClickListener(v -> startActivity(new Intent(this, GameActivity.class)));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(64));
        wide.setMargins(0, px(12), 0, px(16));
        navigation.addView(drive, wide);
        drive.requestFocus();
        String[] names = {"Graphics", "Controls", "Sound and language"};
        pages = new TextView[names.length];
        for (int i = 0; i < names.length; ++i) {
            final int index = i;
            pages[i] = text(names[i], 17, CHALK, Typeface.DEFAULT);
            pages[i].setGravity(Gravity.CENTER_VERTICAL);
            pages[i].setPadding(px(14), 0, px(8), 0);
            pages[i].setFocusable(true);
            pages[i].setClickable(true);
            pages[i].setOnClickListener(v -> showPage(index));
            navigation.addView(pages[i], new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(48)));
        }
        return navigation;
    }

    private LinearLayout createMeasurements() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        dial = new Dial(this);
        column.addView(dial, new LinearLayout.LayoutParams(px(208), px(188)));
        verdict = text("", 14, WORN, Typeface.DEFAULT);
        verdict.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams stretch = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        column.addView(verdict, stretch);
        TextView measure = button("Measure this phone", PANEL, CHALK, 16);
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
        if (page == 0) {
            rows.addView(new Row(null));
        }
        for (Options.Option option : new Options.Option[][] {Options.GRAPHICS, Options.CONTROLS, Options.SOUND}[page]) {
            rows.addView(new Row(option));
        }
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < rows.getChildCount(); ++i) {
            ((Row) rows.getChildAt(i)).refresh();
        }
        float expected = options.getExpectedFrameRate();
        int limit = options.getInt(Options.FRAME_RATE);
        dial.show(expected, limit);
        if (expected == 0) {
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
