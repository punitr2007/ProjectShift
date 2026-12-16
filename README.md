<div align="center">

# 🏁 ProjectShift

**Need for Speed: SHIFT (Xbox 360), statically recompiled to native Windows and Android**

![Windows](https://img.shields.io/badge/Windows-playable-brightgreen)
![Android](https://img.shields.io/badge/Android-experimental-orange)
![SDK](https://img.shields.io/badge/ReXGlue-v0.15.0-blue)
![Assets](https://img.shields.io/badge/game%20files-not%20included-lightgrey)

</div>

> [!IMPORTANT]
> This repository has **no game files, game code or keys**. You need your own copy of the disc. The recompiled C++ is generated on your machine from your `default.xex` and is never committed.
> Unofficial fan project, not affiliated with or endorsed by Electronic Arts or Slightly Mad Studios. "Need for Speed" is a trademark of Electronic Arts.

## Status

| | Windows (x64) | Android (arm64) |
|---|---|---|
| Boots, menus, races | ✅ | ✅ on a Snapdragon 8s Gen 3 phone |
| Speed | 30 fps in a race (RTX 3050 laptop) | ⚠️ 4–10 fps, GPU-bound |
| Input | Keyboard ✅ · gamepad via SDL3/XInput (not verified with hardware) | On-screen touch controls |
| Image | ⚠️ washed out (sky blown, low contrast) | ⚠️ same |

See [docs/findings.md](docs/findings.md) for what was tried.

## How it works

```mermaid
flowchart LR
  A[Your disc image] -->|tools/extract.ps1| B[game/]
  B -->|rexglue codegen| C[project/generated/ C++]
  C -->|Clang + ReXGlue runtime| D[nfs_shift.exe / libmain.so]
```

## Build on Windows

**Requirements:** Windows 10/11 x64, Git, CMake 3.25+, Ninja, LLVM/Clang 20+ (tested with 23), Visual Studio Build Tools (Windows SDK), Python 3. About 10 GB free.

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

> These steps are written from a working local setup; they have not been re-run from a fresh clone. Please open an issue if one fails.

## Controls

| Action | Keys |
|---|---|
| Throttle / brake | `W` / `S` |
| Steer | `A` / `D` |
| A / B / X / Y | `Space` / `Backspace` / `Q` / `E` |
| LB / RB | `C` / `V` |
| Start / Back | `P` / `Tab` |

A connected pad is detected and takes over from the keyboard. The full mapping is in [project/src/main.cpp](project/src/main.cpp).

### Scripted input (benchmarking)

`--shift_input.script="20:a,62:start,74:a,108:a"` presses buttons at those seconds after launch, which takes a first run into the test lap without touching anything. Ranges such as `40-60:rt` hold a button.

## Android

See [docs/android.md](docs/android.md). It needs the patch in [sdk-patches/](sdk-patches/) applied to the SDK.

## Layout

| Path | Contents |
|---|---|
| `project/` | Manifest, function overrides, host source |
| `android/` | Gradle app, touch controls, build and test scripts |
| `sdk-patches/` | ReXGlue v0.15.0 changes for Android |
| `tools/` | Disc extraction and launch scripts |
| `docs/` | Android guide and findings |

## Credits

[ReXGlue SDK](https://github.com/rexglue/rexglue-sdk) does the recompilation and provides the runtime (its patch here stays under its BSD 3-Clause license). The GPU emulation in it derives from Xenia.

## License

[MIT](LICENSE) for the code and documentation in this repository. It grants no rights to the game. The patch in [sdk-patches/](sdk-patches/) modifies the ReXGlue SDK and stays under the SDK's BSD 3-Clause license.
