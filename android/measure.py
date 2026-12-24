"""Runs the app's own measurement with other settings, to find what each one costs (app/.../Load.java).

  python measure.py "name=--shift_video.shadow_size=512" "other=--a.b=c --d.e=f" ...
Prints the average frame rate and that of the slowest second, and adds them to out/measure.txt. Always the same lap,
driven by the game's AI, with a limit of 120 and no touch controls.
"""
import os, shutil, subprocess, sys, time

ADB, PACKAGE = shutil.which("adb") or "C:/Android/Sdk/platform-tools/adb.exe", "local.nfsshift.recomp"


def adb(*args):
    return subprocess.run([ADB, *args], capture_output=True, text=True, errors="replace").stdout.strip()


def skin():
    out = adb("shell", 'for z in /sys/class/thermal/thermal_zone*; do [ "$(cat $z/type)" = msm-skin-therm ] && cat $z/temp; done')
    return int(out.split()[0]) / 1000 if out else 0  # Snapdragon phones have it.


os.makedirs("out", exist_ok=True)
for run in sys.argv[1:]:
    name, _, options = run.partition("=")
    adb("shell", f"am force-stop {PACKAGE}; run-as {PACKAGE} rm -f files/measurement.txt; input keyevent KEYCODE_WAKEUP")
    begin = time.time()
    while skin() > 46 and time.time() - begin < 240:  # Every run starts equally warm.
        time.sleep(4)
    start = skin()
    adb("shell", f"am start -n {PACKAGE}/.GameActivity --ez measure true --es nfs.args '{options}'")
    begin, result = time.time(), ""
    while not result and time.time() - begin < 150:
        time.sleep(3)
        result = adb("shell", f"run-as {PACKAGE} cat files/measurement.txt 2>/dev/null")
    values = [float(x) for x in result.split()] or [0, 0]
    line = f"{name:28} {values[0]:5.1f} fps {1000 / values[0] if values[0] else 0:5.2f} ms, slowest second {values[1]:4.0f} | skin {start:.0f}->{skin():.0f} C, {time.time() - begin:.0f} s"
    print(line, flush=True)
    open("out/measure.txt", "a", encoding="utf-8").write(line + " | " + options + "\n")
adb("shell", f"am force-stop {PACKAGE}; run-as {PACKAGE} rm -f files/measurement.txt")
