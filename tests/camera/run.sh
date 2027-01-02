#!/bin/sh
# Run the camera tests in ATL against two virtual PipeWire cameras
# (docs/camera.md#tests).
#
# Usage: tests/camera/run.sh BUILDDIR [-e class=<Class>[#method]]
#
# Starts an own PipeWire with videotestsrc nodes that have the properties of
# libcamera's cameras, links the app's streams to them with pw-link (in place
# of a session manager), and runs the test APK in an own headless cage. Exits
# 77 (skipped) without cage or PipeWire. The logs are in BUILDDIR/camera-test.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
build=$(cd "$1" && pwd)
shift
for tool in cage dbus-run-session pipewire pw-cli pw-link gst-inspect-1.0; do
	command -v $tool >/dev/null || { echo "$tool not found, skipped"; exit 77; }
done
gst-inspect-1.0 pipewiresrc >/dev/null 2>&1 || { echo "no GStreamer PipeWire plugin, skipped"; exit 77; }

work=$build/camera-test
rm -rf "$work/data"
mkdir -p "$work/data" "$work/cache"
run=$(mktemp -d /tmp/atl-camera.XXXXXX)
pids=
cleanup() {
	# shellcheck disable=SC2086
	[ -z "$pids" ] || kill $pids 2>/dev/null || true
	for mount in $(awk -v dir="$run/" 'index($2, dir) == 1 { print $2 }' /proc/self/mounts); do
		fusermount3 -uz "$mount" 2>/dev/null || true
	done
	rm -rf "$run" 2>/dev/null || true
}
trap cleanup EXIT
trap 'exit 1' HUP INT TERM
export XDG_RUNTIME_DIR="$run"

pipewire >"$work/pipewire.log" 2>&1 &
pids="$pids $!"
for _ in $(seq 50); do
	[ -S "$run/pipewire-0" ] && break
	sleep 0.1
done
camera() { # name, description, location, rotation
	pw-cli -m create-node spa-node-factory "{ factory.name=videotestsrc library.name=videotestsrc/libspa-videotestsrc \
		node.name=$1 node.description=\"$2\" media.class=Video/Source media.role=Camera object.linger=true \
		node.driver=true api.libcamera.location=$3 api.libcamera.rotation=$4 }" >"$work/$1.log" 2>&1 &
	pids="$pids $!"
}
camera atl-test-front "Test Front Camera" front 90
camera atl-test-back "Test Back Camera" back 270
(
	while :; do
		for name in atl-test-front atl-test-back; do
			pw-link "$name" "atl-camera.$name" >/dev/null 2>&1 || true
		done
		sleep 0.2
	done
) &
pids="$pids $!"

cd "$build"
XDG_CACHE_HOME=$work/cache ANDROID_APP_DATA_DIR=$work/data ATL_UGLY_ENABLE_CAMERA=1 \
	RUN_FROM_BUILDDIR=1 LD_LIBRARY_PATH=$build:${LD_LIBRARY_PATH:-} \
	WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 \
	timeout 240 cage -- dbus-run-session -- ./android-translation-layer \
	--instrument android.test.InstrumentationTestRunner "$@" tests/camera/camera.apk \
	>"$work/log" 2>&1 &
pid=$!
pids="$pids $pid"
wait "$pid" || true
python3 -I "$here/../../tools/conformance/report.py" "$work/log" /dev/null
