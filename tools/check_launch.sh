#!/usr/bin/env bash
# Destructive to the emulator's test install. Only run on a disposable CI AVD.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "$(adb shell getprop ro.kernel.qemu)" == 1 ]]
pkg=com.example.laketownturf
failures=0
fail() {
  echo "::error::$*"
  failures=$((failures+1))
}
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb shell settings put system screen_off_timeout 1800000
start() {
  adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$pkg/.MainActivity" "$@" | tee /tmp/start.txt
  grep -q 'Status: ok' /tmp/start.txt
}
landing() {
  for attempt in 1 2 3 4; do
    sleep 1
    if adb shell uiautomator dump "/sdcard/launch$1-$attempt.xml" &&
       adb shell cat "/sdcard/launch$1-$attempt.xml" > /tmp/tree.xml &&
       grep -qi 'Get started' /tmp/tree.xml; then
      echo "Launch verified landing $1"
      return
    fi
  done
  adb shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' || true
  adb logcat -d -t 500 AndroidRuntime:E '*:S' || true
  head -c 500 /tmp/tree.xml || true
  fail "Landing not found $1"
}
check_splash() {
  adb shell cmd uimode night "$1"
  sleep 1
  adb shell am force-stop "$pkg"
  adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$pkg/.MainActivity"
  python3 - <<'PY' || fail "Splash frame missing in night mode $1"
from io import BytesIO
from subprocess import check_output
from PIL import Image
for _ in range(14):
    im = Image.open(BytesIO(check_output(["adb", "exec-out", "screencap", "-p"]))).convert("RGB")
    w, h = im.size
    pixels = im.crop((0, h//8, w, h*7//8))
    print("Launch sample", pixels.getpixel((w//8, h//4)))
    if pixels.getpixel((w//8, h//4)) != (0, 103, 71):
        continue
    colors = dict((rgb, n) for n, rgb in pixels.getcolors(w*h))
    if colors.get((0,103,71),0) < pixels.width*pixels.height*.90:
        continue
    box = pixels.convert("L").point(lambda v: 255 if v > 225 else 0).getbbox()
    if box and abs(box[0]+box[2]-w) < w*.12 and abs(box[1]+box[3]-pixels.height) < h*.12:
        print("Launch verified #006747 and centered white mark", box, im.size)
        break
else:
    raise SystemExit("No branded starting frame captured")
PY
  landing "night-$1"
}
adb shell cmd uimode night no
for build in baseline candidate; do
  adb install -t "$build.apk"
  start -S
  landing "$build-cold"
  for i in 1 2 3 4 5; do
    start -S
    awk '/TotalTime/ {print $2}' /tmp/start.txt >> "/tmp/$build.cold"
    sleep 1
  done
  echo "Launch $build cold median ms $(sort -n /tmp/$build.cold | sed -n 3p)"
  # Clear the task while retaining the Linux process. A background return alone is hot.
  for i in 1 2 3; do
    pid=$(adb shell pidof "$pkg")
    adb shell input keyevent HOME
    sleep 2
    start -f 0x10008000
    grep -q "LaunchState: WARM" /tmp/start.txt || fail "Expected a WARM activity launch"
    [[ "$(adb shell pidof "$pkg")" == "$pid" ]] || fail "Warm launch restarted process"
    awk '/TotalTime/ {print $2}' /tmp/start.txt >> "/tmp/$build.warm"
    sleep 1
  done
  echo "Launch $build warm median ms $(sort -n /tmp/$build.warm | sed -n 2p)"
  if [[ $build == baseline ]]; then adb uninstall "$pkg"; fi
done
landing "warm"
pid=$(adb shell pidof "$pkg")
adb shell input keyevent HOME
sleep 2
adb shell am kill "$pkg"
sleep 2
start
[[ "$(adb shell pidof "$pkg")" != "$pid" ]] || fail "Expected process recreation"
landing "recreated"
echo "Launch recreated after process death"
check_splash no
check_splash yes
adb shell svc wifi disable
adb shell svc data disable
sleep 2
start -S --es link laketownturf://bookings?bookingId=test
landing "cold-link"
start -f 0x24000000 --es link laketownturf://profile
landing "warm-link"
[[ $failures == 0 ]]
