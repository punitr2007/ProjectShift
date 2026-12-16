package local.nfsshift.recomp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import org.libsdl.app.SDLActivity;

/**
 * On-screen controls. Each button presses the keyboard key the game already maps to the Xbox pad
 * (see kShiftKeybinds in main.cpp), so no native code is involved. Buttons are separate views, so
 * several can be held at once.
 */
final class TouchControls extends FrameLayout {
    private static final int DOWN_COLOR = 0xB0FFFFFF;
    private static final int UP_COLOR = 0x50FFFFFF;

    private final float density;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final FrameLayout buttons;
    private boolean hidden;

    TouchControls(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        text.setColor(0xFFFFFFFF);
        text.setTextAlign(Paint.Align.CENTER);
        text.setFakeBoldText(true);
        text.setShadowLayer(4f, 0f, 0f, 0xFF000000);
        setClipChildren(false);

        buttons = new FrameLayout(context);
        addView(buttons, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        int left = Gravity.BOTTOM | Gravity.START;
        int right = Gravity.BOTTOM | Gravity.END;
        int topRight = Gravity.TOP | Gravity.END;
        // Steering, bottom left.
        add("<", KeyEvent.KEYCODE_A, left, 24, 28, 96, 96);
        add(">", KeyEvent.KEYCODE_D, left, 136, 28, 96, 96);
        // Gas and brake, bottom right.
        add("GAS", KeyEvent.KEYCODE_W, right, 24, 28, 112, 150);
        add("BRAKE", KeyEvent.KEYCODE_S, right, 152, 28, 112, 96);
        // Gears.
        add("GEAR +", KeyEvent.KEYCODE_E, right, 24, 192, 112, 64);
        add("GEAR -", KeyEvent.KEYCODE_C, right, 152, 136, 112, 56);
        // Menu and extras, along the top right.
        add("A", KeyEvent.KEYCODE_SPACE, topRight, 24, 16, 64, 56);
        add("B", KeyEvent.KEYCODE_DEL, topRight, 96, 16, 64, 56);
        add("X", KeyEvent.KEYCODE_Q, topRight, 168, 16, 64, 56);
        add("START", KeyEvent.KEYCODE_P, topRight, 240, 16, 88, 56);
        add("BACK", KeyEvent.KEYCODE_TAB, topRight, 336, 16, 80, 56);

        // Show or hide, so a real gamepad can be used without the overlay in the way.
        Key toggle = new Key("HIDE", -1);
        toggle.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                hidden = !hidden;
                buttons.setVisibility(hidden ? GONE : VISIBLE);
                toggle.label = hidden ? "SHOW" : "HIDE";
                toggle.invalidate();
            }
            return true;
        });
        LayoutParams lp = new LayoutParams(px(72), px(40), Gravity.TOP | Gravity.START);
        lp.setMargins(px(16), px(8), 0, 0);
        addView(toggle, lp);
    }

    private int px(int dp) {
        return Math.round(dp * density);
    }

    private void add(String label, int keyCode, int gravity, int marginH, int marginV, int w, int h) {
        Key key = new Key(label, keyCode);
        LayoutParams lp = new LayoutParams(px(w), px(h), gravity);
        int h0 = marginH, v0 = marginV;
        if ((gravity & Gravity.START) != 0) lp.leftMargin = px(h0);
        if ((gravity & Gravity.END) != 0) lp.rightMargin = px(h0);
        if ((gravity & Gravity.BOTTOM) != 0) lp.bottomMargin = px(v0);
        if ((gravity & Gravity.TOP) != 0) lp.topMargin = px(v0);
        buttons.addView(key, lp);
    }

    // Do not take touches that miss a button, so they reach the game surface.
    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        return false;
    }

    private final class Key extends View {
        String label;
        private final int keyCode;
        private boolean down;
        private final RectF rect = new RectF();

        Key(String label, int keyCode) {
            super(TouchControls.this.getContext());
            this.label = label;
            this.keyCode = keyCode;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            fill.setColor(down ? DOWN_COLOR : UP_COLOR);
            rect.set(0, 0, getWidth(), getHeight());
            canvas.drawRoundRect(rect, px(14), px(14), fill);
            text.setTextSize(px(label.length() > 3 ? 14 : 22));
            canvas.drawText(label, getWidth() / 2f,
                    getHeight() / 2f - (text.descent() + text.ascent()) / 2f, text);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (keyCode < 0) {
                return false;
            }
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    set(true);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    set(false);
                    break;
                default:
                    break;
            }
            return true;
        }

        private void set(boolean pressed) {
            if (pressed == down) {
                return;
            }
            down = pressed;
            if (pressed) {
                SDLActivity.onNativeKeyDown(keyCode);
            } else {
                SDLActivity.onNativeKeyUp(keyCode);
            }
            invalidate();
        }
    }
}
