#!/usr/bin/env bash
set -euo pipefail
sdkmanager "platform-tools" "emulator" "system-images;android-35;google_apis;x86_64"
if [ ! -r /dev/kvm ] || [ ! -w /dev/kvm ]; then
    sudo setfacl -m "u:$USER:rw" /dev/kvm
fi
echo no | avdmanager create avd --force --name mel_visual --package "system-images;android-35;google_apis;x86_64"
emulator -avd mel_visual -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect >/tmp/mel-emulator.log 2>&1 &
emulator_pid=$!
trap 'adb emu kill >/dev/null 2>&1 || true; kill "$emulator_pid" 2>/dev/null || true' EXIT
timeout 300 adb wait-for-device
timeout 300 bash -c 'until [ "$(adb shell getprop sys.boot_completed | tr -d "\r")" = 1 ]; do sleep 3; done'
adb shell input keyevent 82
adb shell wm size 702x1536
adb shell wm density 288
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install -r app/build/outputs/apk/debug/Mel.apk
test_apk=$(find app/build/outputs/apk/androidTest/debug -name '*.apk' -print -quit)
test -n "$test_apk"
adb install -r "$test_apk"
mkdir -p app/build/visuals/captures
# Capture all tests without parallelization. Instrumentation exits 0 on some failures, hence assert the output.
adb shell am instrument -w com.jcmr5720.mel.test/androidx.test.runner.AndroidJUnitRunner | tee app/build/visuals/instrumentation.txt
for view in home camera pairing viewfinder gallery; do
    adb exec-out run-as com.jcmr5720.mel cat "/data/user/0/com.jcmr5720.mel/files/visual/$view.png" > "app/build/visuals/captures/$view.png" || true
done
python scripts/compare_visuals.py app/build/visuals/captures app/build/visuals/comparison
grep -Eq 'OK \([0-9]+ tests?\)' app/build/visuals/instrumentation.txt
! grep -q 'FAILURES!!!' app/build/visuals/instrumentation.txt
