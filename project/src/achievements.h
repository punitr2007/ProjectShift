#pragma once

#include <mutex>
#include <vector>

#include <rex/types.h>
#include <rex/utility.h>
#include <rex/xam/achievement_manager.h>

/** Called when the game opens a save that exists. Any thread. */
void OnSaveOpened();

/**
 * Reports the achievements of the game to RecompLauncher, which shows and keeps them (Recomp Achievements). Does nothing
 * when the game was started without it. All calls except the one for a save belong on the UI thread.
 */
class LauncherAchievements {
 public:
  /** Connects, and reports the achievements the game has and those this player had before. */
  void Start(rex::xam::IAchievementManager& manager);

  /** Once per frame. Returns whether the launcher shows a message for each achievement itself. */
  bool Update();

  /** From now on achievements do not count for rankings, as the player is not the one who drives. */
  void SetCasual(const char* reason);

  void Stop();

 private:
  std::mutex mutex_;
  std::vector<u32> unlocked_;  // Not yet reported. The game unlocks them on threads of its own.
  rex::ScopeGuard listener_;
};
