#pragma once

#include <rex/types.h>

/** Settings of shift_video that the hooks read. main.cpp sets them before the game starts. */
struct VideoOptions {
  i32 shadow_size = 1024;
  /** Draw the mirrors, or a side of the reflected surroundings, in every nth frame. 0 is never. */
  i32 mirrors = 1;
  i32 reflections = 1;
  bool motion_blur = true;
};

extern VideoOptions g_video_options;
