#!/bin/sh
# Starts an Android without a window and waits until it is ready: tools/phone_start.sh 36
# Needs ANDROID_HOME and a computer that can run virtual machines (/dev/kvm).
set -eu
api=$1
image="system-images;android-$api;default;x86_64"
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
export ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-$HOME/.android/avd}"
mkdir -p "$ANDROID_AVD_HOME"
yes 2> /dev/null | "$tools/sdkmanager" --licenses > /dev/null 2>&1 || true
"$tools/sdkmanager" "platform-tools" "emulator" "$image" > /dev/null
echo no | "$tools/avdmanager" create avd --force --name "tabiji$api" --package "$image" --device "pixel_6" > /dev/null
{ echo "hw.keyboard=yes"; echo "hw.ramSize=3072"; echo "disk.dataPartition.size=4G"; } >> "$ANDROID_AVD_HOME/tabiji$api.avd/config.ini"
"$ANDROID_HOME/emulator/emulator" -avd "tabiji$api" -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics \
    -gpu swiftshader_indirect -camera-back none > emulator.log 2>&1 &
export PATH="$ANDROID_HOME/platform-tools:$PATH"
tries=0
until [ "$(adb shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" = 1 ]; do
    tries=$((tries + 1))
    [ "$tries" -lt 150 ] || { echo "Android did not start"; tail -n 40 emulator.log; exit 1; }
    sleep 2
done
until adb shell pm path android > /dev/null 2>&1; do sleep 1; done
sleep 5
echo "Android API $(adb shell getprop ro.build.version.sdk) is ready"
