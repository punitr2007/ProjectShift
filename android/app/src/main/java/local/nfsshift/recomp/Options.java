package local.nfsshift.recomp;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** The player's settings: what there is to choose, the presets, and the command line they make for the game. */
class Options {
    /** One setting. With an argument its value goes to the game, otherwise the app uses it. */
    static final class Option {
        final String key;
        final String argument;
        final String label;
        final String help;
        final String[] values;
        final String[] names;
        final String initial;

        Option(String key, String argument, String label, String help, String initial, String... valuesAndNames) {
            this.key = key;
            this.argument = argument;
            this.label = label;
            this.help = help;
            this.initial = initial;
            values = new String[valuesAndNames.length / 2];
            names = new String[values.length];
            for (int i = 0; i < values.length; ++i) {
                values[i] = valuesAndNames[2 * i];
                names[i] = valuesAndNames[2 * i + 1];
            }
        }
    }

    private static final String[] EVERY_NTH_FRAME = {"0", "Off", "2", "Half rate", "1", "Full rate"};
    private static final String[] OFF_ON = {"false", "Off", "true", "On"};

    static final Option FRAME_RATE = new Option("frame_rate", "shift_video.frame_rate", "Frame rate limit",
            "The Xbox 360 game runs at 30. A lower limit keeps the phone cooler.", "60",
            "30", "30", "40", "40", "60", "60");
    static final Option RESOLUTION = new Option("resolution", "shift_video.scene_height", "Resolution",
            "Lines of the 3D picture. This costs the most. Gauges and menus always have 720.", "576",
            "360", "360", "432", "432", "504", "504", "576", "576", "648", "648", "720", "720");
    static final Option SHADOWS = new Option("shadows", "shift_video.shadow_size", "Shadows",
            "How fine the edges of shadows are.", "1024", "512", "Medium", "1024", "Fine");
    static final Option MIRRORS = new Option("mirrors", "shift_video.mirrors", "Mirrors",
            "How often the view behind you is drawn.", "2", EVERY_NTH_FRAME);
    static final Option REFLECTIONS = new Option("reflections", "shift_video.reflections", "Car reflections",
            "How often the surroundings on the paint are renewed.", "2", EVERY_NTH_FRAME);
    static final Option BLUR = new Option("blur", "shift_video.motion_blur", "Motion blur",
            "Blurs the track at speed.", "true", OFF_ON);
    static final Option FILTER = new Option("filter", "gpu.anisotropic_override", "Texture filter",
            "Keeps the road ahead sharp.", "2", "1", "Off", "2", "2x", "3", "4x", "4", "8x", "5", "16x");
    static final Option EDGES = new Option("edges", "gpu.xenos.swap_post_effect", "Smooth edges",
            "Softens jagged lines in the finished picture (FXAA).", "none", "none", "Off", "fxaa", "On");
    static final Option COLORS = new Option("colors", "gpu.xenos.swap_color_grade", "Colours",
            "The game has pale colours. This adds contrast and saturation.", "vivid",
            "none", "As on the console", "natural", "Natural", "vivid", "Vivid", "strong", "Strong");
    static final Option SHAPE = new Option("shape", "gpu.xenos.present_letterbox", "Picture shape",
            "The game is made for 16:9. A wider screen can stretch it.", "true",
            "true", "16:9", "false", "Fill the screen");
    static final Option COUNTER = new Option("counter", null, "Show frame rate",
            "A small number in the corner while you play.", "false", OFF_ON);

    static final Option STEERING = new Option("steering", null, "Steering",
            "Slide a thumb, press left and right, or turn the phone.", "slide",
            "slide", "Slide", "buttons", "Buttons", "tilt", "Tilt the phone");
    static final Option SENSITIVITY = new Option("sensitivity", null, "Steering response",
            "How far you slide or turn for full lock.", "100", "70", "Calm", "100", "Normal", "140", "Quick");
    static final Option OVERLAY = new Option("overlay", null, "Touch controls",
            "With a gamepad connected they can stay out of the way.", "auto",
            "auto", "Hide with a gamepad", "always", "Always show", "never", "Never show");
    static final Option SIZE = new Option("size", null, "Button size", "", "100",
            "80", "Small", "100", "Normal", "120", "Large");
    static final Option OPACITY = new Option("opacity", null, "Button visibility", "", "35",
            "15", "Faint", "35", "Normal", "60", "Strong");
    static final Option VIBRATION = new Option("vibration", "hid.vibration", "Vibration",
            "In the phone for touch controls, or in the gamepad.", "true", OFF_ON);

