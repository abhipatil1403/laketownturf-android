#!/usr/bin/env bash
# Destructive to the emulator's test install. Only run on a disposable CI AVD.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "$(adb shell getprop ro.kernel.qemu)" == 1 ]]
pkg=com.example.laketownturf
start() {
  adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$pkg/.MainActivity" "$@" | tee /tmp/start.txt
  grep -q 'Status: ok' /tmp/start.txt
}
landing() {
  adb shell uiautomator dump /sdcard/window.xml
  adb shell cat /sdcard/window.xml > /tmp/tree.xml
  grep -qi 'Get started' /tmp/tree.xml || { adb logcat -d -t 100 AndroidRuntime:E '*:S'; exit 1; }
}
for build in baseline candidate; do
  adb install -t "$build.apk"
  start -S
  landing
  for i in 1 2 3 4 5; do
    start -S
    awk '/TotalTime/ {print $2}' /tmp/start.txt >> "/tmp/$build.cold"
    sleep 1
  done
  echo "Launch $build cold median ms $(sort -n /tmp/$build.cold | sed -n 3p)"
  adb shell settings put global always_finish_activities 1
  for i in 1 2 3; do
    pid=$(adb shell pidof "$pkg")
    adb shell input keyevent HOME
    sleep 2
    start
    [[ "$(adb shell pidof "$pkg")" == "$pid" ]]
    awk '/TotalTime/ {print $2}' /tmp/start.txt >> "/tmp/$build.warm"
    sleep 1
  done
  echo "Launch $build warm median ms $(sort -n /tmp/$build.warm | sed -n 2p)"
  adb shell settings put global always_finish_activities 0
  if [[ $build == baseline ]]; then adb uninstall "$pkg"; fi
done
landing
pid=$(adb shell pidof "$pkg")
adb shell input keyevent HOME
sleep 2
adb shell am kill "$pkg"
sleep 2
start
[[ "$(adb shell pidof "$pkg")" != "$pid" ]]
landing
echo "Launch recreated after process death"
adb shell cmd uimode night yes
adb shell svc wifi disable
adb shell svc data disable
sleep 2
start -S --es link laketownturf://bookings?bookingId=test
landing
start -f 0x24000000 --es link laketownturf://profile
landing
echo "Launch dark offline notification intents stayed signed out"
