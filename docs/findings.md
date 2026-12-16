# Findings

## Washed-out race image (open)

Happens on Windows, the emulator and a phone, with both Vulkan and Direct3D 12, so it is in the shared GPU emulation or guest-facing layer. No change from: `readback_resolve=fast`, `render_target_path` (fsi/fbo), `direct_host_resolve=false`, `gamma_render_target_as_unorm16`. The game's gamma ramp is near identity. Next step: capture a frame in RenderDoc and inspect the tone-mapping pass.

## Android speed (open)

- The phone is GPU-bound: the command processor mostly waits on the GPU.
- Predicated tiling is not the cause (about 300 packets skipped against 24,000 run).
- Cheaper host thread-priority queries and a `pthread_rwlock_t` lock (both in the patch) reduce overhead but did not change fps.
- Ideas: a Turnip driver through libadrenotools, resolution scale below 1x, a native renderer.

## Game-specific fixes

[project/config/functions.toml](../project/config/functions.toml) lists functions codegen could not discover, and binds the XDK cooperative fiber routines to host fiber shims.
