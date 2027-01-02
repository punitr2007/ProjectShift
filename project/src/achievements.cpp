#include "achievements.h"

#include <atomic>
#include <utility>

#include <rex/logging/log_category.h>

#include <rl_achievements.h>

namespace {
std::atomic<bool> g_save_opened{false};
}  // namespace

void OnSaveOpened() { g_save_opened = true; }

void LauncherAchievements::Start(rex::xam::IAchievementManager& manager) {
  rl_ach_set_info(nullptr, NFSSHIFT_VERSION);
  const std::vector<rex::Achievement> achievements = manager.ListAchievements();
  for (const rex::Achievement& achievement : achievements) {
    rl_ach_native_define(achievement.id, achievement.label.c_str(), achievement.description.c_str(),
                         achievement.gamerscore);
  }
  const bool is_connected = rl_ach_init("x360", nullptr, nullptr) != 0;
  REXSYS_INFO("achievements: {} in the game, RecompLauncher is {}", achievements.size(),
              is_connected ? "connected" : "not there");
  if (is_connected) {
    for (const rex::Achievement& achievement : achievements) {
      if (manager.IsUnlocked(achievement.id)) {
        rl_ach_native_earlier(achievement.id);
      }
    }
  }
  listener_ = manager.RegisterNotificationCallback([this](const rex::xam::AchievementEvent& event) {
    std::lock_guard lock(mutex_);
    unlocked_.push_back(event.achievement.id);
  });
}

bool LauncherAchievements::Update() {
  // First the save: what unlocks right after it may come from it.
  if (g_save_opened.exchange(false)) {
    rl_ach_save_loaded();
  }
  std::vector<u32> unlocked;
  {
    std::lock_guard lock(mutex_);
    unlocked.swap(unlocked_);
  }
  for (const u32 id : unlocked) {
    rl_ach_native(id);
  }
  rl_ach_frame();
  return rl_ach_quiet_toasts() != 0;
}

void LauncherAchievements::SetCasual(const char* reason) { rl_ach_casual(reason); }

void LauncherAchievements::Stop() {
  listener_ = {};
  rl_ach_shutdown();
}
