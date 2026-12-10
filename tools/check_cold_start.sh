#!/usr/bin/env bash
# Launch the real app process after a clean install in the CI emulator.
set -euo pipefail
package=fi.vladi.renovateit
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm clear "$package" | grep -Fx Success
adb logcat -c
adb shell am start -W -n "$package/.MainActivity" | tee /tmp/renovate-launch.txt
grep -F 'Status: ok' /tmp/renovate-launch.txt
for _ in {1..15}; do
    if adb shell dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$package/.MainActivity"; then
        sleep 2
        adb shell pidof "$package"
        exit 0
    fi
    sleep 1
done
adb logcat -d -s AndroidRuntime ActivityTaskManager
exit 1
