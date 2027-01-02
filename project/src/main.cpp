// nfs_shift - ReXGlue Recompiled Project

#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cstdlib>
#include <filesystem>
#include <fstream>
#include <string>
#include <string_view>
#include <thread>
#include <utility>
#include <vector>

#include <rex/app/title_app.h>
#include <rex/apu/audio_system.h>
#include <rex/chrono.h>
#include <rex/gpu/graphics_system.h>
#include <rex/hid/input_system.h>
#include <rex/hid/pad.h>
#include <rex/input_keys.h>
#include <rex/kernel/guest_memory.h>
#include <rex/kernel/object/notification_broadcaster.h>
#include <rex/kernel/title_runtime.h>
#include <rex/platform.h>
#include <rex/logging/log_category.h>
#include <rex/result.h>
#include <rex/setting.h>
#include <rex/settings_registry.h>
#include <rex/ui/ui_system.h>

#include "generated/default/nfs_shift_init.h"
#include "achievements.h"
#include "race_start.h"
#include "video_options.h"

#if REX_PLATFORM_ANDROID
#include <jni.h>

#include "android_game_files.h"
#endif

namespace {

enum class ActiveInputMode : u8 {
  kUnknown,
  kKeyboard,
  kController,
};

constexpr std::string_view ModeLabel(ActiveInputMode mode) {
  switch (mode) {
    case ActiveInputMode::kKeyboard:
      return "Keyboard";
    case ActiveInputMode::kController:
      return "Controller";
    case ActiveInputMode::kUnknown:
      return "Unknown";
  }
  return "Unknown";
}

/** TouchControls.java has the same numbers. */
enum class Controls {
  kMenu,
  kDrive,
  kWatch, /**< A scene that goes on by itself. */
  kSkip,  /**< A video, or a scene that A skips. */
};

struct KeybindDefault {
  std::string_view setting;
  std::string_view binding;
};

// Need for Speed: SHIFT racing + menu keyboard mapping for Xbox 360 user 0.
// Menus navigate via Left Stick (W/S/A/D and Arrow keys) or D-Pad (Numpad 8/2/4/6, Shift+Arrows),
// confirm with Space/Return, and go back with Backspace/N.
// Driving uses W/Up (gas), S/Down (brake/reverse), A/Left & D/Right (steer),
// Space (handbrake), N (nitrous), C/V (shift down/up), Q/E (camera/look back). This is the game's "Config 1".
constexpr auto kShiftKeybinds = std::to_array<KeybindDefault>({
    {"hid.keybind_right_trigger", "W,Up"},
    {"hid.keybind_left_trigger", "S,Down"},
    {"hid.keybind_lstick_left", "A,Left"},
    {"hid.keybind_lstick_right", "D,Right"},
    {"hid.keybind_lstick_up", "W,Up"},
    {"hid.keybind_lstick_down", "S,Down"},
    {"hid.keybind_a", "Space,Return"},
    {"hid.keybind_b", "Backspace,N"},
    {"hid.keybind_x", "Q,Z"},
    {"hid.keybind_y", "E,R"},
    {"hid.keybind_left_shoulder", "C,1"},
    {"hid.keybind_right_shoulder", "V,3"},
    {"hid.keybind_lstick_press", "F"},
    {"hid.keybind_rstick_up", "I"},
    {"hid.keybind_rstick_down", "K"},
    {"hid.keybind_rstick_left", "J"},
    {"hid.keybind_rstick_right", "L"},
    {"hid.keybind_rstick_press", "U"},
    {"hid.keybind_dpad_up", "Numpad8,Shift+Up"},
    {"hid.keybind_dpad_down", "Numpad2,Shift+Down"},
    {"hid.keybind_dpad_left", "Numpad4,Shift+Left"},
    {"hid.keybind_dpad_right", "Numpad6,Shift+Right"},
    {"hid.keybind_back", "Tab"},
    {"hid.keybind_start", "P,Escape"},
    {"hid.keybind_guide", ""},
});

// Mapped driving/menu keys polled lock-free on the UI thread to auto-switch
// back from Controller -> Keyboard without triggering on overlay hotkeys (F3 / Backtick).
constexpr auto kSwitchTriggerKeys = std::to_array<rex::VirtualKey>({
    rex::VirtualKey::kW,       rex::VirtualKey::kA,       rex::VirtualKey::kS,
    rex::VirtualKey::kD,       rex::VirtualKey::kUp,      rex::VirtualKey::kDown,
    rex::VirtualKey::kLeft,    rex::VirtualKey::kRight,   rex::VirtualKey::kSpace,
    rex::VirtualKey::kReturn,  rex::VirtualKey::kBack,    rex::VirtualKey::kEscape,
    rex::VirtualKey::kTab,     rex::VirtualKey::kQ,       rex::VirtualKey::kE,
    rex::VirtualKey::kR,       rex::VirtualKey::kZ,       rex::VirtualKey::kN,
    rex::VirtualKey::kC,       rex::VirtualKey::kV,       rex::VirtualKey::kF,
    rex::VirtualKey::kP,       rex::VirtualKey::kI,       rex::VirtualKey::kJ,
    rex::VirtualKey::kK,       rex::VirtualKey::kL,       rex::VirtualKey::kU,
    rex::VirtualKey::k1,       rex::VirtualKey::k3,       rex::VirtualKey::kNumpad2,
    rex::VirtualKey::kNumpad4, rex::VirtualKey::kNumpad6, rex::VirtualKey::kNumpad8,
});

bool IsMappedKeyDown(const rex::hid::IInputSystem& input) {
  for (const rex::VirtualKey key : kSwitchTriggerKeys) {
    if (input.IsKeyDown(key)) {
      return true;
    }
  }
  return false;
}

bool IsPadNonNeutral(const rex::hid::PadState& state) {
  constexpr u8 kTriggerThreshold = 30;
  constexpr i32 kThumbThreshold = 7849;
  if (state.buttons != 0 || state.left_trigger >= kTriggerThreshold ||
      state.right_trigger >= kTriggerThreshold) {
    return true;
  }
  return std::abs(static_cast<i32>(state.thumb_lx)) >= kThumbThreshold ||
         std::abs(static_cast<i32>(state.thumb_ly)) >= kThumbThreshold ||
         std::abs(static_cast<i32>(state.thumb_rx)) >= kThumbThreshold ||
         std::abs(static_cast<i32>(state.thumb_ry)) >= kThumbThreshold;
}

class ShiftInputSettings final : public rex::SettingOwner {
 public:
  ShiftInputSettings() : SettingOwner("shift_input") {}

