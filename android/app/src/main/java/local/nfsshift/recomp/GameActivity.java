package local.nfsshift.recomp;

import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.ViewGroup;
import android.system.ErrnoException;
import android.system.Os;

import org.libsdl.app.SDLActivity;

import java.io.File;

public class GameActivity extends SDLActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Logs, saves and settings go to the app's external files folder, which adb can read.
        try {
            String files = getExternalFilesDir(null).getAbsolutePath();
            Os.setenv("XDG_DATA_HOME", files, true);
            Os.setenv("XDG_CONFIG_HOME", files + "/config", true);
            // SDL rotated the window to portrait on its own; the game and the controls are landscape only.
            Os.setenv("SDL_ORIENTATIONS", "LandscapeLeft LandscapeRight", true);
        } catch (ErrnoException e) {
            throw new IllegalStateException(e);
        }
        super.onCreate(savedInstanceState);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        addContentView(new TouchControls(this),
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    protected String[] getLibraries() {
        // main goes first. libc++_shared must be loaded as a dependency of libmain, so that its
        // operator new resolves to the SDK allocator in libmain. If SDL3 loads first, libc++_shared
        // binds to its own operator new and the SDK allocator aborts on its pointers.
        return new String[] {"main", "SDL3"};
    }

    @Override
    protected String getMainSharedObject() {
        return getApplicationInfo().nativeLibraryDir + "/libmain.so";
    }

    @Override
    protected String[] getArguments() {
        String[] base = baseArguments();
        // Extra arguments for experiments and benchmarks, from the launch intent:
        //   adb shell am start -n local.nfsshift.recomp/.GameActivity \
        //       --es nfs.args "--gpu.xenos.readback_resolve=fast" --es nfs.script "20:start,60-90:rt"
        // nfs.args holds game options separated by spaces; nfs.script is a timed button script
        // (shift_input.script), so a run can reach the race without touching the screen.
        java.util.List<String> args = new java.util.ArrayList<>(java.util.Arrays.asList(base));
        android.content.Intent intent = getIntent();
        if (intent != null) {
            String extra = intent.getStringExtra("nfs.args");
            if (extra != null) {
                for (String a : extra.trim().split("\\s+")) {
                    if (!a.isEmpty()) {
                        args.add(a);
                    }
                }
            }
            String script = intent.getStringExtra("nfs.script");
            if (script != null && !script.isEmpty()) {
                args.add("--shift_input.script=" + script);
            }
        }
        android.util.Log.i("nfsshift", "arguments " + args);
        return args.toArray(new String[0]);
    }

    private String[] baseArguments() {
        // Game files: the app's private folder first (always readable), then /sdcard/Shift/game
        // (needs All files access), then the app's external folder.
        File[] candidates = {
            new File(getFilesDir(), "game"),
            new File("/sdcard/Shift/game"),
            new File(getExternalFilesDir(null), "game"),
        };
        String game = candidates[0].getAbsolutePath();
        for (File candidate : candidates) {
            if (new File(candidate, "default.xex").canRead()) {
                game = candidate.getAbsolutePath();
                break;
            }
        }
        return new String[] {
            "--title.game_root=" + game,
            "--game_data_root=" + game,
            "--log.flush=true",
            // Adreno 5xx has no geometry shaders; the macOS port runs without them too.
            "--vulkan.require_geometry_shader=false",
        };
    }
}
