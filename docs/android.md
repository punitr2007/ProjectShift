# Android build

Experimental. It reaches a race on a Snapdragon 8s Gen 3 phone but is far from playable speed.

## Requirements

- A Windows host with the Windows build from the main README already working (its `rexglue.exe` runs codegen).
- Android SDK (API 34), NDK r29 (the SDK needs Clang 20+), JDK 21, Gradle 8.5.
- ARM64 phone, Android 10+, Vulkan 1.1+, about 5 GB free.

## Patch the SDK

From the repository root:

```sh
git -C rexglue-sdk apply ../sdk-patches/rexglue-v0.15.0-android.patch
```

## Build (Git Bash)

```sh
cd android
export NDK=C:/Android/Sdk/ndk/29.0.14206865 JAVA_HOME="C:/Program Files/Java/jdk-21" GRADLE=C:/Android/gradle-8.5/bin/gradle
echo "sdk.dir=C:/Android/Sdk" > local.properties
cmake -S ../project -B native -G Ninja \
  "-DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_shared \
  -DCMAKE_BUILD_TYPE=Release -DREXSDK_DIR="$(cd ../rexglue-sdk && pwd -W)" \
  -DREXGLUE_HOST_TOOL="$(cd .. && pwd -W)/rexglue-sdk/out/install/win-amd64/bin/rexglue.exe" \
  -DREXGLUE_BUILD_TESTS=OFF -DREXGLUE_ENABLE_TRACY=OFF
cmake --build native
sh build-apk.sh
sh run-fiber-test.sh   # must print PASS
sh deploy.sh
```

For the x86_64 emulator, configure into `native-x86_64` with `-DANDROID_ABI=x86_64` and run `ABI=x86_64 sh build-apk.sh`.

## Where the app looks for game files

In order: its private `files/game`, then `/sdcard/Shift/game` (needs *All files access*), then its external files folder. On Android 17 the shared folder stayed unreadable even with access granted, so the private folder was used.

## Launch options and benchmarking

```sh
adb shell am start -n local.nfsshift.recomp/.GameActivity \
  --es nfs.script "20:a,62:start,74:a,108:a" --es nfs.args "--log.flush=true"
```

`bench.sh` reports average fps and saves a screenshot; `explore.sh` screenshots at intervals.

## Devices tried

| Device | Result |
|---|---|
| Xiaomi Mi A2 (Adreno 512, 4 GB) | Title screen only; about 3.5 GB RAM in use |
| iQOO Neo 10R (Adreno 735, 8 GB) | Reaches the race; 4–10 fps, thermal throttling |
| x86_64 emulator | Runs, 5–7 fps (not representative) |

## Not done

Pause/resume (the window surface is destroyed), saves and audio verification, custom GPU drivers.
