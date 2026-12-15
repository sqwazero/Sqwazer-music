#!/usr/bin/env bash
# For the disposable GitHub-hosted Linux runner. Keep the emulator in its own directory.
set -euo pipefail
export ANDROID_AVD_HOME="$RUNNER_TEMP/sq-avd"
mkdir -p "$ANDROID_AVD_HOME"
sdkmanager "emulator" "platform-tools" "system-images;android-34;google_apis;x86_64" "cmdline-tools;16.0"
if [[ ! -w /dev/kvm ]]; then
    sudo setfacl -m "u:$(id -un):rw" /dev/kvm
fi
echo no | "$ANDROID_HOME/cmdline-tools/16.0/bin/avdmanager" create avd --name sqtest --package "system-images;android-34;google_apis;x86_64" --force
test -s "$ANDROID_AVD_HOME/sqtest.ini"
cat >> "$ANDROID_AVD_HOME/sqtest.avd/config.ini" <<'CONFIG'
hw.lcd.width=1080
hw.lcd.height=2280
hw.lcd.density=420
hw.keyboard=yes
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader
hw.ramSize=2304
disk.dataPartition.size=3G
showDeviceFrame=no
CONFIG
emulator="$ANDROID_HOME/emulator/emulator"
"$emulator" -list-avds
"$emulator" -avd sqtest -no-window -no-snapshot -no-boot-anim -no-audio -gpu swiftshader -camera-back none -camera-front none -no-metrics > emulator.log 2>&1 &
emulator_pid=$!
trap 'adb emu kill || true' EXIT
for n in {1..100}; do
    if ! kill -0 "$emulator_pid" 2>/dev/null; then
        tail -n 40 emulator.log
        exit 1
    fi
    if adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1; then break; fi
    sleep 2
done
adb shell getprop sys.boot_completed | grep -q 1
adb shell wm size 1080x2280
adb shell wm density 420
adb install app/build/outputs/apk/debug/app-debug.apk
python3 ci/android_smoke.py