  REX_SETTING(bool, auto_switch, true,
              "Automatically switch between keyboard and controller mappings");
  REX_SETTING(std::string, script, "",
              "Test script of timed button presses, in seconds since start, for benchmarks. "
              "\"20:start,26:a,40-60:rt\" presses START at 20 s, A at 26 s and holds gas from 40 to "
              "60 s. Buttons: a b x y start back up down left right lb rb lt rt");
  REX_SETTING(bool, start_in_race, false,
              "Test runs: answer the boot screens and the menu by itself until the first career race "
              "starts. Needs a profile without progress",
              rex::kNoSave);
  REX_SETTING(bool, ai_driver, false,
              "Test runs: the computer drives the player's car",
              rex::kNoSave);
  REX_SETTING(std::filesystem::path, benchmark, "",
              "Start in the first career race with start_in_race and ai_driver, measure it, and write the average "
              "frame rate and that of the slowest second to this file",
              rex::kNoSave);
};

class ShiftVideoSettings final : public rex::SettingOwner {
 public:
  ShiftVideoSettings() : SettingOwner("shift_video") {}

  REX_SETTING(i32, msaa, 4,
              "Samples per pixel of the 3D scene: 4 as on the console, 2, or 0. At 720 lines the console draws the "
              "scene in three strips with 4 samples and two with 2, because it does not fit its video memory "
              "otherwise. With 0 it is drawn once, which is far less work for a phone",
              rex::Allowed("4", "2", "0"), rex::kRequiresRestart);
  REX_SETTING(i32, scene_height, 720,
              "Lines the 3D scene is drawn with, always 16:9. The game enlarges it to 1280x720 and draws the "
              "gauges and menus on top at full size",
              rex::Allowed("720", "648", "576", "504", "432", "360"), rex::kRequiresRestart);
  REX_SETTING(i32, frame_rate, 30,
              "Most frames per second. The console game stops at 30. Its clock and physics do not depend on it",
              rex::Allowed("30", "40", "45", "60", "90", "120"), rex::kRequiresRestart);
  REX_SETTING(i32, shadow_size, 1024, "Width and height of the shadow maps, 1024 on the console",
              rex::Allowed("1024", "512"), rex::kRequiresRestart);
  REX_SETTING(i32, mirrors, 1, "Draw the mirrors' picture in every nth frame, 0 for never", rex::Range{0, 4},
              rex::kRequiresRestart);
  REX_SETTING(i32, reflections, 1, "Renew the surroundings the cars reflect in every nth frame, 0 for never",
              rex::Range{0, 4}, rex::kRequiresRestart);
  REX_SETTING(bool, motion_blur, true, "Blur by movement", rex::kRequiresRestart);
};

/** Height of the strips a scene is drawn in: its color and depth share the console's 2048 tiles of 80x16 samples. */
constexpr u32 GetSceneStripHeight(u32 width, u32 height, u32 samples) {
  const u32 pitch_tiles = (width * (samples == 4 ? 2 : 1) + 79) / 80;
  const u32 max_height = 1024 / pitch_tiles * 16 / (samples ? 2 : 1);
  const u32 strip_count = (height + max_height - 1) / max_height;
  return ((height + strip_count - 1) / strip_count + 31) & ~31u;
}
// The game's own values, in entries 5 and 1 of its table.
static_assert(GetSceneStripHeight(1280, 720, 4) == 256 && GetSceneStripHeight(1280, 720, 2) == 384);
static_assert(GetSceneStripHeight(1280, 720, 0) >= 720);

/**
 * Changes the scene part of the entry the renderer uses in its table of screen layouts (entry 14 of 0x82037AF8,
 * chosen in sub_8264C858): width, height, samples (0, 1 for 2x, 2 for 4x), a zero, the strip count and the strips.
 * The game makes its 1280x720 picture from that, as its entry 11 does from a scene of 1024x600.
 */
rex::Result<void> SetSceneLayout(rex::kernel::GuestMemory& memory, u32 height, u32 samples) {
  constexpr u32 kScene = 0x820384F4;
  const u32 width = height * 16 / 9;
  const u32 strip_height = GetSceneStripHeight(width, height, samples);
  std::vector<u32> words = {width, height, samples / 2, 0, (height + strip_height - 1) / strip_height};
  for (u32 top = 0; top < height; top += strip_height) {
    words.insert(words.end(), {0, top, width, std::min(top + strip_height, height)});
  }
  // The table is in the read only part of the game's image.
  REX_TRY_VOID(memory.Protect(kScene, u32(words.size() * 4), rex::kernel::GuestProtect::kReadWrite));
  for (size_t i = 0; i < words.size(); ++i) {
    REX_TRY_VOID(memory.Store(kScene + u32(i * 4), rex::be_u32(words[i])));
  }
  return rex::Ok();
}

// One step of the test script: a keyboard key held between two times.
struct ScriptStep {
  double start;
  double end;
  rex::VirtualKey key;
  std::string_view name;
  bool down = false;
};

struct ScriptButton {
  std::string_view name;
  rex::VirtualKey key;
};

// The keys the title's default keybinds map to each pad button (see kShiftKeybinds).
constexpr auto kScriptButtons = std::to_array<ScriptButton>({
    {"a", rex::VirtualKey::kSpace},  {"b", rex::VirtualKey::kBack},  {"x", rex::VirtualKey::kQ},
    {"y", rex::VirtualKey::kE},      {"start", rex::VirtualKey::kP}, {"back", rex::VirtualKey::kTab},
    {"up", rex::VirtualKey::kUp},    {"down", rex::VirtualKey::kDown},
    {"left", rex::VirtualKey::kA},   {"right", rex::VirtualKey::kD},
    {"lb", rex::VirtualKey::kC},     {"rb", rex::VirtualKey::kV},
    {"lt", rex::VirtualKey::kS},     {"rt", rex::VirtualKey::kW},
});

std::vector<ScriptStep> ParseScript(std::string_view text) {
  std::vector<ScriptStep> steps;
  size_t i = 0;
  const auto is_separator = [](char c) { return c == ' ' || c == ',' || c == ';'; };
  while (i < text.size()) {
    while (i < text.size() && is_separator(text[i])) ++i;
    size_t j = i;
    while (j < text.size() && !is_separator(text[j])) ++j;
    if (j == i) break;
    const std::string_view step = text.substr(i, j - i);
    i = j;
    const size_t colon = step.find(':');
    bool ok = colon != std::string_view::npos;
    double start = 0.0, end = 0.0;
    const ScriptButton* button = nullptr;
    if (ok) {
      const std::string times(step.substr(0, colon));
      const std::string_view name = step.substr(colon + 1);
      for (const ScriptButton& b : kScriptButtons) {
        if (b.name == name) button = &b;
      }
      char* stop = nullptr;
      start = std::strtod(times.c_str(), &stop);
      if (stop == times.c_str()) {
        ok = false;
      } else if (*stop == '-') {
        end = std::strtod(stop + 1, &stop);
      } else {
        end = start + 0.25;  // a single tap
      }
      ok = ok && button != nullptr && end > start;
    }
    if (!ok) {
      REXHID_WARN("shift_input.script: ignoring step \"{}\"", step);
      continue;
    }
    steps.push_back({start, end, button->key, button->name});
  }
  return steps;
}

}  // namespace

