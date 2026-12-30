# nfs_shift - ReXGlue Recompiled Project
#
# The SDK package provides rexglue_project and the rexglue_setup_* functions.

cmake_minimum_required(VERSION 3.25)
project(nfs_shift LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

if (REXSDK_DIR)
  add_subdirectory("${REXSDK_DIR}" rexglue-sdk)
else ()
  find_package(rexglue 0.15.0 REQUIRED CONFIG)
endif ()
rexglue_project(nfs_shift OUTPUT_DIR generated/default)

# Host sources. src/main.cpp stays on the executable.
set(NFSSHIFT_HOST_SOURCES src/nfs_shift_hooks.cpp)

# OBJECT and never STATIC, an archive drops the REX_EXPORT symbols.
add_library(nfs_shift_common OBJECT ${NFSSHIFT_HOST_SOURCES})
rexglue_setup_host_library(nfs_shift_common)

if (ANDROID)
  # SDLActivity loads the game as libmain.so.
  add_library(nfs_shift SHARED src/main.cpp src/android_game_files.cpp)
  set_target_properties(nfs_shift PROPERTIES OUTPUT_NAME main)
  add_library(nfs_shift_gpu_check SHARED src/android_gpu_check.cpp)
  set_target_properties(nfs_shift_gpu_check PROPERTIES OUTPUT_NAME gpucheck)
  target_link_libraries(nfs_shift_gpu_check PRIVATE vulkan)
elseif (WIN32)
  add_executable(nfs_shift WIN32 src/main.cpp)
else ()
  add_executable(nfs_shift src/main.cpp)
endif ()

rexglue_setup_target(nfs_shift)
target_link_libraries(nfs_shift PRIVATE nfs_shift_common)
if (ANDROID)
  target_link_libraries(nfs_shift PRIVATE log)
endif ()