    static final Option VOLUME = new Option("volume", "apu.gain", "Volume", "Of the whole game.", "1.0",
            "0.0", "Off", "0.25", "25 %", "0.5", "50 %", "0.75", "75 %", "1.0", "100 %");
    static final Option LANGUAGE = new Option("language", "kernel.user_language", "Language",
            "Of the texts, and of the speech where your disc has it.", "1",
            "1", "English", "3", "Deutsch", "4", "Français", "5", "Español", "6", "Italiano", "11", "Polski", "12", "Русский");

    static final Option[] GRAPHICS = {FRAME_RATE, RESOLUTION, SHADOWS, MIRRORS, REFLECTIONS, BLUR, FILTER, EDGES, COLORS,
        SHAPE, COUNTER};
    static final Option[] CONTROLS = {STEERING, SENSITIVITY, OVERLAY, SIZE, OPACITY, VIBRATION};
    static final Option[] SOUND = {VOLUME, LANGUAGE};

    /** What a preset sets, in the order of its values below. The frame rate limit is not part of it. */
    static final Option[] PRESET_OPTIONS = {RESOLUTION, SHADOWS, MIRRORS, REFLECTIONS, BLUR, FILTER};
    static final String[] PRESET_NAMES = {"Light", "Balanced", "Sharp"};
    private static final String[][] PRESETS = {
        {"432", "512", "2", "2", "false", "1"},
        {"576", "1024", "2", "2", "true", "2"},
        {"720", "1024", "2", "2", "true", "3"},
    };

    private final SharedPreferences store;

    Options(Context context) {
        store = context.getSharedPreferences("options", Context.MODE_PRIVATE);
    }

    String get(Option option) {
        String value = store.getString(option.key, option.initial);
        return indexOf(option.values, value) >= 0 ? value : option.initial;
    }

    int getInt(Option option) {
        return Integer.parseInt(get(option));
    }

    boolean isOn(Option option) {
        return Boolean.parseBoolean(get(option));
    }

    String getName(Option option) {
        return option.names[indexOf(option.values, get(option))];
    }

    /** Written at once, as the game reads the settings in another process. */
    void set(Option option, String value) {
        store.edit().putString(option.key, value).commit();
    }

    /** Goes on to the next value, or back with -1. Stops at both ends. */
    void step(Option option, int by) {
        int i = indexOf(option.values, get(option)) + by;
        set(option, option.values[Math.max(0, Math.min(i, option.values.length - 1))]);
    }

    /** The preset that matches the settings, -1 for the player's own mix. */
    int getPreset() {
        for (int preset = 0; preset < PRESETS.length; ++preset) {
            boolean matches = true;
            for (int i = 0; i < PRESET_OPTIONS.length; ++i) {
                matches &= PRESETS[preset][i].equals(get(PRESET_OPTIONS[i]));
            }
            if (matches) {
                return preset;
            }
        }
        return -1;
    }

    void setPreset(int preset) {
        for (int i = 0; i < PRESET_OPTIONS.length; ++i) {
            set(PRESET_OPTIONS[i], PRESETS[preset][i]);
        }
    }

    /** How fast this phone is compared with the one Load was measured on. 0 before the phone was measured. */
    float getSpeed() {
        return store.getFloat("speed", 0);
    }

    void setSpeed(float speed) {
        store.edit().putFloat("speed", speed).commit();
    }

    /** The frame rate to expect in a busy race without the limit, 0 when the phone was not measured. */
    float getExpectedFrameRate() {
        return 1000 * getSpeed() / Load.getMilliseconds(this);
    }

    List<String> getArguments() {
        List<String> arguments = new ArrayList<>();
        for (Option[] group : new Option[][] {GRAPHICS, CONTROLS, SOUND}) {
            for (Option option : group) {
                if (option.argument != null) {
                    arguments.add("--" + option.argument + "=" + get(option));
                }
            }
        }
        return arguments;
    }

    static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; ++i) {
            if (values[i].equals(value)) {
                return i;
            }
        }
        return -1;
    }
}
