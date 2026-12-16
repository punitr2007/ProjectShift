#!/bin/sh
# Launches with a script and saves a screenshot every INTERVAL s into out/explore/ (menu flow mapping).
#   SCRIPT="70:start,80:a" TOTAL=180 INTERVAL=10 sh explore.sh [game options]
export MSYS_NO_PATHCONV=1 PATH="$PATH:${ANDROID_PLATFORM_TOOLS:-/c/Android/Sdk/platform-tools}"
E="adb -s ${SERIAL:-emulator-5554}"
rm -rf out/explore; mkdir -p out/explore
$E shell am force-stop local.nfsshift.recomp
$E logcat -c
$E shell am start -n local.nfsshift.recomp/.GameActivity --es nfs.args "'$*'" --es nfs.script "'${SCRIPT:-}'" >/dev/null
t=0
while [ $t -lt ${TOTAL:-180} ]; do
  sleep ${INTERVAL:-10}; t=$((t+${INTERVAL:-10}))
  $E exec-out screencap -p > out/explore/t$(printf %03d $t).png
done
$E logcat -d -s rexglue | grep -E "script:" | cut -c40-160
