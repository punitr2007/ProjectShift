#!/bin/sh
# Installs the APK on the connected phone (USB debugging on) and copies the game to its folder Shift. Then choose that
# folder in the app.
#   sh deploy.sh             from ../game, 3.9 GB
#   GAME=/d/shift sh deploy.sh
set -e
export MSYS_NO_PATHCONV=1
GAME=${GAME:-../game}
[ -f "$GAME/default.xex" ] || { echo "No default.xex in $GAME. Unpack your disc image first, see README.md."; exit 1; }
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell mkdir -p /sdcard/Shift
adb push "$GAME/." /sdcard/Shift/
adb shell am start -n local.nfsshift.recomp/.MenuActivity
