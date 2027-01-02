package local.nfsshift.recomp;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.libsdl.app.SDLActivity;
import org.libsdl.app.TouchPad;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Runs the game, in a process of its own: it cannot start twice in one. */
public class GameActivity extends SDLActivity {
    /** Boolean extra: measure the phone in the first race, write the result file and close. */
    static final String EXTRA_MEASURE = "measure";
    /** String extra from RecompLauncher: where it listens for achievements on this device. */
    static final String EXTRA_SESSION = "RL_SESSION";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable watch = this::watch;
    private Options options;
    private boolean isMeasuring;
    private boolean wasDriving;
    private TouchControls controls;
    private TextView counter;

    static File getResultFile(Context context) {
        return new File(context.getFilesDir(), "measurement.txt");
    }

    /** What a measurement runs with. It must be a preset, so that Load knows its cost. */
    static void setMeasuredOptions(Options options) {
        options.setPreset(1);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Logs, saves and settings go to the app's external files folder, which adb can read.
        try {
            String files = getExternalFilesDir(null).getAbsolutePath();
            Os.setenv("XDG_DATA_HOME", files, true);
            Os.setenv("XDG_CONFIG_HOME", files + "/config", true);
            // SDL rotated the window to portrait on its own; the game and the controls are landscape only.
            Os.setenv("SDL_ORIENTATIONS", "LandscapeLeft LandscapeRight", true);
            String session = getIntent().getStringExtra(EXTRA_SESSION);
            if (session != null) {
                Os.setenv(EXTRA_SESSION, session, true);
            }
        } catch (ErrnoException e) {
            throw new IllegalStateException(e);
        }
        options = new Options(this);
        isMeasuring = getIntent().getBooleanExtra(EXTRA_MEASURE, false);
        super.onCreate(savedInstanceState);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        ViewGroup.LayoutParams full = new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        if (isMeasuring) {
            addContentView(createLabel("Measuring this phone. The car drives by itself for about a minute.", 18),
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        } else {
            controls = new TouchControls(this, options);
            addContentView(controls, full);
            if (options.isOn(Options.COUNTER)) {
                counter = createLabel("", 16);
                addContentView(counter, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
            }
        }
        askForRefreshRate();
        handler.postDelayed(watch, 1000);
    }

    @Override
    protected void onPause() {
        // The game ends by itself when it cannot start, and must not be called any more after that.
        if (mSDLThread != null) {
            wasDriving = getControls() == TouchControls.DRIVE;
            setInBackground(true);
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        setInBackground(false);
        if (wasDriving && !isMeasuring) {
            // The race goes on when the player is ready: open the game's pause menu.
            TouchPad.connect();
            handler.postDelayed(() -> TouchPad.press(KeyEvent.KEYCODE_BUTTON_START, true), 300);
            handler.postDelayed(() -> TouchPad.press(KeyEvent.KEYCODE_BUTTON_START, false), 450);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(watch);
        super.onDestroy();
        // Nothing of the game survives in this process, and the next start needs a new one.
        Process.killProcess(Process.myPid());
    }

    @Override
    public void onBackPressed() {
        new android.app.AlertDialog.Builder(this)
                .setMessage("Leave the game? A race you are in is lost.")
                .setPositiveButton("Leave", (dialog, which) -> finish())
                .setNegativeButton("Keep playing", null)
                .show();
    }

    private TextView createLabel(String text, int size) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(size);
        label.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        label.setTextColor(MenuActivity.CHALK);
        label.setBackgroundColor(0x90000000);
        int margin = Math.round(8 * getResources().getDisplayMetrics().density);
        label.setPadding(2 * margin, margin / 2, 2 * margin, margin / 2);
        return label;
    }

    /** Looks at the running game four times a second. */
    private void watch() {
        if (mSDLThread == null) {
            return;  // The game has ended.
        }
        float frameRate = getFrameRate();
        if (counter != null) {
            counter.setText(String.format(Locale.ROOT, "%.0f", frameRate));
        }
        if (controls != null) {
            controls.update(frameRate > 0, getControls());
        }
        if (isMeasuring && isBenchmarkDone()) {
            finish();
            return;
        }
        handler.postDelayed(watch, 250);
    }

    /** A display that runs at a multiple of the frame rate shows every picture equally long. */
    private void askForRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || isMeasuring) {
            return;
        }
        mSurface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
                holder.getSurface().setFrameRate(options.getInt(Options.FRAME_RATE),
                        Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
            }

            @Override
            public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            }

            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {
            }
        });
    }

    @Override
    protected String[] getLibraries() {
        // main goes first. libc++_shared must be loaded as a dependency of libmain, so that its
        // operator new resolves to the SDK allocator in libmain. If SDL3 loads first, libc++_shared
        // binds to its own operator new and the SDK allocator aborts on its pointers.
        // An APK built with EXTRA_LIBS bundles its own libvulkan.so, which picks the GPU driver. It has to be
        // loaded here: the system's copy is already in the process, and the SDK opens the library by name.
        if (new File(getApplicationInfo().nativeLibraryDir, "libvulkan.so").exists()) {
            return new String[] {"vulkan", "main", "SDL3"};
        }
        return new String[] {"main", "SDL3"};
    }

    @Override
    protected String getMainSharedObject() {
        return getApplicationInfo().nativeLibraryDir + "/libmain.so";
    }

    @Override
    protected String[] getArguments() {
        List<String> arguments = new ArrayList<>(getBaseArguments());
        if (isMeasuring) {
            arguments.addAll(getMeasuringArguments());
        } else {
            arguments.addAll(options.getArguments());
        }
        // For tests: more game options, and a timed button script, from the launch intent:
        //   adb shell am start -n local.nfsshift.recomp/.GameActivity \
        //       --es nfs.args "--shift_video.mirrors=0 --apu.gain=0" --es nfs.script "20:start,60-90:rt"
        Intent intent = getIntent();
        String extra = intent.getStringExtra("nfs.args");
        if (extra != null && !extra.trim().isEmpty()) {
            Collections.addAll(arguments, extra.trim().split("\\s+"));
        }
        String script = intent.getStringExtra("nfs.script");
        if (script != null && !script.isEmpty()) {
            arguments.add("--shift_input.script=" + script);
        }
        // APKs built with RACE_TEST=1 boot straight into the first career race.
        if (getResources().getBoolean(R.bool.start_in_race)) {
            arguments.add("--shift_input.start_in_race=true");
        }
        Log.i("nfsshift", "arguments " + arguments);
        return arguments.toArray(new String[0]);
    }

    private List<String> getMeasuringArguments() {
        // A player without progress, so that the first race starts at once. It shares the shaders made so far.
        String root = getExternalFilesDir(null).getAbsolutePath();
        deleteFolder(new File(root, "measuring"));
        Options measured = new Options(this) {
            private final java.util.Map<String, String> values = new java.util.HashMap<>();

            @Override
            String get(Option option) {
                return values.containsKey(option.key) ? values.get(option.key) : super.get(option);
            }

            @Override
            void set(Option option, String value) {
                values.put(option.key, value);
            }
        };
        setMeasuredOptions(measured);
        List<String> arguments = measured.getArguments();
        arguments.add("--shift_video.frame_rate=120");
        arguments.add("--app.user_root=" + root + "/measuring");
        arguments.add("--app.cache_root=" + root + "/config/nfs_shift/user/cache");
        arguments.add("--shift_input.benchmark=" + getResultFile(this).getAbsolutePath());
        return arguments;
    }

    private static void deleteFolder(File folder) {
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file : files) {
                deleteFolder(file);
            }
        }
        folder.delete();
    }

    private List<String> getBaseArguments() {
        List<String> arguments = new ArrayList<>();
        GameFiles files = new GameFiles(this);
        if (!files.giveToGame() && files.getCopy() != null) {
            arguments.add("--title.game_root=" + files.getCopy());
        }
        Collections.addAll(arguments,
                "--log.flush=true",
                // Adreno 5xx has no geometry shaders; the macOS port runs without them too.
                "--gpu.vulkan.require_geometry_shader=false",
                // Work a phone GPU does not have to do, see docs/performance.md.
                "--gpu.vulkan.hoist_uploads=1",
                "--gpu.vulkan.merge_passes=1",
                "--gpu.vulkan.resolve_to_texture=true",
                "--gpu.vulkan.specialize_textures=1",
                "--gpu.vulkan.fast_pixel_math=1",
                "--gpu.vulkan.fast_vertices=1",
                "--gpu.vulkan.clear_without_msaa=1",
                "--gpu.vulkan.submission_thread=true",
                // The Adreno driver builds and frees objects for every pass otherwise, half the work of that thread.
                "--gpu.vulkan.dynamic_rendering=false",
                "--gpu.xenos.skip_transfers=2",
                // The game's audio threads go first.
                "--runtime.ignore_thread_priorities=false",
                // The touch controls are a gamepad too, and a real one next to it is not a second player.
                "--hid.shared_pads=true");
        return arguments;
    }

    /** Frames per second of the last moments, 0 until the game runs. */
    private static native float getFrameRate();

    /** What the player can do now: one of the numbers in TouchControls. */
    private static native int getControls();

    private static native boolean isBenchmarkDone();

    /** The game waits while the app is in the background. */
    private static native void setInBackground(boolean isInBackground);
}
