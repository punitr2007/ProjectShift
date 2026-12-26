#pragma once

#include <atomic>

#include <rex/types.h>

/** State of shift_input.start_in_race, shared by the button presses (main.cpp) and the hooks. */
enum class RaceStart {
  kOff,
  kWanted,  /**< The boot screens and the menu are answered. */
  kStarted, /**< The race was entered and is loading. */
  kVisible, /**< Its cockpit view is drawn. */
};

extern std::atomic<RaceStart> g_race_start;

/** The app is in the background: the game waits. */
extern std::atomic<bool> g_in_background;

/** Host clock of the last frame of a race, in ticks of steady_clock. */
extern std::atomic<i64> g_last_race_frame;
/** The same for a video, 0 after its end. */
extern std::atomic<i64> g_last_video_frame;
/** The same for a scene of a race that can be skipped. */
extern std::atomic<i64> g_last_skip_question;
/** The computer drives the player's car (shift_input.ai_driver). */
extern std::atomic<bool> g_is_ai_driving;
/** It is the player's turn to drive. Not so after the finish. */
extern std::atomic<bool> g_is_player_driving;
/** The player had a turn since the race was entered. */
extern std::atomic<bool> g_has_race_started;
/** The game has paused the race. */
extern std::atomic<bool> g_is_paused;
