#!/bin/sh
# Builds the fiber test and runs it on a connected phone. Run from this folder after the native build.
set -e
export MSYS_NO_PATHCONV=1
NDK=${NDK:-C:/Android/Sdk/ndk/29.0.14206865}
SDK=../rexglue-sdk
LIBS=$SDK/out/linux-arm64
mkdir -p out
"$NDK/toolchains/llvm/prebuilt/windows-x86_64/bin/clang++.exe" --target=aarch64-linux-android29 \
  -std=c++23 -O2 -I$SDK/include -Inative/rexglue-sdk/include -I$SDK/thirdparty/simde \
  tests/fiber_smoke.cpp $SDK/cmake/rexglue_host_alloc_stub.cpp -L$LIBS -lrexbase -o out/fiber_smoke
adb push out/fiber_smoke /data/local/tmp/
adb push $LIBS/librexbase.so /data/local/tmp/
adb push "$NDK/toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" /data/local/tmp/
adb shell "cd /data/local/tmp && chmod +x fiber_smoke && LD_LIBRARY_PATH=. ./fiber_smoke"
