#!/bin/sh
# Launches the game by intent, optionally with a timed button script, then reports race fps.
#   sh bench.sh [game options...]
#   SCRIPT="10:start,16:a" WAIT=120 sh bench.sh --gpu.xenos.readback_resolve=fast
# SCRIPT is the shift_input.script format: "seconds:button" or "from-to:button", comma separated.
# Output: average fps of the last N samples, the tile/submit diagnostics and out/bench.png.
export MSYS_NO_PATHCONV=1 PATH="$PATH:${ANDROID_PLATFORM_TOOLS:-/c/Android/Sdk/platform-tools}"
SERIAL=${SERIAL:-emulator-5554}
adb() { command adb -s $SERIAL "$@"; }
PKG=local.nfsshift.recomp
# Default: language A, title START, autosave A, main menu A (Start Career = the first-run test lap).
SCRIPT=${SCRIPT-20:a,62:start,74:a,108:a}
adb shell am force-stop $PKG
adb logcat -c
adb shell input keyevent KEYCODE_WAKEUP
adb shell am start -n $PKG/.GameActivity --es nfs.args "'$*'" --es nfs.script "'$SCRIPT'" >/dev/null
sleep ${WAIT:-120}
samples=$(adb logcat -d -s rexglue | grep "perf:" | sed -E 's/.*perf: //' | tail -${N:-10})
avg=$(echo "$samples" | grep -oE '^[0-9]+ fps' | awk '{s+=$1;n++} END {if(n) printf "%.1f", s/n}')
echo "avg $avg fps over last ${N:-10} samples; battery $(adb shell dumpsys battery | grep temperature | tr -dc 0-9)"
adb logcat -d -s rexglue | grep -E "tilediag|script:" | tail -${D:-6} | sed -E 's/.*rexglue *//' | cut -c1-200
adb exec-out screencap -p > out/bench.png
