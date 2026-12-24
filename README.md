<div align="center">

<img src="media/icon.png" width="96" alt="">

# ProjectShift

**Need for Speed: SHIFT for the Xbox 360, recompiled into a native Android app and Windows program**

![Android](https://img.shields.io/badge/Android-playable-brightgreen)
![Windows](https://img.shields.io/badge/Windows-playable-brightgreen)
![SDK](https://img.shields.io/badge/ReXGlue-v0.15.0-blue)
![License](https://img.shields.io/badge/license-MIT-blue)
![Assets](https://img.shields.io/badge/game%20files-not%20included-lightgrey)

[![A lap of Brands Hatch on a phone](media/preview.webp)](https://github.com/punitr2007/ProjectShift/raw/main/media/gameplay.mp4)

*Brands Hatch on an iQOO Neo 10R. The game's own AI drives. [Download the whole lap with sound](https://github.com/punitr2007/ProjectShift/raw/main/media/gameplay.mp4) (75 seconds, 22 MB).*

</div>

> [!IMPORTANT]
> This repository has **no game files, game code or keys**, and there is no ready-made download. You need your own copy of the
> disc. The recompiled code is made on your PC from your `default.xex` and is never committed.
> Unofficial fan project, not affiliated with or endorsed by Electronic Arts or Slightly Mad Studios. "Need for Speed" is a
> trademark of Electronic Arts.

## How to play

1. **Your copy of the game:** a disc image (`.iso`) of Need for Speed: SHIFT for the Xbox 360. Made for the European (PAL)
   disc. Other versions have other code and will most likely not work.
2. **On Windows:** follow [Build on Windows](#build-on-windows). `tools\extract.ps1` unpacks your disc image into `game\`,
   where everything else looks for it.
3. **On a phone:** go on with [docs/android.md](docs/android.md). The app starts with a menu that can measure your phone and
   choose the graphics settings for you.

<details>
<summary>How to tell that you have the right version</summary>

| `default.xex` | |
|---|---|
| Title ID | `454108B4` |
| Media ID | `60DAC9C5` |
| SHA-256 | `8c86a34f369f9d064126342daccb2cfe4646cfe735df6a032812a40a9c0a2c58` |

In PowerShell: `Get-FileHash game\default.xex`

</details>

## What works

| | Android (ARM64) | Windows (x64) |
|---|---|---|
| Menus, first career race | Yes | Yes |
| Speed in a race | 50 fps on average, up to 60 (Snapdragon 8s Gen 3) | 30 fps, the console's limit (RTX 3050 laptop) |
| Picture | Correct | Washed out. `--shift_video.msaa=0` corrects it on Android and was not tried on Windows |
| Sound | Yes | Not examined |
| Controls | Touch, or a gamepad | Keyboard, or a gamepad |
| Last tested | 24 December 2026 | 14 December 2026, before the work on Android |

This is an early version. Only the first race has been played, gamepads were not tested with real hardware, and the intro
videos are skipped.

## Pictures

<p>
<img src="media/race-cockpit.jpg" width="49%" alt="Cockpit view"> <img src="media/race-outside.jpg" width="49%" alt="Outside view">
<img src="media/race-touch.jpg" width="49%" alt="Touch controls on a phone"> <img src="media/start-menu.jpg" width="49%" alt="Start menu of the Android app">
</p>

## On a phone

- **Measure this phone** drives the first race by itself for a minute and then chooses quality and frame rate limit.
- **Graphics settings** for resolution, shadows, mirrors, reflections, motion blur, texture filter and more, with a dial
  that shows the frame rate to expect.
- **Touch controls** with analog steering by sliding or tilting. A gamepad replaces them.
- **Leaving the app** stops the game. When you come back to a race, it is paused.

| Lines of the 3D picture | Average in a lap | Slowest second |
|---|---|---|
| 360 | 59 fps | 50 |
| 576 (the default) | 50 fps | 42 |
| 720 (as on the console) | 45 fps | 39 |

The video shows 720 lines with a limit of 30, because recording the screen takes GPU time as well.

The first version ran at 10. [docs/performance.md](docs/performance.md) tells what made the difference.

## How it works

```mermaid
flowchart LR
  A["Your disc image"] -->|"tools/extract.ps1"| B["game/"]
  B -->|"rexglue codegen"| C["project/generated/ (C++)"]
  C -->|"Clang + ReXGlue runtime"| D["nfs_shift.exe or libmain.so"]
```

The console's PowerPC code becomes C++ and then native code. The [ReXGlue](https://github.com/rexglue/rexglue-sdk) runtime
stands in for the console's system, sound and GPU. [project/src](project/src/) holds the parts written for this game.

## Build on Windows

**You need:** Windows 10 or 11 (x64), Git, CMake 3.25 or newer, Ninja, LLVM/Clang 20 or newer (tested with 23), Visual Studio
Build Tools with the Windows SDK, Python 3, and about 10 GB of free storage.

Run in a terminal where `clang` is on `PATH`, from the repository root (PowerShell):

```powershell
# 1. The SDK
git clone --recursive --branch v0.15.0 https://github.com/rexglue/rexglue-sdk.git
cmake -S rexglue-sdk --preset win-amd64
cmake --build rexglue-sdk/out/build/win-amd64 --config Release --target install

# 2. Your game files
powershell -ExecutionPolicy Bypass -File tools\extract.ps1 -Iso "D:\dumps\shift.iso"

# 3. Recompile and build
$sdk = "$PWD\rexglue-sdk\out\install\win-amd64"
& "$sdk\bin\rexglue.exe" codegen project\nfs_shift_manifest.toml
cd project
cmake --preset win-amd64 "-DCMAKE_PREFIX_PATH=$sdk"
cmake --build out/build/win-amd64 --config Release
cd ..

# 4. Play
powershell -ExecutionPolicy Bypass -File tools\run.ps1
```

> These steps are written from a working local setup and were not run again from a fresh clone. Please open an issue if one
> fails.

| Action | Keys |
|---|---|
| Throttle, brake | `W`, `S` |
| Steer | `A`, `D` |
| A, B, X, Y | `Space`, `Backspace`, `Q`, `E` |
| LB, RB | `C`, `V` |
| Start, Back | `P`, `Tab` |

A connected gamepad takes over from the keyboard. All keys are in [project/src/main.cpp](project/src/main.cpp).

## What is next

- A steady 60 fps on the phone, and the last small gaps in the sound
- Choosing the game files on the phone instead of copying them from a PC
- Testing the rest of the career: other tracks, cars and races with many opponents

## Layout

| Path | Contents |
|---|---|
| `project/` | Manifest, function overrides, the code written for this game |
| `android/` | The Android app, build and test scripts |
| `sdk-patches/` | Changes to ReXGlue v0.15.0 for Android |
| `tools/` | Disc extraction and start scripts for Windows |
| `docs/` | [Android guide](docs/android.md), [speed on a phone](docs/performance.md), [findings](docs/findings.md) |
| `media/` | Pictures and video |

## Credits

[ReXGlue SDK](https://github.com/rexglue/rexglue-sdk) does the recompilation and provides the runtime. Its GPU emulation
derives from [Xenia](https://xenia.jp/). [SDL](https://libsdl.org/) handles window, input and sound. The code and the
documents here were written with the help of Claude, an AI tool.

## License

[MIT](LICENSE) for the code and documentation in this repository. It grants no rights to the game. The patch in
[sdk-patches/](sdk-patches/) modifies the ReXGlue SDK and stays under the SDK's BSD 3-Clause license.
