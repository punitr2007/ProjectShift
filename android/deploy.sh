#!/bin/sh
# Installs the APK and copies the game files to a connected phone (USB debugging on).
set -e
export MSYS_NO_PATHCONV=1
PKG=local.nfsshift.recomp
GAME=${GAME:-../game}
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell mkdir -p /sdcard/Android/data/$PKG/files/game
adb push "$GAME/." /sdcard/Android/data/$PKG/files/game/
adb shell am start -n $PKG/.GameActivity
adb logcat -v time | grep -iE "nfsshift|SDL|rex|vulkan|AndroidRuntime|DEBUG"
