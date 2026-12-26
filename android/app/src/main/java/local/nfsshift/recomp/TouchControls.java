package local.nfsshift.recomp;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.widget.FrameLayout;

import org.libsdl.app.TouchPad;

/**
 * On-screen controls. They move a gamepad that only exists for SDL, so steering is as smooth as with a stick. While a
 * race runs they are a steering wheel and pedals, during a cutscene only a button to skip it, otherwise the buttons for the
 * menus. Every control is a view of its own, so several can be held at once, and touches beside them reach the game.
 */
final class TouchControls extends FrameLayout implements SensorEventListener {
    /** What the player can do now. main.cpp has the same numbers. */
    static final int MENU = 0;
    static final int DRIVE = 1;
    /** A scene that goes on by itself. It has no buttons. */
    static final int WATCH = 2;
    /** A video, or a scene that A skips. */
    static final int SKIP = 3;

    /** Turning the phone this far is full lock at normal steering response. */
    private static final double TILT_RANGE = Math.toRadians(32);

    /** The game ignores this much of the stick's way (Options, Gameplay, Adjust control). Fingers have no loose centre. */
    private static final float DEAD_ZONE = 0.3f;

    private final Options options;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float scale;
    private final float steeringResponse;
    /** The buttons for each of these. */
    private final FrameLayout[] layers = new FrameLayout[4];
    private final SensorManager sensors;
    private int shown;

    TouchControls(Activity activity, Options options) {
        super(activity);
        this.options = options;
        scale = activity.getResources().getDisplayMetrics().density * options.getInt(Options.SIZE) / 100;
        steeringResponse = options.getInt(Options.SENSITIVITY) / 100f;
        sensors = (SensorManager) activity.getSystemService(Context.SENSOR_SERVICE);
        setMotionEventSplittingEnabled(true);

        for (int i = 0; i < layers.length; ++i) {
            layers[i] = addLayer();
        }
        FrameLayout driving = layers[DRIVE];
        FrameLayout menu = layers[MENU];
        int bottomLeft = Gravity.BOTTOM | Gravity.START;
        int bottomRight = Gravity.BOTTOM | Gravity.END;
        int topLeft = Gravity.TOP | Gravity.START;
        int topRight = Gravity.TOP | Gravity.END;

        String steering = options.get(Options.STEERING);
        if (steering.equals("slide")) {
            add(driving, new Slider(), bottomLeft, 20, 16, 250, 130);
        } else if (steering.equals("buttons")) {
            add(driving, new SteeringKey("◀", -1), bottomLeft, 20, 24, 96, 96);
            add(driving, new SteeringKey("▶", 1), bottomLeft, 128, 24, 96, 96);
        }
        // The buttons of the game's controller layout "Config 1". The speed is shown beside the gas pedal.
        add(driving, new Pedal("Gas", TouchPad.GAS), bottomRight, 20, 20, 88, 136);
        add(driving, new Pedal("Brake", TouchPad.BRAKE), bottomRight, 20, 164, 88, 84);
        add(driving, new Key("Gear −", KeyEvent.KEYCODE_BUTTON_L1), bottomLeft, 20, 160, 76, 56);
        Key gearUp = new Key("Gear +", KeyEvent.KEYCODE_BUTTON_R1);
        Key nitrous = new Key("Nitrous", KeyEvent.KEYCODE_BUTTON_B);
        Key handBrake = new Key("Hand brake", KeyEvent.KEYCODE_BUTTON_A);
        DisplayMetrics screen = new DisplayMetrics();
        activity.getWindowManager().getDefaultDisplay().getRealMetrics(screen);
        if (Math.min(screen.widthPixels, screen.heightPixels) >= px(450)) {
            // Above the others there is room for them, beside the picture. The game has its gauges on it.
            add(driving, gearUp, bottomLeft, 20, 222, 76, 56);
            add(driving, nitrous, bottomRight, 20, 256, 88, 42);
            add(driving, handBrake, bottomRight, 20, 304, 88, 42);
        } else {
            add(driving, gearUp, bottomLeft, 106, 160, 76, 56);
            add(driving, nitrous, bottomRight, 120, 178, 84, 52);
            add(driving, handBrake, bottomRight, 120, 116, 84, 52);
        }
        // On top of each other: beside them the game shows the lap times.
        add(driving, new Key("Ⅱ", KeyEvent.KEYCODE_BUTTON_START), topRight, 20, 12, 88, 40);
        add(driving, new Key("Behind", KeyEvent.KEYCODE_BUTTON_Y), topRight, 20, 58, 88, 40);
        add(driving, new Key("View", KeyEvent.KEYCODE_BUTTON_X), topLeft, 20, 12, 76, 40);
        add(driving, new Key("Reset car", KeyEvent.KEYCODE_BUTTON_SELECT), topLeft, 20, 58, 76, 40);

        add(menu, new Key("▲", KeyEvent.KEYCODE_DPAD_UP), bottomLeft, 84, 144, 60, 60);
        add(menu, new Key("▼", KeyEvent.KEYCODE_DPAD_DOWN), bottomLeft, 84, 16, 60, 60);
        add(menu, new Key("◀", KeyEvent.KEYCODE_DPAD_LEFT), bottomLeft, 20, 80, 60, 60);
        add(menu, new Key("▶", KeyEvent.KEYCODE_DPAD_RIGHT), bottomLeft, 148, 80, 60, 60);
        add(menu, new Key("Y", KeyEvent.KEYCODE_BUTTON_Y), bottomRight, 84, 144, 60, 60);
        add(menu, new Key("A", KeyEvent.KEYCODE_BUTTON_A), bottomRight, 84, 16, 60, 60);
        add(menu, new Key("X", KeyEvent.KEYCODE_BUTTON_X), bottomRight, 148, 80, 60, 60);
        add(menu, new Key("B", KeyEvent.KEYCODE_BUTTON_B), bottomRight, 20, 80, 60, 60);
        add(menu, new Key("LB", KeyEvent.KEYCODE_BUTTON_L1), topLeft, 12, 12, 64, 44);
        add(menu, new Key("RB", KeyEvent.KEYCODE_BUTTON_R1), topRight, 12, 12, 64, 44);
        add(menu, new Key("Back", KeyEvent.KEYCODE_BUTTON_SELECT), topLeft, 88, 12, 64, 44);
        add(menu, new Key("Start", KeyEvent.KEYCODE_BUTTON_START), topRight, 88, 12, 64, 44);

        // On most phones the picture does not reach there.
        add(layers[SKIP], new Key("Skip", KeyEvent.KEYCODE_BUTTON_A), topRight, 12, 12, 88, 44);
        show(MENU);
    }

