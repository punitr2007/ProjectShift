package org.libsdl.app;


/** A gamepad for SDL that the touch controls move. It is in this package because SDL shows its entry points only here. */
public final class TouchPad {
    public static final int STEERING = 0;
    public static final int LEFT_Y = 1;
    public static final int BRAKE = 4;
    public static final int GAS = 5;

    /** Far from the small numbers Android gives to real devices. */
    private static final int DEVICE = 0x7F00;
    /** Both sticks and both triggers, in SDL's order. Triggers rest at -1. */
    private static final float[] axes = {0, 0, 0, 0, -1, -1};

    private TouchPad() {
    }

    /** SDL ignores a second call, so this may be called again and again. The game must be running. */
    public static void connect() {
        SDLControllerManager.nativeAddJoystick(DEVICE, "Touch controls", "nfs-shift-touch", 0, 0, 0x7FFF, axes.length,
                0x3F, 0, false, false, false, false);
        // SDL forgets what comes before the game has opened the gamepad.
        for (int axis = 0; axis < axes.length; ++axis) {
            SDLControllerManager.onNativeJoy(DEVICE, axis, axes[axis]);
        }
    }

    public static void disconnect() {
        SDLControllerManager.nativeRemoveJoystick(DEVICE);
    }

    /** Moves an axis to a value from -1 to 1. */
    public static void move(int axis, float value) {
        axes[axis] = value;
        SDLControllerManager.onNativeJoy(DEVICE, axis, value);
    }

    /** Presses or releases a button, one of KeyEvent.KEYCODE_BUTTON_* or KEYCODE_DPAD_*. */
    public static void press(int keyCode, boolean isDown) {
        if (isDown) {
            SDLControllerManager.onNativePadDown(DEVICE, keyCode, 0);
        } else {
            SDLControllerManager.onNativePadUp(DEVICE, keyCode, 0);
        }
    }
}