class NfsShiftApp : public rex::app::TitleApp {
 public:
  NfsShiftApp() : TitleApp("nfs_shift", GetRecompiledModule()) { instance_ = this; }

  /** The running app, null before it starts. */
  static NfsShiftApp* GetInstance() { return instance_; }

  f64 GetFrameRate() { return title_.load() ? GetGraphics().GetFrameStats().fps : 0.0; }

  /** What the player can do now. */
  static Controls GetControls() {
    using std::chrono::milliseconds;
    if (IsRecent(g_last_video_frame, milliseconds(1000))) {
      return Controls::kSkip;
    }
    if (g_is_paused || !IsRecent(g_last_race_frame, milliseconds(1000))) {
      return Controls::kMenu;
    }
    if (g_is_player_driving) {
      return Controls::kDrive;
    }
    if (IsRecent(g_last_skip_question, milliseconds(250))) {
      return Controls::kSkip;
    }
    return g_has_race_started ? Controls::kMenu : Controls::kWatch;  // After the finish there are menus.
  }

  bool IsBenchmarkDone() const { return is_benchmark_done_; }

#if REX_PLATFORM_ANDROID
  /** Stops the game while the app is in the background, and tells it as for the console's Guide button. */
  void SetInBackground(bool in_background) {
    g_in_background = in_background;
    rex::Clock::SetGuestClockStopped(in_background);
    constexpr rex::kernel::XNotificationID kSystemUI = 0x9;  // XN_SYS_UI
    if (rex::kernel::TitleRuntime* title = title_) {
      title->GetNotificationBroadcaster().BroadcastNotification(kSystemUI, in_background);
    }
  }
#endif

