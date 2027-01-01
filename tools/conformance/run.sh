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
rm -rf "$work/data"
mkdir -p "$work/data" "$work/cache"
# not in the build directory: WebKit's sandbox mounts every directory of
# LD_LIBRARY_PATH read-only, and its D-Bus proxy needs a socket in here
# a fixed path, not $TMPDIR: mounts() compares with /proc/self/mounts, and a
# symlink or double slash in the path would hide a live mount from it
run=$(mktemp -d /tmp/atl-conformance.XXXXXX)
pid=
mounts() { awk -v dir="$run/" 'index($2, dir) == 1 { print $2 }' /proc/self/mounts; }
cleanup() {
	# after a signal cage still runs
	[ -z "$pid" ] || { kill "$pid" && wait "$pid"; } 2>/dev/null || true
	# gvfs and the document portal mount FUSE file systems in here and can
	# leave them, like in tools/headless-shot.sh
	for mount in $(mounts); do
		fusermount3 -uz "$mount" 2>/dev/null || true
	done
	# one that is still there may show the user's files
	[ -n "$(mounts)" ] || rm -rf "$run" || true
}
trap cleanup EXIT
trap 'exit 1' HUP INT TERM
cd "$build"
# in the background, because a shell runs a trap only after the command in
# the foreground has ended
XDG_RUNTIME_DIR=$run XDG_CACHE_HOME=$work/cache ANDROID_APP_DATA_DIR=$work/data \
	RUN_FROM_BUILDDIR=1 LD_LIBRARY_PATH=$build:${LD_LIBRARY_PATH:-} \
	WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 \
	timeout 300 cage -- dbus-run-session -- ./android-translation-layer \
	--instrument android.test.InstrumentationTestRunner "$@" tests/conformance/conformance.apk \
	>"$work/log" 2>&1 &
pid=$!
wait "$pid" || true
pid=
python3 -I "$here/report.py" "$work/log" "$here/../../tests/conformance/known-failures.txt"
