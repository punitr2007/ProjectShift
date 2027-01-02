# Speed on a phone

What made the game slow on a phone, what fixed it, and what is left. Measured on 24 December 2026 on an iQOO Neo 10R
(Snapdragon 8s Gen 3, Adreno 735, 8 GB, Android 17, not rooted) in the first career race, Brands Hatch Indy, from the
cockpit.

## Results

A whole lap, driven by the game's own AI so that every run is the same. No frame rate limit, phone already warm, average
of 20 seconds:

| Lines of the 3D picture | Average | Slowest second |
|---|---|---|
| 360 | 59 fps | 50 |
| 576 (the default) | 50 fps | 42 |
| 720 (as on the console) | 45 fps | 39 |

The app starts with 576 lines and a limit of 60. The console game itself stops at 30.

What each change gave is easier to compare with the car standing at the start of the race, always in the same place:

| Step | Frame time | Frames per second |
|---|---|---|
| Before (720 lines, 4 samples per pixel) | 104 ms | 9.6 |
| Uploads moved out of render passes, MSAA off | 59 ms | 17 |
| Scene drawn once instead of in three strips | 52 ms | 19 |
| 576 lines instead of 720 | 46 ms | 22 |
| Finished targets drawn straight into textures | 43 ms | 23 |
| Shaders made for the textures they get, faster pixel maths | 35 ms | 29 |
| The game's limit of 30 lifted, clears without MSAA | 27 ms | 37 |
| Waiting loops sleep, a second thread submits the commands | 23 ms | 44 |
| No needless copies between render targets | 17 ms | 58 |
| Mirrors and reflections in every other frame | 16 ms | 62 |

## What was in the way

The game was never too heavy for the phone. Emulating the Xbox 360's video memory was.

1. **Render passes.** A phone GPU draws in small tiles in fast memory. Starting a pass loads the picture from RAM and
   ending it stores it again. The emulation split a frame into 230 to 500 passes, most of them with a single draw. Now it
   is about 90, and few of them are large.
2. **MSAA.** On the console four samples per pixel cost next to nothing. Here every pass moved four times the data. And
   because the picture did not fit into the console's 10 MB of video memory, the scene was drawn three times. Without MSAA
   it is drawn once. That also corrected the washed-out colours.
3. **Shaders that could do everything.** One translated shader handled every texture format and every special case of the
   console's arithmetic while it ran. The heaviest pixel shader had 5,391 instructions. Made for the textures it really
   gets, it has 1,076.
4. **Copies nobody reads.** All render targets share the console's video memory. When one takes over memory from another,
   the emulation converts the old contents, although the game usually draws over all of it. A clear is the exception:
   Direct3D clears colours by writing to the same memory as depth, so contents that come from a clear are still copied.
5. **Waiting at full speed.** The game had six hardware threads to itself, so it waits by asking again and again. On the
   phone 56 % of all CPU work was waiting. That heated the phone, and heat lowers the clock of the GPU.
6. **The limit of 30.** The game shows a picture at every second refresh of a 60 Hz screen. Its clock and physics follow
   real time, so a faster refresh does not speed the game up: 25.02 seconds of lap time took 25.00 seconds.

## Sound

The sound was choppy although it never ran out of data. Android asks for 20 ms of sound at once. The runtime then asked
the game for four blocks within 1.5 ms, while the console asks for one every 5.3 ms. The game counts on that: its mixer was
overtaken and left 4 to 8 holes per second. The runtime now asks evenly and keeps the blocks in a queue of about 35 ms.
What remains, about 0.3 jumps per second, are sounds that the game starts or stops at the edge of a block.

## Leaving the app

Coming back from another app used to crash the game, because Android had replaced its window. Now the renderer follows
the window. While the app is away the game's clock stands still and it uses about 1 % of one core. When it comes back to a
race it opens the game's own pause menu.

## GPU drivers

The phone's own driver is the fastest one tried: 59.3 ms for a frame that took 61.4 ms with a newer Qualcomm driver and
62.6 and 66.0 ms with two versions of Turnip. The app has no driver of its own.

## What is left

GPU time of a frame with 576 lines while the car stands, 15 ms in all. A lap at speed takes about 5 ms more, and where
those go has not been measured yet.

| Part | ms |
|---|---|
| The scene | 6.6 |
| Four shadow maps | 2.3 |
| Bloom, exposure and the final picture | 3.2 |
| Mirrors, in every other frame | 1.2 |
| Gauges and texts | 0.6 |
| Copies between targets and to textures, last conversion | 1.1 |

- **Heat.** After some minutes the phone lowers its clocks. A limit of 40, or fewer lines, keeps it cooler. In a run of six
  minutes nothing failed.
- **One track.** Only the first race was measured. Races with many cars will be slower.
- **Half precision in pixel shaders** could save more, but needs to know which values may lose precision.
- **A renderer without the console's video memory** would remove most of what is left of points 1 and 4. That is a project
  of its own.

## Settings

The changes to the ReXGlue SDK are in [sdk-patches](../sdk-patches/). They are settings that are off by default, so other
games are not affected. The Android app turns them on.

| Setting | What it does |
|---|---|
| `gpu.vulkan.hoist_uploads`, `gpu.vulkan.merge_passes` | Fewer render passes |
| `gpu.vulkan.resolve_to_texture` | Draws a finished target into the texture that reads it |
| `gpu.vulkan.specialize_textures`, `gpu.vulkan.fast_pixel_math` | Smaller shaders |
| `gpu.vulkan.fast_vertices` | Smaller vertex shaders. The middle one went from 1,271 to 374 instructions |
| `gpu.vulkan.dynamic_rendering=false` | Render pass objects. The Adreno driver needs half the processor time for them |
| `gpu.vulkan.clear_without_msaa` | Clears with the sample count of the target |
| `gpu.vulkan.submission_thread` | Submits commands on a thread of its own |
| `gpu.xenos.skip_transfers` | Leaves out copies the game draws over |
| `gpu.xenos.swap_color_grade` | More contrast and saturation in the last step: `none`, `natural`, `vivid`, `strong` |

The game's own part is in [project/src](../project/src/), as settings that start with `shift_video`: `scene_height`, `msaa`,
`frame_rate`, `shadow_size`, `mirrors`, `reflections` and `motion_blur`. They work on Windows too.

## The processor

The game's code can be compiled with a profile of a race, which makes its work per frame 9 % less:

1. Configure with `-DNFSSHIFT_PROFILE=generate`, build, install, drive, and go to the home screen. The game writes
   `race.profraw` into its external files folder.
2. `llvm-profdata merge race.profraw -o race.profdata`
3. Configure with `-DNFSSHIFT_PROFILE=<path>/race.profdata` and build again.

On a hot phone this does not raise the frame rate, as the GPU is the limit there. A race of five minutes stays at about 50 fps
with the limit of 60.
