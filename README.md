<div align="center">

<img src="media/icon.png" width="96" alt="">

# ProjectShift

**Need for Speed: SHIFT for the Xbox 360, recompiled into a native Android app and Windows program**

![Android](https://img.shields.io/badge/Android-playable-brightgreen)
![Windows](https://img.shields.io/badge/Windows-playable-brightgreen)
![SDK](https://img.shields.io/badge/ReXGlue-v0.15.0-blue)
![License](https://img.shields.io/badge/license-MIT-blue)
![Assets](https://img.shields.io/badge/game%20files-not%20included-lightgrey)

<a href="https://recomplauncher.com"><picture><source media="(prefers-color-scheme: dark)" srcset="https://recomplauncher.com/assets/press/launcher/badge-light.svg"><img alt="Get it on RecompLauncher" src="https://recomplauncher.com/assets/press/launcher/badge-dark.svg" height="48"></picture></a>

[![A lap of Brands Hatch on a phone](media/preview.webp)](https://github.com/punitr2007/ProjectShift/raw/main/media/gameplay.mp4)

*Brands Hatch on an iQOO Neo 10R. The game's own AI drives. [Download the whole lap with sound](https://github.com/punitr2007/ProjectShift/raw/main/media/gameplay.mp4) (75 seconds, 22 MB).*

</div>

> [!IMPORTANT]
> There are **no game files** here, neither in the repository nor in the app: you need your own copy of the disc. The app
> for Android has the game's program code in it, translated for phones, and does nothing without your files. The repository
> has no game code at all.
> Unofficial fan project, not affiliated with or endorsed by Electronic Arts or Slightly Mad Studios. "Need for Speed" is a
> trademark of Electronic Arts.

## What it supports

Check this first. About half of the Android phones in a [public database](https://vulkan.gpuinfo.org/listfeaturescore10.php?platform=android)
have a GPU that cannot run the game.

**Phones**

| GPU | Found in | |
|---|---|---|
| Adreno 600 series and newer | Snapdragon chips | **Supported.** About 50 fps on an iQOO Neo 10R (Adreno 735), 26 to 28 on a Galaxy S21 FE (Adreno 660). No others were tested, and smaller ones will be slower |
| Adreno 500 series and older | Old Snapdragon chips | Not recommended. An Adreno 512 with 4 GB of memory only reached the title screen, in an early version |
| Xclipse | Exynos 2200, 1480 and newer | Not tested. Has what the game needs |
| PowerVR | Google Tensor G5 | Not tested. Has what the game needs |
| PowerVR | Some MediaTek chips | Mostly **not supported** |
| Mali, Immortalis | Most MediaTek Dimensity and Helio, Google Tensor G1 to G4, older Exynos and Kirin chips | **Not supported** |
| Maleoon | Newer Kirin chips | **Not supported** |

The page **Supported** in the app checks your phone and names what is missing. The GPUs that are not supported lack the Vulkan
feature `vertexPipelineStoresAndAtomics` or `fillModeNonSolid`, and no setting can replace those.
[Which phones have it](https://vulkan.gpuinfo.org/listdevicescoverage.php?feature=vertexPipelineStoresAndAtomics&platform=android)

**Everything else**

| | Supported | Not supported |
|---|---|---|
| Android | 10 or newer, 64-bit ARM | Older versions, 32-bit phones |
| Memory | 8 GB | Less was not tested and may not be enough |
| Free storage | 4.4 GB, or 0.4 GB if the app may use up the ISO file | |
| Game | Need for Speed: SHIFT for the Xbox 360, European (PAL) disc | Discs of other regions, the PlayStation 3, PSP and PC versions, SHIFT 2, title updates, downloadable content |
| Files | An `.iso` file, or a folder with `default.xex` and `PakFiles` | `.zip`, `.rar` and `.7z` files. Unpack them first |
| Controls | Touch, tilting the phone, gamepads (not tested with real hardware) | |
| Played so far | Menus, test lap, first race of the career | Later races may have problems |
| Online play | | Not supported |
| Windows | Windows 10 or 11 (x64), with a graphics card that has a Vulkan driver | Older versions |

<details>
<summary>How to tell that you have the right version</summary>

| `default.xex` | |
|---|---|
| Title ID | `454108B4` |
| Media ID | `60DAC9C5` |
| SHA-256 | `8c86a34f369f9d064126342daccb2cfe4646cfe735df6a032812a40a9c0a2c58` |

In PowerShell: `Get-FileHash game\default.xex`

</details>

## How to play

**On a phone**

1. Make sure that [your phone and your disc are supported](#what-it-supports). Then download the APK from
   [Releases](https://github.com/punitr2007/ProjectShift/releases/latest) and install it.
2. Copy the `.iso` file to the phone or its SD card, or connect a USB drive that has it.
3. In the app, press **Extract an ISO file** and pick it. The app checks that it is the right disc and puts the game, 4.1 GB,
   into a folder of your choice.
4. Press **Measure this phone**. The game's AI drives a lap, and the app chooses the graphics settings.

Not enough space for the ISO file and the game together? The app can delete the ISO file piece by piece while it extracts.
Then 0.4 GB of free space is enough. If your game is extracted already, press **Choose folder** instead and pick the folder
with `default.xex` in it.

Something goes wrong? Open **Report a problem** in the app. It saves a text file with the logs, which you can attach to an
[issue](https://github.com/punitr2007/ProjectShift/issues). [More about it](docs/android.md#report-a-problem).

**On Windows**

- **With [RecompLauncher](https://recomplauncher.com):** it asks for your disc, checks it, and has the settings, backups of
  your saves and the game's achievements. The `.iso` file is used as it is, nothing is unpacked.
- **Without it:** download the zip from [Releases](https://github.com/punitr2007/ProjectShift/releases/latest), unpack it, and
  start `nfs_shift.exe --game_data_root="D:\path\to\shift.iso"`. A folder with `default.xex` works too.

## What works

| | Android (ARM64) | Windows (x64) |
|---|---|---|
| Menus, first career race | Yes | Yes |
| Speed in a race | 50 fps on average, up to 60 (Snapdragon 8s Gen 3) | 30 fps, the console's limit (RTX 3050 laptop). A higher limit works, but its speed was not measured |
| Picture | Correct | Correct |
| Sound | Yes | Not examined |
| Cutscenes | Yes, with a button to skip them | Not tried |
| Achievements | With RecompLauncher for Android | With RecompLauncher |
| Controls | Touch, or a gamepad | Keyboard, or a gamepad |
| Last tested | 2 January 2027 | 2 January 2027 |

This is an early version. Only the test lap and the first race of the career have been played to the end, and gamepads were
not tested with real hardware.

## Pictures

<p>
<img src="media/race-cockpit.jpg" width="49%" alt="Cockpit view"> <img src="media/race-outside.jpg" width="49%" alt="Outside view">
<img src="media/race-touch.jpg" width="49%" alt="Touch controls on a phone"> <img src="media/start-menu.jpg" width="49%" alt="Start menu of the Android app">
</p>

## On a phone

- **Your game folder** can be anywhere. The app reads it where it is, checks that it is the right version, and needs no
  permission for the rest of your files.
- **Measure this phone** drives the first race by itself for a minute and then chooses quality and frame rate limit.
- **Graphics settings** for resolution, shadows, mirrors, reflections, motion blur, texture filter and more, with a dial
  that shows the frame rate to expect.
- **Touch controls** with analog steering by sliding or tilting. A gamepad replaces them.
- **Report a problem** saves the logs and details of the phone in one text file, for an issue here.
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
# 1. The SDK, with the changes of this project
git clone --recursive --branch v0.15.0 https://github.com/rexglue/rexglue-sdk.git
git -C rexglue-sdk apply ../sdk-patches/rexglue-v0.15.0-android.patch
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

# Or make the download: a zip in project\out, without game files
powershell -ExecutionPolicy Bypass -File tools\package.ps1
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
- Reading the disc image itself on phones too, so that it does not have to be unpacked
- Testing the rest of the career: other tracks, cars and races with many opponents

## About

I am Punit Ranjan, a student. I build ProjectShift alone, in the free time my studies leave me, so new versions come when I
find that time.

If you like it and want to give something, you can, with any UPI app from India. You never have to: everything here is free,
nothing is kept back, and I go on with it either way. Gifts are for my work on this project, not for the game.

<img src="media/donate-upi.png" width="180" alt="UPI QR code for punitr2007@okaxis">

UPI ID: `punitr2007@okaxis`

## How AI was used

Most of the code and documents here were written with an AI tool (Claude), under my direction and tested on my own phones and
PC.

- **Made with AI:** the Android app, the code for this game, the SDK changes, scripts, guides, and the icon, logo and store art,
  which are drawn by code.
- **Not made with AI:** the game itself with its cars, tracks, voices and music, the screenshots and video, and the translation
  of the game's code, which ReXGlue does by fixed rules.

## Layout

| Path | Contents |
|---|---|
| `project/` | Manifest, function overrides, the code written for this game |
| `android/` | The Android app, build and test scripts |
| `sdk-patches/` | Changes to ReXGlue v0.15.0, most of them for speed on phones |
| `tools/` | Scripts for Windows: unpack a disc, start the game, make the download |
| `recomplauncher.json` | Tells [RecompLauncher](https://recomplauncher.com) how to set up and start the Windows version |
| `docs/` | [Android guide](docs/android.md), [speed on a phone](docs/performance.md), [findings](docs/findings.md) |
| `media/` | Pictures and video |

## Credits

[ReXGlue SDK](https://github.com/rexglue/rexglue-sdk) does the recompilation and provides the runtime. Its GPU emulation
derives from [Xenia](https://xenia.jp/). Achievements reach RecompLauncher through
[Recomp Achievements](https://github.com/elripalda/RecompAchievements). [SDL](https://libsdl.org/) handles window, input and sound. The idea of cutting the
disc image shorter while extracting it is from [HatchZip](https://github.com/xevrion/hatchzip). [AI helped](#how-ai-was-used) with
much of it.

## License

[MIT](LICENSE) for the code and documentation in this repository. It grants no rights to the game. The patch in
[sdk-patches/](sdk-patches/) modifies the ReXGlue SDK and stays under the SDK's BSD 3-Clause license.
