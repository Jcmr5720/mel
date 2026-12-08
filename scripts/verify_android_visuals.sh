#!/usr/bin/env bash
set -euo pipefail
sdkmanager "platform-tools" "emulator" "system-images;android-35;google_apis;x86_64"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
mkdir -p app/build/visuals/captures
log="$(pwd)/app/build/visuals/emulator.log"
if [ ! -r /dev/kvm ] || [ ! -w /dev/kvm ]; then
    sudo setfacl -m "u:$USER:rw" /dev/kvm
fi
"$ANDROID_HOME/emulator/emulator" -accel-check
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
avdmanager create avd --force --name mel_visual --package "system-images;android-35;google_apis;x86_64" --device "pixel_6" --path "$ANDROID_AVD_HOME/mel_visual.avd" < /dev/null
test -f "$ANDROID_AVD_HOME/mel_visual.ini"
"$ANDROID_HOME/emulator/emulator" -list-avds | grep -Fx mel_visual
test_apk=$(find app/build/outputs/apk/androidTest/debug -name '*.apk' -print -quit)
test -n "$test_apk"
emulator_pid=""
stop_emulator() {
    if [ -n "$emulator_pid" ]; then
        timeout 10 adb emu kill >/dev/null 2>&1 || true
        kill "$emulator_pid" 2>/dev/null || true
        wait "$emulator_pid" 2>/dev/null || true
        emulator_pid=""
    fi
}
trap 'tail -80 "$log" || true; stop_emulator' EXIT
adb start-server
boot_emulator() {
    local label="$1"
    log="$(pwd)/app/build/visuals/emulator-$label.log"
    # The hosted runner can reset /dev/kvm permissions after the previous emulator exits.
    if [ ! -r /dev/kvm ] || [ ! -w /dev/kvm ]; then
        sudo setfacl -m "u:$USER:rw" /dev/kvm
    fi
    test -r /dev/kvm && test -w /dev/kvm
    "$ANDROID_HOME/emulator/emulator" -accel-check
    "$ANDROID_HOME/emulator/emulator" -avd mel_visual -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -no-metrics >"$log" 2>&1 &
    emulator_pid=$!
    for attempt in $(seq 1 100); do
        if ! kill -0 "$emulator_pid" 2>/dev/null; then
            echo "El emulador terminó antes de arrancar."
            return 1
        fi
        if [ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" = 1 ]; then
            break
        fi
        sleep 3
    done
    test "$(timeout 15 adb shell getprop sys.boot_completed | tr -d '\r')" = 1
    adb shell input keyevent 82
    adb shell settings put global window_animation_scale 0
    adb shell settings put global transition_animation_scale 0
    adb shell settings put global animator_duration_scale 0
    adb install -r app/build/outputs/apk/debug/Mel.apk
    adb install -r "$test_apk"
}

# Start and stop a single emulator per profile, sequentially, to release resources.
run_profile() {
    local label="$1" size="$2" density="$3" out="$4"
    mkdir -p "$out/captures"
    boot_emulator "$label"
    adb shell am force-stop com.jcmr5720.mel
    adb shell wm size "$size"
    adb shell wm density "$density"
    sleep 2
    adb shell wm size > "$out/display.txt"
    adb shell wm density >> "$out/display.txt"
    adb shell getprop ro.build.version.sdk >> "$out/display.txt"
    adb shell run-as com.jcmr5720.mel rm -f files/visual/home.png files/visual/camera.png files/visual/pairing.png files/visual/viewfinder.png files/visual/gallery.png
    echo "Validando perfil $label ($size @ $density dpi)"
    adb shell am instrument -w com.jcmr5720.mel.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/instrumentation.txt"
    grep -Eq 'OK \([0-9]+ tests?\)' "$out/instrumentation.txt"
    ! grep -q 'FAILURES!!!' "$out/instrumentation.txt"
    for view in home camera pairing viewfinder gallery; do
        for attempt in $(seq 1 5); do
            if timeout 15 adb exec-out run-as com.jcmr5720.mel cat "/data/user/0/com.jcmr5720.mel/files/visual/$view.png" > "$out/captures/$view.png.tmp" &&
                python -c 'from PIL import Image; import sys; Image.open(sys.argv[1]).verify()' "$out/captures/$view.png.tmp"; then
                mv "$out/captures/$view.png.tmp" "$out/captures/$view.png"
                break
            fi
            rm -f "$out/captures/$view.png.tmp"
            timeout 15 adb wait-for-device || true
            sleep 2
        done
        test -s "$out/captures/$view.png"
    done
    python scripts/compare_visuals.py "$out/captures" "$out/comparison"
    timeout 15 adb logcat -d -t 1500 > "$out/logcat.txt" || true
    stop_emulator
}

run_profile reference 702x1536 288 app/build/visuals
run_profile compact 720x1280 320 app/build/visuals/compact
run_profile large 864x1800 288 app/build/visuals/large
