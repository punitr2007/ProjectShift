#!/bin/sh
# Collects the native libraries and builds the debug APK. Run from this folder in Git Bash.
#   sh build-apk.sh            arm64-v8a, from native/ (phones)
#   ABI=x86_64 sh build-apk.sh x86_64, from native-x86_64/ (the PC emulator)
#   RELEASE=1 sh build-apk.sh     the build for others, signed with the key that local.properties names
#   RACE_TEST=1 sh build-apk.sh   test build that boots straight into a race; without it, the normal game
#   EXTRA_LIBS=folder sh build-apk.sh   adds the .so files of a folder, such as a libvulkan.so that loads another driver
set -e
ABI=${ABI:-arm64-v8a}
case $ABI in
  arm64-v8a) SDKOUT=linux-arm64; TRIPLE=aarch64-linux-android; NATIVE=native;;
  x86_64) SDKOUT=linux-amd64; TRIPLE=x86_64-linux-android; NATIVE=native-x86_64;;
  *) echo "unknown ABI $ABI"; exit 1;;
esac
if [ -n "$RELEASE" ]; then BUILD=Release; else BUILD=Debug; fi
JNI=app/src/main/jniLibs/$ABI
NDK=${NDK:-C:/Android/Sdk/ndk/29.0.14206865}
rm -rf app/src/main/jniLibs && mkdir -p "$JNI"
find $NATIVE ../rexglue-sdk/out/$SDKOUT -name '*.so' -exec cp {} "$JNI/" \;
cp "$NDK/toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/lib/$TRIPLE/libc++_shared.so" "$JNI/"
if [ -n "$EXTRA_LIBS" ]; then find "$EXTRA_LIBS" -name '*.so' -exec cp {} "$JNI/" \;; fi
mkdir -p app/src/main/assets
(cd ../rexglue-sdk/out/install/win-amd64/licenses && for f in LICENSE excrypt/* FFmpeg/COPYING* glslang/* imgui/* libmspack/* \
  ProggyFonts/* SDL3/* simde/* spdlog/* stb/* tlsf/* tomlplusplus/* Vulkan-Headers/* VulkanMemoryAllocator/* xxHash/*; do
  name=${f%%/*}; [ "$name" = LICENSE ] && name="ReXGlue SDK"; printf '%s\n\n' "$name"; tr -d '\r' < "$f"; printf '\n\n'; done) > app/src/main/assets/licenses.txt
(cd $NATIVE/_deps/rl_achievements-src && for f in LICENSE sdk/third_party/rcheevos/LICENSE sdk/third_party/cjson/LICENSE; do
  tr -d '\r' < "$f"; printf '\n\n'; done) >> app/src/main/assets/licenses.txt
for f in "$JNI"/*.so; do "$NDK/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-strip.exe" --strip-unneeded "$f"; done
JAVA_HOME="${JAVA_HOME:?set JAVA_HOME to a JDK 21}" "${GRADLE:-gradle}" --no-daemon -Pabi=$ABI ${RACE_TEST:+-PraceTest} :app:assemble$BUILD
ls -l app/build/outputs/apk/*/*.apk
