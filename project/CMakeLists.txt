# nfs_shift - ReXGlue Recompiled Project
#
# The SDK package provides rexglue_project and the rexglue_setup_* functions.

cmake_minimum_required(VERSION 3.25)
project(nfs_shift VERSION 0.2.2 LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

if (REXSDK_DIR)
  add_subdirectory("${REXSDK_DIR}" rexglue-sdk)
else ()
  find_package(rexglue 0.15.0 REQUIRED CONFIG)
endif ()
rexglue_project(nfs_shift OUTPUT_DIR generated/default)

# Tells RecompLauncher about unlocked achievements. Does nothing when the game was started without it.
include(FetchContent)
FetchContent_Declare(rl_achievements
  GIT_REPOSITORY https://github.com/elripalda/RecompAchievements.git
  GIT_TAG ff8514904c3ef5ea7f914dc8f7b4b3f10e80c747
  SOURCE_SUBDIR sdk)
FetchContent_MakeAvailable(rl_achievements)

# Host sources. src/main.cpp stays on the executable.
set(NFSSHIFT_HOST_SOURCES src/nfs_shift_hooks.cpp)

# OBJECT and never STATIC, an archive drops the REX_EXPORT symbols.
add_library(nfs_shift_common OBJECT ${NFSSHIFT_HOST_SOURCES})
rexglue_setup_host_library(nfs_shift_common)

if (ANDROID)
  # SDLActivity loads the game as libmain.so.
  add_library(nfs_shift SHARED src/main.cpp src/achievements.cpp src/android_game_files.cpp)
  set_target_properties(nfs_shift PROPERTIES OUTPUT_NAME main)
  add_library(nfs_shift_gpu_check SHARED src/android_gpu_check.cpp)
  set_target_properties(nfs_shift_gpu_check PROPERTIES OUTPUT_NAME gpucheck)
  target_link_libraries(nfs_shift_gpu_check PRIVATE vulkan)
elseif (WIN32)
  add_executable(nfs_shift WIN32 src/main.cpp src/achievements.cpp)
else ()
  add_executable(nfs_shift src/main.cpp src/achievements.cpp)
endif ()

rexglue_setup_target(nfs_shift)
target_link_libraries(nfs_shift PRIVATE nfs_shift_common rl_achievements)
target_compile_definitions(nfs_shift PRIVATE NFSSHIFT_VERSION="${PROJECT_VERSION}")
if (ANDROID)
  target_link_libraries(nfs_shift PRIVATE log)
  # The functions of the game call each other directly, not through the table for functions of other libraries.
  target_link_options(nfs_shift PRIVATE LINKER:-Bsymbolic-functions)
  # A profile of a race makes the game's code faster, see docs/performance.md.
  #   -DNFSSHIFT_PROFILE=generate   a build that writes one when the app goes to the background
  #   -DNFSSHIFT_PROFILE=<file>     a build that uses one
  set(NFSSHIFT_PROFILE "" CACHE STRING "Profile of the recompiled code: empty, generate, or a .profdata file")
  if (NFSSHIFT_PROFILE STREQUAL "generate")
    target_compile_options(nfs_shift_recompiled PRIVATE -fprofile-generate -fprofile-update=single)
    target_compile_definitions(nfs_shift PRIVATE NFSSHIFT_WRITE_PROFILE)
    target_link_options(nfs_shift PRIVATE -fprofile-generate)
  elseif (NFSSHIFT_PROFILE)
    target_compile_options(nfs_shift_recompiled PRIVATE -fprofile-use=${NFSSHIFT_PROFILE}
      -Wno-profile-instr-unprofiled -Wno-profile-instr-out-of-date -Wno-backend-plugin)
  endif ()
endif ()
