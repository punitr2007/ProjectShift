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

## Function overrides

[project/config/functions.toml](../project/config/functions.toml) lists functions that codegen could not find, and binds the
console's fibers to fibers of the host.
