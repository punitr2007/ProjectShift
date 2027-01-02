// nfs_shift - ReXGlue Recompiled Project

#include "generated/default/nfs_shift_funcs.h"
#include "achievements.h"
#include "race_start.h"
#include "video_options.h"

#include <atomic>
#include <bit>
#include <chrono>
#include <unordered_map>

#include <rex/logging/log_category.h>
#include <rex/platform.h>
#include <rex/platform/thread.h>
#include <rex/ppc/hook.h>
#include <rex/ppc/midasm.h>

std::atomic<RaceStart> g_race_start{RaceStart::kOff};
std::atomic<bool> g_in_background{false};
std::atomic<i64> g_last_race_frame{0};
std::atomic<i64> g_last_video_frame{0};
std::atomic<i64> g_last_skip_question{0};
std::atomic<bool> g_is_paused{false};
std::atomic<bool> g_is_ai_driving{false};
std::atomic<bool> g_is_player_driving{true};
std::atomic<bool> g_has_race_started{false};
VideoOptions g_video_options;

namespace {

i64 GetTime() { return std::chrono::steady_clock::now().time_since_epoch().count(); }

}  // namespace

// Pixels of a view's relative viewport (r3) on its render target (r4), written to r5. The scene is drawn through
// the default target, which has the size of the 1280x720 output, after sub_8267A6C8 pointed the device at the
// scene's own surface. With shift_video.scene_height that surface is smaller, so the viewport is reduced with it.
REX_HOOK_RAW(sub_8266BBD8) {
  const u32 target = ctx.r4.u32, viewport = ctx.r5.u32;
  __imp__sub_8266BBD8(ctx, base);
  const u32 renderer = REX_LOAD_U32(0x83122A1C);
  const u32 post_processing = REX_LOAD_U32(renderer + 764);
  const u32 device = REX_LOAD_U32(ctx.r31.u32 + 4376);  // Both callers keep the rendering context in r31.
  if (post_processing == 0 || target != REX_LOAD_U32(renderer + 748) ||
      REX_LOAD_U32(device + 12448) != REX_LOAD_U32(post_processing + 104)) {
    return;
  }
  const u32 layout = REX_LOAD_U32(renderer + 1020);  // Output width and height, and the scene's at +92.
  for (u32 i = 0; i < 4; ++i) {
    const u32 axis = 4 * (i % 2);
    REX_STORE_U32(viewport + 4 * i, REX_LOAD_U32(viewport + 4 * i) * REX_LOAD_U32(layout + 92 + axis) /
                                        REX_LOAD_U32(layout + axis));
  }
}

// Values the renderer fills in for effects, by id (r3). SSAORenderWidthHeight (25) is the size of the output, but the
// effects divide pixel positions in the scene by it.
REX_HOOK_RAW(sub_8265D308) {
  const bool is_scene_size = ctx.r3.u32 == 25;
  __imp__sub_8265D308(ctx, base);
  if (is_scene_size) {
    const u32 layout = REX_LOAD_U32(REX_LOAD_U32(0x83122A1C) + 1020);
    for (u32 i = 0; i < 8; i += 4) {
      REX_STORE_U32(ctx.r3.u32 + i, std::bit_cast<u32>(float(REX_LOAD_U32(layout + 92 + i))));
    }
  }
}

// The motion blur's copy of the picture is created with the size of the scene (in sub_82658BB0), but the game fills
// it from the output. With a smaller scene it would hold only a corner of the picture.
REX_MIDASM_HOOK(MotionBlurFrameSize, (const rex::be_u32* layout, PPCRegister& width, PPCRegister& height)) {
  width.u64 = layout[0];
  height.u64 = layout[1];
}
REX_MIDASM_AT(MotionBlurFrameSize, 0x82658C0C, after, r28, r10, r9);

// cGameApp::AddEvent_EnterRace: the boot presses of start_in_race end here.
REX_HOOK_RAW(sub_82FC73B0) {
  RaceStart wanted = RaceStart::kWanted;
  if (g_race_start.compare_exchange_strong(wanted, RaceStart::kStarted)) {
    REXSYS_INFO("start_in_race: entering the race");
  }
  g_is_player_driving = true;  // Until the game says otherwise.
  g_has_race_started = false;
  __imp__sub_82FC73B0(ctx, base);
}

// Width and height of the four shadow maps, set in CShadowControl::Init: 1024 as a number, then as a float. The rest
// is made from these.
REX_MIDASM_HOOK(ShadowMapSize, (PPCRegister& size)) {
  size.u64 = u64(g_video_options.shadow_size);
}
REX_MIDASM_AT(ShadowMapSize, 0x8267EA5C, after, r10);
REX_MIDASM_HOOK(ShadowMapWidth, (PPCRegister& width)) {
  width.f64 = g_video_options.shadow_size;
}
REX_MIDASM_AT(ShadowMapWidth, 0x8267EA74, after, f0);

