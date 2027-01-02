# Android

The game runs on a phone as an app of its own, with a start menu, graphics settings, touch controls and gamepad support.
To play, get the APK from [Releases](https://github.com/punitr2007/ProjectShift/releases/latest) and go on with
[Game files](#game-files). To build it yourself, read on.

## What you need to build

- A Windows PC with the Windows build from the [README](../README.md) already working. Its `rexglue.exe` turns the game's
  code into C++.
- Android SDK with API 34, NDK r29 (the SDK needs Clang 20 or newer), JDK 21 and Gradle 8.5.
- A phone with a 64-bit ARM processor, a [supported GPU](../README.md#what-it-supports), Android 10 or newer and 5 GB of free
  storage for the game. See [Phones tried](#phones-tried).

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
sh deploy.sh           # installs the app and copies the game (3.9 GB) to the folder Shift
```

## Game files

The page **Game files** has two ways to get the game into the app. Both check that it is the European disc.

### From an ISO file

Press **Extract an ISO file** and pick the image of your disc. It can be on the phone, on an SD card or on a USB drive. A
`.zip`, `.rar` or `.7z` file has to be unpacked first. Then say what happens to the ISO file:

| Button | Free space needed | The ISO file |
|---|---|---|
| **Extract and keep the ISO** | 4.4 GB | Is only read |
| **Extract and delete the ISO** | 0.4 GB, when the game goes to the same storage | Is cut shorter from its end as the files come out, and is deleted at the end. This cannot be undone |

Android's list of folders opens. Tap **Create new folder**, name it `Shift`, and tap **Use this folder**. The app makes a
folder `game` in there. On an iQOO Neo 10R this takes about two minutes. Keep the app open, as Android slows it down in the
background.

You can stop at any time, and the app can be closed or crash: the page then has a button **Continue**. Files that are
complete are not extracted again. With **Extract and delete the ISO**, every file is written out to the storage before its
place in the ISO file is cut off. Do not uninstall the app halfway, because it has the table of contents that the shortened
file no longer has.

### From a folder

If the game is extracted already, press **Choose folder** and pick the folder. `tools\extract.ps1` makes one on a PC, and so do
other tools for Xbox 360 images such as [extract-xiso](https://github.com/XboxDev/extract-xiso).

- The right folder has `default.xex` and `PakFiles` in it. Choosing the folder around it works too.
- Android does not let you choose the top of the storage or the Download folder itself. Put the game into a folder of its
  own.

When the game is set up, the page shows the full path of its folder, and **Extract an ISO file** is grey, as there is nothing
left to extract. If the folder was moved, renamed or deleted, the page says so and both ways are open again.

The game reads the files where they are and changes nothing. The app asks Android for that one folder only.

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
| Shadows | Medium, fine |
| Mirrors, car reflections | Off, half rate, full rate |
| Motion blur | Off, on |
| Texture filter | Off to 16x |
| Smooth edges | FXAA on the finished picture |
| Colours | As on the console, natural, vivid, strong |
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

## RecompLauncher

The app works by itself. Started from [RecompLauncher](https://recomplauncher.com) for Android, it has two things more:

- **Achievements.** The game's own achievements show in the launcher. For that the app talks to the launcher on the same
  device, which is why it has the permission for network access. It connects to nothing else.
- **Backups of your saves.** The app keeps saves where no other app can read them, and lets only RecompLauncher in, whose
  signature it checks.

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

During a cutscene the screen shows only one button, **Skip**. It is there for the videos and for the scene on the grid before
a race, and goes away with them. With a gamepad, A does the same. The ride to a rolling start, as in the test lap, cannot be
skipped, so it has no button.

When you leave the app during a race, the game stops. It opens its pause menu when you come back. A video goes on where it
was.

## Supported

This page checks the GPU of the phone when the app starts, for the same Vulkan features that the ReXGlue SDK asks for:
`independentBlend`, `fragmentStoresAndAtomics`, `vertexPipelineStoresAndAtomics` and `fillModeNonSolid`. If one is missing, the
app opens with this page, names the feature, and **Drive** and **Measure this phone** stay off. Below that is the list of what
the app supports. When Android gives no answer about the GPU, the app says so and lets you try.

## Report a problem

Play until it goes wrong, go back to the start menu, and open **Report a problem**. **Save a report** writes one text file into
the folder Download, with:

- the model, chip, GPU, Android version, memory, free storage and heat of the phone
- the settings, and the speed from **Measure this phone**
- how the app ended the last ten times: closed, crashed, or stopped by Android to free memory
- the logs of the last three starts of the game, and the warnings and crashes of this app in Android's log

It has no game files and nothing from your accounts or other files, and the app sends nothing by itself. **Open GitHub** starts
a new issue, to which you attach the file. Everyone can read it there. **Send it another way** opens Android's list of apps to
share with.

## A build to give away

`RELEASE=1 sh build-apk.sh` makes an APK that is signed with your own key and has its own app id, so that it can be installed
beside the test build. Make the key once and keep it safe, because Android installs an update only when it has the same one:

```sh
keytool -genkeypair -keystore projectshift.jks -alias projectshift -keyalg RSA -keysize 4096 -validity 12000
echo "signing=D:/keys/signing.properties" >> local.properties
```

`signing.properties` has three lines: `file=`, `alias=` and `password=`. Raise `versionCode` in `app/build.gradle` for every
release. An APK contains code made from the game. Whether you may give it to others is your responsibility.

## Test runs

In a test build, any setting of the game can be given on the command line, for one start:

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
| `tests/DiscImageTest.java` | Checks the reader of disc images on the PC. How to run it is in the file |
| `tests/ReportTest.java` | Checks how long logs are shortened for a report. How to run it is in the file |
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
| Samsung Galaxy S21 FE (Snapdragon 888, Adreno 660, 8 GB, Android 16) | Runs, 26 to 28 fps on average in a race with **Balanced**. Some grass is nearly black. Memory is tight, so close other apps |
| CMF Phone 1 (Dimensity 7300, Mali-G615 MC2, 8 GB, Android 16) | Does not start: the GPU lacks `vertexPipelineStoresAndAtomics`. Reported in [#2](https://github.com/punitr2007/ProjectShift/issues/2) |
| Xiaomi Mi A2 (Snapdragon 660, Adreno 512, 4 GB, Android 10) | Reached the title screen in an early version and used most of its memory. Not tried since |

## Not done

- Extracting was tested from the phone's own storage and, on the emulator, from an SD card. A USB drive was not tried.
- Races after the first one of the career were not tested.
- With **Resolution** below 720 lines, the hot air behind a car that stands still is drawn wrong: the car looks doubled and
  white in the view from behind. Seen on the Galaxy S21 FE.
- Mali GPUs. The SDK writes from vertex shaders into memory, which these cannot do, so the way it emulates the console's GPU
  would have to change.
- Phones with Xclipse or PowerVR GPUs were not tested.
- A gamepad on the phone was not tested with real hardware. The touch controls reach the game as a gamepad.
