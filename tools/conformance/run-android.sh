#!/bin/sh
# Build the conformance test APK against the Android SDK and run it on the
# Android device or emulator adb is connected to: the reference run that
# shows the tests expect what Android does (docs/conformance-tests.md).
#
# Usage: tools/conformance/run-android.sh WORKDIR
#
# Needs ANDROID_HOME with a platform and build-tools, a JDK and adb. Fails
# if any test fails: a test that fails on Android is wrong.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$here/../..
work=$1
mkdir -p "$work"
# the newest released platform, no preview
platform=$(ls -d "$ANDROID_HOME"/platforms/android-* | grep -E "/android-[0-9]+$" | sort -V | tail -1)
d8=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)/d8
echo "platform $platform, d8 $d8"

python3 "$here/build-apk.py" --src "$root/tests/conformance/src" \
	--manifest "$root/tests/conformance/AndroidManifest.xml" \
	--bootclasspath "$platform/android.jar" \
	--classpath "$platform/optional/android.test.base.jar:$platform/optional/android.test.runner.jar" \
	--d8 "$d8" --work "$work/build" --output "$work/conformance.apk"

adb install -r "$work/conformance.apk"
adb shell am instrument -w -r de.nexumia.atl.conformance/android.test.InstrumentationTestRunner >"$work/log" 2>&1 || true
: >"$work/none"
python3 -I "$here/report.py" "$work/log" "$work/none" || { tail -n 60 "$work/log"; exit 1; }