    private FrameLayout addLayer() {
        FrameLayout layer = new FrameLayout(getContext());
        layer.setMotionEventSplittingEnabled(true);
        layer.setClipChildren(false);  // The knob of the slider can leave its area.
        addView(layer, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        return layer;
    }

    /** Places a control by its distance from the corner that gravity names, in dp at normal size. */
    private void add(FrameLayout layer, View control, int gravity, int x, int y, int width, int height) {
        LayoutParams place = new LayoutParams(px(width), px(height), gravity);
        place.setMargins(px(x), px(y), px(x), px(y));
        layer.addView(control, place);
    }

    private int px(float dp) {
        return Math.round(dp * scale);
    }

    private void show(int controls) {
        shown = controls;
        for (int i = 0; i < layers.length; ++i) {
            layers[i].setVisibility(i == controls ? VISIBLE : GONE);
        }
        // A control that disappears under a finger gets no more touches.
        TouchPad.move(TouchPad.STEERING, 0);
        TouchPad.move(TouchPad.GAS, -1);
        TouchPad.move(TouchPad.BRAKE, -1);
        sensors.unregisterListener(this);
        if (controls == DRIVE && options.get(Options.STEERING).equals("tilt") && isShown()) {
            Sensor gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
            sensors.registerListener(this, gravity != null ? gravity
                    : sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_GAME);
        }
    }

    /** Called some times a second. */
    void update(boolean isRunning, int controls) {
        String when = options.get(Options.OVERLAY);
        boolean isWanted = when.equals("always") || (when.equals("auto") && !hasGamepad());
        setVisibility(isWanted ? VISIBLE : GONE);
        if (isRunning && isWanted) {
            TouchPad.connect();
        } else if (isRunning) {
            TouchPad.disconnect();
        }
        if (controls != shown) {
            show(controls);
        }
    }

    private static boolean hasGamepad() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (device != null && !device.isVirtual()
                    && (device.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        // The part of gravity along the screen's width: 0 while the phone is level, however far it leans back.
        boolean isTurnedLeft = getDisplay() == null || getDisplay().getRotation() == Surface.ROTATION_90;
        float right = isTurnedLeft ? -event.values[1] : event.values[1];
        double angle = -Math.asin(clamp(right / SensorManager.GRAVITY_EARTH));
        steer(clamp((float) (angle / TILT_RANGE) * steeringResponse));
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private static void steer(float value) {
        TouchPad.move(TouchPad.STEERING, value == 0 ? 0 : Math.signum(value) * DEAD_ZONE + value * (1 - DEAD_ZONE));
    }

    private static float clamp(float value) {
        return Math.max(-1, Math.min(value, 1));
    }

    /** Something to hold: draws its label and reports when it is pressed and released. */
    private abstract class Control extends View {
        private final String label;
        private boolean isDown;

        Control(String label) {
            super(TouchControls.this.getContext());
            this.label = label;
            setContentDescription(label);
        }

        abstract void press(boolean isDown);

        @Override
        protected void onDraw(Canvas canvas) {
            int opacity = options.getInt(Options.OPACITY);
            RectF area = new RectF(px(1), px(1), getWidth() - px(1), getHeight() - px(1));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(isDown ? 0xFFFFFF : 0x000000);
            paint.setAlpha(255 * (isDown ? Math.min(opacity + 25, 100) : opacity) / 100);
            canvas.drawRoundRect(area, px(12), px(12), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(px(1.5f));
            paint.setColor(0xFFFFFF);
            paint.setAlpha(255 * Math.min(2 * opacity, 100) / 100);
            canvas.drawRoundRect(area, px(12), px(12), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(MenuActivity.NARROW);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(px(label.length() > 2 ? 15 : 24));
            paint.setColor(isDown ? 0xFF000000 : 0xFFFFFFFF);
            paint.setAlpha(255 * Math.min(3 * opacity, 100) / 100);
            canvas.drawText(label, getWidth() / 2f, getHeight() / 2f - (paint.descent() + paint.ascent()) / 2, paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                set(true);
                if (options.isOn(Options.VIBRATION)) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                set(false);
            }
            return true;
        }

        private void set(boolean isDown) {
            this.isDown = isDown;
            press(isDown);
            invalidate();
        }
    }

    private final class Key extends Control {
        private final int keyCode;
        private final Runnable release = this::release;
        private long pressed;

        Key(String label, int keyCode) {
            super(label);
            this.keyCode = keyCode;
        }

        @Override
        void press(boolean isDown) {
            // The game looks at the gamepad once a frame. A quick tap has to last long enough to be seen.
            removeCallbacks(release);
            if (isDown) {
                pressed = SystemClock.uptimeMillis();
                TouchPad.press(keyCode, true);
            } else {
                postDelayed(release, Math.max(0, pressed + 90 - SystemClock.uptimeMillis()));
            }
        }

        private void release() {
            TouchPad.press(keyCode, false);
        }
    }

    private final class Pedal extends Control {
        private final int axis;

        Pedal(String label, int axis) {
            super(label);
            this.axis = axis;
        }

        @Override
        void press(boolean isDown) {
            TouchPad.move(axis, isDown ? 1 : -1);
        }
    }

    private final class SteeringKey extends Control {
        private final int direction;

        SteeringKey(String label, int direction) {
            super(label);
            this.direction = direction;
        }

        @Override
        void press(boolean isDown) {
            steer(isDown ? direction : 0);
        }
    }

    /** Steers by how far the thumb is from where it was put down. */
    private final class Slider extends View {
        private float start;
        private float steering;
        private boolean isDown;

        Slider() {
            super(TouchControls.this.getContext());
            setContentDescription("Steering");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int opacity = options.getInt(Options.OPACITY);
            float y = getHeight() / 2f;
            float x = isDown ? start : getWidth() / 2f;
            float range = getRange();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(px(34));
            paint.setColor(0x000000);
            paint.setAlpha(255 * opacity / 100);
            canvas.drawLine(x - range, y, x + range, y, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStrokeWidth(px(2));
            paint.setColor(0xFFFFFF);
            paint.setAlpha(255 * Math.min(2 * opacity, 100) / 100);
            canvas.drawLine(x, y - px(10), x, y + px(10), paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x + steering * range, y, px(24), paint);
        }

        private float getRange() {
            return px(80) / steeringResponse;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                start = event.getX();
                isDown = true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                isDown = false;
            }
            steering = isDown ? clamp((event.getX() - start) / getRange()) : 0;
            steer(steering);
            invalidate();
            return true;
        }
    }
}
