#!/bin/sh
# Share of time an Adreno GPU works, once a second: sh gpubusy.sh [seconds]
export MSYS_NO_PATHCONV=1
adb shell "for i in \$(seq 1 ${1:-10}); do cat /sys/class/kgsl/kgsl-3d0/gpubusy; sleep 1; done" | awk '$2>0{printf "%d%% ", 100*$1/$2} END{print ""}'