 protected:
  rex::Result<void> OnConfigure(rex::SettingsRegistry& settings) override {
    REX_TRY_VOID(settings.Register(shift_input_));
    REX_TRY_VOID(settings.Register(shift_video_));
    // RecompLauncher keeps all files of a game in one folder, which it moves, backs up and removes with the game.
    if (const char* data = std::getenv("RECOMPLAUNCHER_DATA"); data && *data) {
      REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "app.root", data));
      REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "app.cache_root", "{app.root}/cache"));
    }
    // Android only has Vulkan, so use it on every platform. --gpu.driver=d3d12 still overrides.
    REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "gpu.driver", "vulkan"));
    // With the console's four samples per pixel the colours are washed out, see docs/findings.md.
    REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "shift_video.msaa", "0"));
    // By default the game gets 480 MB, like on the console. It can need a little more when it goes from a race back to the
    // menu, and crashes when it does not get it.
    REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "runtime.title_memory_mb", "0"));
    // Support both SDL3 and Windows XInput gamepads in priority order.
#if REX_PLATFORM_WIN32
    REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "hid.drivers", "sdl3,xinput"));
#else
    REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "hid.drivers", "sdl3"));
#endif
    // Enable keyboard-to-gamepad mapping by default at the title layer so users
    // without a controller can navigate menus and drive right away.
    REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, "hid.mnk_mode", "true"));
    for (const auto& kb : kShiftKeybinds) {
      REX_TRY_VOID(settings.SetText(rex::SettingLayer::kTitle, kb.setting, kb.binding));
    }
    return rex::Ok();
  }

