#!/bin/sh
# Installs the APK on the connected phone (USB debugging on) and copies the game into the app's private folder, the only
# place where Android 17 let the app read it. That works with the debug build that build-apk.sh makes.
#   sh deploy.sh             from ../game, takes about 8 minutes for 3.9 GB
#   GAME=/d/shift sh deploy.sh
set -e
export MSYS_NO_PATHCONV=1
PKG=local.nfsshift.recomp
GAME=${GAME:-../game}
[ -f "$GAME/default.xex" ] || { echo "No default.xex in $GAME. Unpack your disc image first, see README.md."; exit 1; }
adb install -r app/build/outputs/apk/debug/app-debug.apk
tar -C "$GAME" -cf - . | adb exec-in "run-as $PKG sh -c 'mkdir -p files/game && tar -xf - -C files/game'"
adb shell am start -n $PKG/.MenuActivity
