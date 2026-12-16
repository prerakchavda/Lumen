#!/usr/bin/env bash
# Use a dedicated test TV or emulator with a debug build. Leave accounts and application data intact.
set -euo pipefail
out=${1:-build/tv-metrics}
mkdir -p "$out"
app=com.seerflix.tv
adb get-state
adb shell getprop ro.build.version.sdk > "$out/api.txt"
for run in 1 2 3; do
  adb shell am start -W -S -n "$app/.MainActivity" | tee "$out/start-$run.txt"
  grep -q 'Status: ok' "$out/start-$run.txt"
  sleep 5
  adb shell pidof "$app"
done
adb shell dumpsys gfxinfo "$app" reset > /dev/null
for key in RIGHT RIGHT DOWN LEFT UP LEFT DOWN RIGHT; do
  adb shell input keyevent "KEYCODE_DPAD_$key"
  sleep 0.3
done
adb shell dumpsys meminfo "$app" > "$out/memory.txt"
adb shell dumpsys gfxinfo "$app" framestats > "$out/frames.txt"
adb shell pidof "$app"
grep -E 'TotalTime|TOTAL PSS|Total frames rendered|Janky frames' "$out"/*.txt