#if REX_PLATFORM_ANDROID
  rex::Result<std::shared_ptr<rex::filesystem::IFileSystemProvider>> CreateGameSource() override {
    return GetChosenGameFiles();
  }
#endif

  rex::Result<void> OnTitleLaunch(rex::kernel::TitleRuntime& title) override {
    const i32 height = shift_video_.scene_height.Get(), samples = shift_video_.msaa.Get();
    if (height != 720 || samples != 4) {
      REX_TRY_VOID(SetSceneLayout(title.GetGuestMemory(), u32(height), u32(samples)));
    }
    g_video_options = {shift_video_.shadow_size.Get(), shift_video_.mirrors.Get(), shift_video_.reflections.Get(),
                       shift_video_.motion_blur.Get()};
    if (const i32 frame_rate = shift_video_.frame_rate.Get(); frame_rate != 30) {
      // The game shows a picture at every second vertical blank.
      REX_TRY_VOID(GetGraphics().GetSettings().vblank_rate.Set(rex::SettingLayer::kRuntime, 2.0 * frame_rate));
    }
    g_is_ai_driving = shift_input_.ai_driver.Get() || !shift_input_.benchmark.Get().empty();
    achievements_.Start(title.GetAchievementManager());
    if (g_is_ai_driving || shift_input_.start_in_race.Get() || !shift_input_.script.Get().empty()) {
      achievements_.SetCasual("test_run");
    }
    title_ = &title;
    return TitleApp::OnTitleLaunch(title);
  }

  rex::Result<void> OnInit() override {
    auto& hid = GetInput().GetSettings();
    const auto layer = hid.mnk_mode.GetLayer();
    // Respect explicit CLI / config file / environment overrides of hid.mnk_mode.
    respect_explicit_override_ = layer > rex::SettingLayer::kTitle;
    if (!respect_explicit_override_) {
      const bool has_pad = GetInput().GetPadInfo(0).has_value();
      had_physical_pad_ = has_pad;
      const ActiveInputMode initial =
          has_pad ? ActiveInputMode::kController : ActiveInputMode::kKeyboard;
      requested_mode_.store(initial, std::memory_order_relaxed);
      ApplyInputMode(initial, "startup detection");
      StartMonitorThread();
    } else {
      const ActiveInputMode initial =
          hid.mnk_mode.Get() ? ActiveInputMode::kKeyboard : ActiveInputMode::kController;
      active_mode_.store(initial, std::memory_order_relaxed);
      requested_mode_.store(initial, std::memory_order_relaxed);
      REXHID_INFO("Input mode locked by config/CLI override: {}", ModeLabel(initial));
    }
    return rex::Ok();
  }

  void OnRun() override {
    if (rex::app::IsShutdownRequested()) {
      return;
    }
    auto last_report = std::chrono::steady_clock::now();
    const auto run_start = last_report;
    u64 last_audio_gaps = 0;
    script_ = ParseScript(shift_input_.script.Get());
    if (!script_.empty()) {
      REXHID_INFO("shift_input.script: {} steps", script_.size());
    }
    if (shift_input_.start_in_race.Get() || !shift_input_.benchmark.Get().empty()) {
      g_race_start = RaceStart::kWanted;
    }
    while (RunFrame()) {
      const double seconds =
          std::chrono::duration<double>(std::chrono::steady_clock::now() - run_start).count();
      RunScript(seconds);
      RunBootPresses(seconds);
      SyncModeOnUIThread();
      if (const bool is_quiet = achievements_.Update(); is_quiet != is_quiet_) {
        is_quiet_ = is_quiet;
        if (auto set = REX_SETTINGS().SetText(rex::SettingLayer::kRuntime, "ui.achievement_toasts",
                                              is_quiet ? "false" : "true");
            !set) {
          REXSYS_WARN("achievements: {}", set.error().GetDescription());  // An SDK without our patch. Both messages show.
        }
      }
      if (!shift_input_.benchmark.Get().empty()) {
        RunBenchmark();
      }
      // Frame rate in the log every 2 s, to measure performance on phones.
      const auto now = std::chrono::steady_clock::now();
      if (now - last_report >= std::chrono::seconds(2)) {
        last_report = now;
        const rex::gpu::FrameStats stats = GetGraphics().GetFrameStats();
        const rex::apu::AudioStats audio = GetAudio().GetStats();
        REXHID_INFO("perf: {:.0f} fps, {:.1f} ms per frame, {} frames, audio: {} gaps, {} blocks waiting, {:.0f} ms late",
                    stats.fps, stats.frame_time_ms, stats.frame_count, audio.underruns - last_audio_gaps,
                    audio.queued_frames, audio.latency_us / 1000.0);
        last_audio_gaps = audio.underruns;
      }
    }
  }

  void OnTitleUnload(rex::kernel::TitleRuntime& title) override {
    achievements_.Stop();
    TitleApp::OnTitleUnload(title);
  }

  void OnStop() override {
    StopMonitorThread();
    TitleApp::OnStop();
  }

 private:
  // shift_input.benchmark: 20 seconds of the race, from 12 seconds after its first picture, when its textures are loaded.
  void RunBenchmark() {
    using Seconds = std::chrono::duration<f64>;
    if (is_benchmark_done_ || g_race_start != RaceStart::kVisible) {
      return;
    }
    const auto now = std::chrono::steady_clock::now();
    const u64 frames = GetGraphics().GetFrameStats().frame_count;
    if (benchmark_start_ == decltype(benchmark_start_){}) {
      benchmark_start_ = benchmark_second_ = now + std::chrono::seconds(12);
    }
    if (now < benchmark_start_) {
      benchmark_start_frames_ = benchmark_second_frames_ = frames;
      return;
    }
    if (const f64 seconds = Seconds(now - benchmark_second_).count(); seconds >= 1.0) {
      benchmark_lowest_ = std::min(benchmark_lowest_, f64(frames - benchmark_second_frames_) / seconds);
      benchmark_second_ = now;
      benchmark_second_frames_ = frames;
    }
    if (const f64 seconds = Seconds(now - benchmark_start_).count(); seconds >= 20.0) {
      const f64 average = f64(frames - benchmark_start_frames_) / seconds;
      REXHID_INFO("benchmark: {:.1f} fps on average, {:.1f} in the slowest second", average, benchmark_lowest_);
      std::ofstream(shift_input_.benchmark.Get()) << average << ' ' << benchmark_lowest_ << '\n';
      is_benchmark_done_ = true;
    }
  }

  // Presses and releases the script's keys as their times come, through the same path the touch
  // overlay and a keyboard use.
  void RunScript(double seconds) {
    for (ScriptStep& step : script_) {
      const bool want = seconds >= step.start && seconds < step.end;
      if (want == step.down) {
        continue;
      }
      step.down = want;
      rex::InputEvent event;
      event.type = want ? rex::InputEvent::Type::kKeyDown : rex::InputEvent::Type::kKeyUp;
      event.key = step.key;
      GetInput().OnInputEvent(event);
      REXHID_INFO("script: {} {} at {:.1f} s", step.name, want ? "down" : "up", seconds);
    }
  }

  // start_in_race: taps A and START in turn, one a second, until the race is entered. The language,
  // title and profile screens each take one of them; loading times vary too much for a fixed script.
  void RunBootPresses(double seconds) {
    const bool active = g_race_start == RaceStart::kWanted;
    const int second = static_cast<int>(seconds);
    const bool down = active && seconds - second < 0.25;
    if (down == boot_key_down_) {
      return;
    }
    boot_key_down_ = down;
    if (down) {
      boot_key_ = second % 2 ? rex::VirtualKey::kSpace : rex::VirtualKey::kP;
    }
    rex::InputEvent event;
    event.type = down ? rex::InputEvent::Type::kKeyDown : rex::InputEvent::Type::kKeyUp;
    event.key = boot_key_;
    GetInput().OnInputEvent(event);
  }

  // NOTE: Never call locking InputSystem methods (GetPadInfo / GetState) from the UI thread
  // while guest threads are running. SDL3InputDriver::Pump() synchronously calls RunOnUIThread(),
  // which causes an AB-BA deadlock if the UI thread is waiting on InputSystem::State::mutex.
  // Instead, lock-free IsMappedKeyDown() runs on the UI thread, and controller polling runs on a
  // background thread that never blocks shutdown.
  void StartMonitorThread() {
    stop_monitor_.store(false, std::memory_order_relaxed);
    monitor_done_.store(false, std::memory_order_relaxed);
    monitor_thread_ = std::thread([this]() { MonitorLoop(); });
  }

  void StopMonitorThread() {
    if (!monitor_thread_.joinable()) {
      return;
    }
    stop_monitor_.store(true, std::memory_order_relaxed);
    // Keep pumping UI tasks while waiting so any in-flight RunOnUIThread() from SDL3 finishes.
    while (!monitor_done_.load(std::memory_order_acquire)) {
      if (!RunFrame()) {
        break;
      }
    }
    monitor_thread_.join();
  }

  void MonitorLoop() {
    auto& input = GetInput();
    while (!stop_monitor_.load(std::memory_order_relaxed)) {
      std::this_thread::sleep_for(std::chrono::milliseconds(100));
      if (stop_monitor_.load(std::memory_order_relaxed)) {
        break;
      }
      if (respect_explicit_override_ || !shift_input_.auto_switch.Get()) {
        continue;
      }

      const bool has_pad = input.GetPadInfo(0).has_value();
      if (has_pad != had_physical_pad_) {
        had_physical_pad_ = has_pad;
        RequestMode(has_pad ? ActiveInputMode::kController : ActiveInputMode::kKeyboard);
        continue;
      }

      if (!has_pad) {
        if (active_mode_.load(std::memory_order_relaxed) != ActiveInputMode::kKeyboard) {
          RequestMode(ActiveInputMode::kKeyboard);
        }
        continue;
      }

      if (active_mode_.load(std::memory_order_relaxed) == ActiveInputMode::kKeyboard &&
          !IsMappedKeyDown(input)) {
        if (auto reading = input.GetState(0); reading && IsPadNonNeutral(reading->state)) {
          RequestMode(ActiveInputMode::kController);
        }
      }
    }
    monitor_done_.store(true, std::memory_order_release);
  }

  void RequestMode(ActiveInputMode mode) {
    requested_mode_.store(mode, std::memory_order_release);
    if (rex::ui::IUISystem* ui = FindUI()) {
      ui->PostTask([]() {});
    }
  }

  void SyncModeOnUIThread() {
    if (respect_explicit_override_ || !shift_input_.auto_switch.Get()) {
      return;
    }
    auto& input = GetInput();
    if (GetUI().IsFocused() && IsMappedKeyDown(input)) {
      if (active_mode_.load(std::memory_order_relaxed) != ActiveInputMode::kKeyboard) {
        requested_mode_.store(ActiveInputMode::kKeyboard, std::memory_order_relaxed);
        ApplyInputMode(ActiveInputMode::kKeyboard, "keyboard input detected");
      }
      return;
    }

    const ActiveInputMode desired = requested_mode_.load(std::memory_order_acquire);
    if (desired != ActiveInputMode::kUnknown &&
        desired != active_mode_.load(std::memory_order_relaxed)) {
      const char* reason = (desired == ActiveInputMode::kController)
                               ? "controller active/connected"
                               : "no controller / disconnected";
      ApplyInputMode(desired, reason);
    }
  }

  void ApplyInputMode(ActiveInputMode next, std::string_view reason) {
    if (next == active_mode_.load(std::memory_order_relaxed)) {
      return;
    }
    auto& hid = GetInput().GetSettings();
    const bool enable_mnk = (next == ActiveInputMode::kKeyboard);
    if (auto res = hid.mnk_mode.Set(rex::SettingLayer::kRuntime, enable_mnk); !res) {
      REXHID_WARN("Failed to switch hid.mnk_mode ({}): {}", reason, res.error().message);
      return;
    }
    if (enable_mnk && hid.mnk_passthrough.Get()) {
      (void)hid.mnk_passthrough.Set(rex::SettingLayer::kRuntime, false);
    }
    active_mode_.store(next, std::memory_order_release);
    REXHID_INFO("Active input mode switched to {} ({})", ModeLabel(next), reason);

    if (rex::ui::IUISystem* ui = FindUI(); ui && ui->HasWindow()) {
      const std::string title =
          enable_mnk ? "Need for Speed: SHIFT [Keyboard]" : "Need for Speed: SHIFT [Controller]";
      (void)ui->GetSettings().title.Set(rex::SettingLayer::kRuntime, title);
    }
  }

  static bool IsRecent(i64 time, std::chrono::milliseconds span) {
    using Clock = std::chrono::steady_clock;
    return Clock::now().time_since_epoch() - Clock::duration(time) < span;
  }

  static inline NfsShiftApp* instance_ = nullptr;
  std::atomic<rex::kernel::TitleRuntime*> title_ = nullptr;
  std::chrono::steady_clock::time_point benchmark_start_{};
  std::chrono::steady_clock::time_point benchmark_second_{};
  u64 benchmark_start_frames_ = 0;
  u64 benchmark_second_frames_ = 0;
  f64 benchmark_lowest_ = 1000.0;
  std::atomic<bool> is_benchmark_done_ = false;
  ShiftInputSettings shift_input_;
  ShiftVideoSettings shift_video_;
  LauncherAchievements achievements_;
  bool is_quiet_ = false;
  std::vector<ScriptStep> script_;
  bool boot_key_down_ = false;
  rex::VirtualKey boot_key_ = rex::VirtualKey::kSpace;
  std::atomic<ActiveInputMode> active_mode_{ActiveInputMode::kUnknown};
  std::atomic<ActiveInputMode> requested_mode_{ActiveInputMode::kUnknown};
  std::atomic<bool> stop_monitor_{false};
  std::atomic<bool> monitor_done_{true};
  std::thread monitor_thread_;
  bool had_physical_pad_ = false;
  bool respect_explicit_override_ = false;
};

