#!/bin/sh
# Run the conformance test APK in ATL, in an own headless cage, and judge
# the result with report.py (docs/conformance-tests.md).
#
# Usage: tools/conformance/run.sh BUILDDIR [-e class=<Class>[#method]]
#
# BUILDDIR is ATL's build directory; ATL runs from it (RUN_FROM_BUILDDIR),
# with its data and ART cache in BUILDDIR/conformance. The environment must
# let ATL start (eval "$(tools/phone-setup.sh env)" on the phone). Exits 77
# (skipped) without cage. The log is BUILDDIR/conformance/log.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
build=$(cd "$1" && pwd)
shift
command -v cage >/dev/null && command -v dbus-run-session >/dev/null || { echo "cage or dbus-run-session not found, skipped"; exit 77; }

work=$build/conformance
rm -rf "$work/data" "$work/run"
mkdir -p "$work/data" "$work/run" "$work/cache"
chmod 700 "$work/run"
cd "$build"
XDG_RUNTIME_DIR=$work/run XDG_CACHE_HOME=$work/cache ANDROID_APP_DATA_DIR=$work/data \
	RUN_FROM_BUILDDIR=1 LD_LIBRARY_PATH=$build:${LD_LIBRARY_PATH:-} \
	WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 \
	timeout 300 cage -- dbus-run-session -- ./android-translation-layer \
	--instrument android.test.InstrumentationTestRunner "$@" tests/conformance/conformance.apk \
	>"$work/log" 2>&1 || true
python3 -I "$here/report.py" "$work/log" "$here/../../tests/conformance/known-failures.txt"
