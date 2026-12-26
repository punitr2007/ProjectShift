# Findings

What was learnt about the game while porting it. For speed on a phone see [performance.md](performance.md).

## Washed-out picture

The 3D picture was too bright and had little contrast, on Windows and Android, with Vulkan and with Direct3D 12. It comes
with the four samples per pixel the game asks for. `--shift_video.msaa=0` draws the scene without them and the colours are
right. The Android app always does that. On Windows it has not been tried, and why the samples cause it is not known.

## How the game keeps time

- It shows a picture at every second vertical blank, so `gpu.vblank_rate` is twice the wanted frame rate.
  `shift_video.frame_rate` sets it. The game's clock and physics follow real time and do not change with it.
- Threads that wait ask again at once. On a phone they have to sleep a little in between (`sub_822D9428`,
  `sub_823A0310`).

## Cutscenes

There are two kinds. The videos in `Movies` are Bink files. The game can skip them with A, B or Start, but its list of videos
forbids that for some, such as the EA logo and the career intro. Skipping those too did no harm. The scenes before a race are
drawn by the engine and follow `Scripts\PreRaceNIS.xml`. A script that can be skipped asks for the A button in every frame, and
that is how the app knows when to show its button. The one of the test lap does not ask, as the cars are already rolling.

## Memory of the game

The SDK gives the game 480 MB by default, like the console. The game stays close to that. Once, on the way from the first race
of the career back to the menu, it wanted more, got nothing, and crashed on writing to address `0x600` (`sub_8306AAB8`). The
same way went well in another session. The log then says `over the title memory budget`. The Android app switches that limit
off with `--runtime.title_memory_mb=0`.

## Drivers of phones

- The Adreno 660 driver (512.530) says that a shader can read 512 MB of a buffer. At exactly that size it reads only zeros,
  and nothing is drawn. The app uses windows of 256 MB at most on Qualcomm GPUs.
- The same driver reads BC textures but does not report them. The app does not use that yet and unpacks them, which takes 415
  instead of 125 MB in a race.

## Where things are

Addresses are those of the PAL `default.xex`. The code for all of them is in
[project/src/nfs_shift_hooks.cpp](../project/src/nfs_shift_hooks.cpp).

| Function | What it does |
|---|---|
| `sub_8264C858` | Chooses the layout of the scene from the table at `0x82037AF8`: size, samples, strips |
| `sub_8267E9C8` | Sets up the four shadow maps |
| `sub_82F71538` | Draws the mirrors |
| `sub_8249ABA8` | Renews the surroundings that cars reflect |
| `sub_82694688` | Chooses the picture for motion blur, 0 for none |
| `sub_82F45B70` | One frame of a race |
| `sub_82F38630` | Pauses the race and lets it go on |
| `sub_82EF4288` | Hands the player's car to the player (0) or the computer (2) |
| `sub_82FC73B0` | Enters a race |
| `sub_82E2C950` | Updates the video manager: skips, closes and starts videos |
| `sub_82E2CBC0` | Closes a video |
| `sub_82EBB8C0` | The condition in a script that asks for the A button |

## Function overrides

[project/config/functions.toml](../project/config/functions.toml) lists functions that codegen could not find, and binds the
console's fibers to fibers of the host.
