# Android

The game runs on a phone as an app of its own, with a start menu, graphics settings, touch controls and gamepad support.
You build the app yourself, because it contains code made from your copy of the game.

## What you need

- A Windows PC with the Windows build from the [README](../README.md) already working. Its `rexglue.exe` turns the game's
  code into C++.
- Android SDK with API 34, NDK r29 (the SDK needs Clang 20 or newer), JDK 21 and Gradle 8.5.
- A phone with a 64-bit ARM processor, Android 10 or newer, Vulkan 1.1 and 5 GB of free storage. See
  [Phones tried](#phones-tried).

## Build

In Git Bash, from the root of this repository:

```sh
git -C rexglue-sdk apply ../sdk-patches/rexglue-v0.15.0-android.patch

cd android
export NDK=C:/Android/Sdk/ndk/29.0.14206865 JAVA_HOME="C:/Program Files/Java/jdk-21" GRADLE=C:/Android/gradle-8.5/bin/gradle
export PATH="$PATH:/c/Android/Sdk/platform-tools"
echo "sdk.dir=C:/Android/Sdk" > local.properties
cmake -S ../project -B native -G Ninja \
  "-DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_shared \
  -DCMAKE_BUILD_TYPE=Release -DREXSDK_DIR="$(cd ../rexglue-sdk && pwd -W)" \
  -DREXGLUE_HOST_TOOL="$(cd .. && pwd -W)/rexglue-sdk/out/install/win-amd64/bin/rexglue.exe" \
  -DREXGLUE_BUILD_TESTS=OFF -DREXGLUE_ENABLE_TRACY=OFF
cmake --build native
sh build-apk.sh
```

Then connect the phone with USB debugging switched on:

```sh
sh run-fiber-test.sh   # must print PASS
sh deploy.sh           # installs the app and copies the game (3.9 GB) into it
```

The game files go into the app's private folder, because Android 17 did not let the app read them anywhere else.
Uninstalling the app deletes them. To update the app, run `adb install -r` again.

## Start menu

<img src="../media/start-menu.jpg" width="720" alt="Start menu with graphics settings and a dial for the expected frame rate">

**Measure this phone** runs the first race for about a minute, with the game's AI at the wheel. Then the app knows how fast
the phone is and chooses the quality and frame rate limit for you. The dial shows the frame rate to expect, and its needle
moves as you change a setting.

| Graphics | Choices |
|---|---|
| Quality | Light, Balanced or Sharp. Sets resolution, shadows, mirrors, reflections, blur and filter together |
| Frame rate limit | 30, 40 or 60 |
| Resolution | 360 to 720 lines. Costs the most. Gauges and menus always have 720 |
| Shadows | Coarse, medium, fine |
| Mirrors, car reflections | Off, half rate, full rate |
| Motion blur | Off, on |
| Texture filter | Off to 16x |
| Smooth edges | FXAA on the finished picture |
| Picture shape | 16:9, or fill the screen |
| Show frame rate | A small number at the top of the screen |

| Controls | Choices |
|---|---|
| Steering | Slide a thumb, press left and right, or tilt the phone |
| Steering response | Calm, normal, quick |
| Touch controls | Hide with a gamepad, always, never |
| Button size and visibility | Three steps each |
| Vibration | Off, on |

Volume and language are on the third page. Everything else is in the game's own options.

## Controls

In a race the screen shows pedals, steering and the buttons a race needs. In menus it shows the buttons of an Xbox gamepad.
The app switches between the two by itself.

| Touch | Xbox button | In a race |
|---|---|---|
| Gas, Brake | RT, LT | |
| Slide, buttons or tilt | Left stick | Steering |
| Gear −, Gear + | LB, RB | |
| Hand brake | A | |
| Nitrous | B | |
| View | X | Next camera |
| Behind | Y | Look back |
| Reset car | Back | Back onto the track |
| Ⅱ | Start | Pause |

When you leave the app during a race, the game stops. It opens its pause menu when you come back.

## Test runs

Any setting of the game can be given on the command line, for one start:

```sh
adb shell "am start -n local.nfsshift.recomp/.GameActivity --es nfs.args \
  '--shift_input.start_in_race=true --shift_input.ai_driver=true --shift_video.scene_height=720'"
```

| Setting | What it does |
|---|---|
| `shift_input.start_in_race` | Answers the boot screens and goes straight to the first race. Needs a profile without progress |
| `shift_input.ai_driver` | The game's AI drives your car |
| `shift_input.script` | Presses buttons at set times: `20:start,26:a,40-60:rt` |
| `shift_input.benchmark` | Measures the first race and writes the average and the slowest second to a file |

| Script | Use |
|---|---|
| `python measure.py "name=--option=value"` | Measures one or more settings, each from the same temperature |
| `python threads.py`, `sh gpubusy.sh` | Load of the processor and the GPU while the game runs |
| `RACE_TEST=1 sh build-apk.sh` | An app for testing that always starts in the first race |

The game writes its log, with the frame rate every two seconds, to
`/sdcard/Android/data/local.nfsshift.recomp/files/config/nfs_shift/logs`.

For the emulator, configure into `native-x86_64` with `-DANDROID_ABI=x86_64` and run `ABI=x86_64 sh build-apk.sh`.

## Phones tried

| Phone | Result |
|---|---|
| iQOO Neo 10R (Snapdragon 8s Gen 3, Adreno 735, 8 GB, Android 17) | Playable, 50 fps on average in a race. See [performance.md](performance.md) |
| Xiaomi Mi A2 (Snapdragon 660, Adreno 512, 4 GB, Android 10) | Reached the title screen in an early version and used most of its memory. Not tried since |

## Not done

- Choosing the game files on the phone. For now they are copied from the PC.
- Races after the first one were not tested.
- Phones with GPUs other than Adreno were not tested.
- A gamepad on the phone was not tested with real hardware. The touch controls reach the game as a gamepad.