// Who drives the player's car (r4): 0 the player, 2 the computer, as before a rolling start and after the finish. f1 is
// the delay and r6 a message on the screen. The game's own switch "Online_AiControl" changes it here too.
REX_HOOK_RAW(sub_82EF4288) {
  g_is_player_driving = ctx.r4.u32 != 2;
  if (g_is_player_driving) {
    g_has_race_started = true;
  }
  if (g_is_ai_driving) {
    ctx.r4.u64 = 2;
    ctx.r6.u64 = 0;
  }
  __imp__sub_82EF4288(ctx, base);
}

// A frame of a race. The menus have another function.
REX_HOOK_RAW(sub_82F45B70) {
  g_last_race_frame = GetTime();
  __imp__sub_82F45B70(ctx, base);
}

// The update of the video manager (r3), once a frame while it has videos. It has just looked at A, B and START, which set
// the flag to skip (+76) if the video allows that (+80). Here all do, and test runs skip them without a button.
REX_HOOK_RAW(sub_82E2C950) {
  const u32 manager = ctx.r3.u32;
  REX_STORE_U32(manager + 80, 1);
  if (g_race_start != RaceStart::kOff) {
    REX_STORE_U32(manager + 76, 1);
  }
  __imp__sub_82E2C950(ctx, base);
  if (REX_LOAD_U32(manager + 12) != 0) {
    g_last_video_frame = GetTime();
  }
}

// The video manager closes its player: the video is over or skipped.
REX_HOOK_RAW(sub_82E2CBC0) {
  g_last_video_frame = 0;
  __imp__sub_82E2CBC0(ctx, base);
}

// The condition "Select IsJustOn" in the scripts of the scenes before a race. The game looks at it in every frame of a scene
// that A skips.
REX_HOOK_RAW(sub_82EBB8C0) {
  g_last_skip_question = GetTime();
  __imp__sub_82EBB8C0(ctx, base);
}

// SetPaused(r4), for the pause menu and the screens before and after a race.
REX_HOOK_RAW(sub_82F38630) {
  g_is_paused = ctx.r4.u32 != 0;
  __imp__sub_82F38630(ctx, base);
}

// Render job of the mirrors' picture. The renderer records an empty command buffer when a job draws nothing, and the
// mirrors go on showing the last picture.
REX_HOOK_RAW(sub_82F71538) {
  RaceStart started = RaceStart::kStarted;
  g_race_start.compare_exchange_strong(started, RaceStart::kVisible);
  static std::atomic<i32> count{0};
  const i32 nth = g_video_options.mirrors;
  if (nth != 0 && count++ % nth == 0) {
    __imp__sub_82F71538(ctx, base);
  }
}

// CDynamicEnvMap's update (r3) draws some sides of the cube the cars reflect. The first one draws all six (+536).
REX_HOOK_RAW(sub_8249ABA8) {
  static std::unordered_map<u32, i32> counts;  // Only the main thread gets here.
  const i32 nth = g_video_options.reflections;
  if (REX_LOAD_U32(ctx.r3.u32 + 536) != 0 || (nth != 0 && counts[ctx.r3.u32]++ % nth == 0)) {
    __imp__sub_8249ABA8(ctx, base);
  }
}

// CMotionBlurControl's picture for this frame, 0 for none.
REX_HOOK_RAW(sub_82694688) {
  if (g_video_options.motion_blur) {
    __imp__sub_82694688(ctx, base);
  } else {
    ctx.r3.u64 = 0;
  }
}

// Opens, makes or replaces something the player keeps (r5: type at +4, 1 for a saved game). The last four bits of r6 say
// how, and 3 opens only what exists.
REX_HOOK_RAW(sub_826EFFA0) {
  const bool opens_save = ctx.r5.u32 != 0 && REX_LOAD_U32(ctx.r5.u32 + 4) == 1 && (ctx.r6.u32 & 0xF) == 3;
  __imp__sub_826EFFA0(ctx, base);
  if (opens_save) {
    OnSaveOpened();
  }
}

#if REX_PLATFORM_ANDROID
// The console gave the game all its hardware threads, so it waits by asking again at once. On a phone that keeps
// three big cores at full speed, and the heat takes the clocks away from the threads that work and from the GPU.

// Sleep(r3 milliseconds), at the end of each round of a thread that runs its processes when their time comes. Each
// process catches up from the clock, so it may start a little late.
REX_HOOK_RAW(sub_822D9428) {
  if (ctx.r3.u32 == 0) {
    rex::platform::SleepFor(std::chrono::microseconds(g_in_background ? 50'000 : 500));
  }
  __imp__sub_822D9428(ctx, base);
}

// One round of Direct3D's waits for the GPU (r3 is the state of the wait). Every frame waits, so this is also where the
// game stops while the app is in the background.
REX_HOOK_RAW(sub_823A0310) {
  rex::platform::SleepFor(std::chrono::microseconds(100));
  if (g_in_background) {
    while (g_in_background) {
      rex::platform::SleepFor(std::chrono::milliseconds(20));
    }
    // The time of the GPU's last progress. After 5 s without any, Direct3D reports a hang.
    REX_STORE_U32(ctx.r3.u32 + 12, REX_LOAD_U32(REX_LOAD_U32(ctx.r13.u32 + 256) + 88));
  }
  __imp__sub_823A0310(ctx, base);
}
#endif
