#!/usr/bin/env bash
# Use a dedicated test TV or emulator with a debug build. Leave accounts and application data intact.
set -euo pipefail
out=${1:-build/tv-metrics}
mkdir -p "$out"
app=com.seerflix.tv

# adbd can drop a shell ("error: closed") while the device is busy. That is the transport, not the
# app: reconnect and ask again. Anything else is reported as it is:
# - a command that ran and failed still fails;
# - a command that hangs for 30 s fails as a hang (it may be the app not starting) and is not
#   sent again, so a key press or a launch is never repeated behind a timeout;
# - an emulator that is gone fails at once instead of being waited for.
adb_shell() {
  local attempt out status
  for attempt in 1 2 3; do
    status=0
    out=$(timeout 30 adb shell "$@" 2>&1) || status=$?
    if [[ $status -eq 124 ]]; then
      echo "adb shell $* did not answer within 30 s" >&2
      return 124
    fi
    case "$out" in
      *"error: closed"*|*"device offline"*) ;;
      *"no devices/emulators found"*)
        echo "the emulator is gone: $out" >&2
        return 1
        ;;
      *)
        printf '%s\n' "$out"
        return "$status"
        ;;
    esac
    echo "adb transport dropped (attempt $attempt); reconnecting" >&2
    adb reconnect offline > /dev/null 2>&1 || true
    timeout 60 adb wait-for-device || true
    sleep 3
  done
  printf '%s\n' "$out" >&2
  return 1
}

adb get-state
adb_shell getprop ro.build.version.sdk > "$out/api.txt"
for run in 1 2 3; do
  adb_shell am start -W -S -n "$app/.MainActivity" | tee "$out/start-$run.txt"
  grep -q 'Status: ok' "$out/start-$run.txt"
  sleep 5
  adb_shell pidof "$app"
done
adb_shell dumpsys gfxinfo "$app" reset > /dev/null
for key in RIGHT RIGHT DOWN LEFT UP LEFT DOWN RIGHT; do
  adb_shell input keyevent "KEYCODE_DPAD_$key"
  sleep 0.3
done
adb_shell dumpsys meminfo "$app" > "$out/memory.txt"
adb_shell dumpsys gfxinfo "$app" framestats > "$out/frames.txt"
adb_shell pidof "$app"
grep -E 'TotalTime|TOTAL PSS|Total frames rendered|Janky frames' "$out"/*.txt
