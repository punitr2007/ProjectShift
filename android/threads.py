"""CPU time per thread of the running game, and the clocks of the CPU and GPU, over a few seconds.

  python threads.py [seconds]      100 % is one core busy all the time
"""
import shutil, subprocess, sys

ADB = shutil.which("adb") or "C:/Android/Sdk/platform-tools/adb.exe"
PACKAGE = "local.nfsshift.recomp:game"
SECONDS = float(sys.argv[1]) if len(sys.argv) > 1 else 5

SAMPLE = ("for t in /proc/$P/task/*; do echo \"T $(cat $t/stat 2>/dev/null)\"; done; "
          "for c in 0 3 7; do echo \"C cpu$c $(cat /sys/devices/system/cpu/cpu$c/cpufreq/scaling_cur_freq) "
          "$(cat /sys/devices/system/cpu/cpu$c/cpufreq/scaling_max_freq)\"; done; echo \"U $(cat /proc/uptime)\"; ")
command = f"P=$(pidof {PACKAGE}); {SAMPLE} sleep {SECONDS}; {SAMPLE}"
out = subprocess.run([ADB, "shell", command], capture_output=True, text=True, errors="replace").stdout

times, uptimes = [{}, {}], []
for line in out.splitlines():
    if line.startswith("T ") and ")" in line:
        head, tail = line[2:].rsplit(")", 1)
        tid, name = head.split(" (", 1)
        fields = tail.split()
        times[len(uptimes)][tid] = (name, int(fields[11]) + int(fields[12]), int(fields[36]))  # utime, stime, core
    elif line.startswith("U "):
        uptimes.append(float(line.split()[1]))
    elif line.startswith("C ") and uptimes:
        print(line[2:])
elapsed = uptimes[1] - uptimes[0]
rows = sorted(((t - times[0].get(tid, (0, t, 0))[1]) / elapsed, name, tid, core) for tid, (name, t, core) in times[1].items())
for percent, name, tid, core in rows[::-1][:16]:
    print(f"{percent:6.1f} %  {name} ({tid}) core {core}")
print(f"{sum(r[0] for r in rows):6.1f} %  total")