REX_TITLE_APP(NfsShiftApp)

#if REX_PLATFORM_ANDROID
// GameActivity.java. Called on Android's UI thread.
#ifdef NFSSHIFT_WRITE_PROFILE
extern "C" void __llvm_profile_set_filename(const char*);
extern "C" int __llvm_profile_write_file();
#endif
extern "C" JNIEXPORT jfloat JNICALL Java_local_nfsshift_recomp_GameActivity_getFrameRate(JNIEnv*, jclass) {
  NfsShiftApp* app = NfsShiftApp::GetInstance();
  return app ? jfloat(app->GetFrameRate()) : 0.0f;
}
extern "C" JNIEXPORT jint JNICALL Java_local_nfsshift_recomp_GameActivity_getControls(JNIEnv*, jclass) {
  return jint(NfsShiftApp::GetControls());
}
extern "C" JNIEXPORT jboolean JNICALL Java_local_nfsshift_recomp_GameActivity_isBenchmarkDone(JNIEnv*, jclass) {
  NfsShiftApp* app = NfsShiftApp::GetInstance();
  return app && app->IsBenchmarkDone();
}
extern "C" JNIEXPORT void JNICALL Java_local_nfsshift_recomp_GameActivity_setInBackground(JNIEnv*, jclass,
                                                                                        jboolean in_background) {
  if (NfsShiftApp* app = NfsShiftApp::GetInstance()) {
    app->SetInBackground(in_background);
  }
#ifdef NFSSHIFT_WRITE_PROFILE
  if (in_background) {
    const std::string path = std::string(std::getenv("XDG_DATA_HOME")) + "/race.profraw";
    __llvm_profile_set_filename(path.c_str());
    __llvm_profile_write_file();
  }
#endif
}
#endif
