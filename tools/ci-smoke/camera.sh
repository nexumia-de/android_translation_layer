#!/bin/sh
# CameraX in ATL, for CI: run tests/camerax-app with the installed engine Flatpak against virtual
# PipeWire cameras in an own headless sway, once with its default preview and once with a
# TextureView, and require its "camerax: done" (docs/camera.md#tests). The sandbox gets the directory
# of the test's PipeWire socket and ATL_UGLY_ENABLE_CAMERA: the portal is not part of this.
#
# usage: tools/ci-smoke/camera.sh [-o OUT] CAMERAX_APK
set -u
tools=$(cd "$(dirname "$0")/.." && pwd)
engine=de.nexumia.atl.BaseApp
out=smoke-out/camera
[ "${1:-}" = -o ] && { out=$2; shift 2; }
[ $# -eq 1 ] || { echo "usage: $0 [-o OUT] CAMERAX_APK" >&2; exit 1; }
apk=$(cd "$(dirname "$1")" && pwd)/$(basename "$1")
mkdir -p "$out"
out=$(cd "$out" && pwd)
failed=0
# Where the test's PipeWire listens: a plain directory, which the sandbox can be handed at the same
# path (xdg-run/ did not get there from headless-shot.sh's temporary XDG_RUNTIME_DIR), and short
# enough for a socket name.
export PIPEWIRE_RUNTIME_DIR="$HOME/atl-ci-pipewire"

# have the kernel say which signal ended the app, and where (a CI runner only: needs sudo without password)
sudo -n sysctl -q kernel.print-fatal-signals=1 2>/dev/null || true

for mode in surface texture; do
	echo "::group::camerax $mode"
	flatpak kill "$engine" 2>/dev/null
	rm -rf "$HOME/.var/app/$engine"
	: >"$out/$mode.log"
	: >"$out/$mode.pids"
	rm -rf "$PIPEWIRE_RUNTIME_DIR"
	mkdir -p "$PIPEWIRE_RUNTIME_DIR"
	# headless-shot.sh wants a running app: sleep, and wait in a step for the app's last line
	WLR_RENDERER=pixman "$tools/headless-shot.sh" -c sway -d 5 -w 1 -o "$out/$mode.png" \
		-x "i=0; until grep -a -q -E 'camerax: (done|failed)|^ATL ENDED' '$out/$mode.log' || [ \$i -ge 90 ]; do i=\$((i + 1)); sleep 1; done" -- \
		sh -c 'out=$1 mode=$2 cameras=$3; shift 3
			pids=
			. "$cameras"
			virtual_cameras "$out"
			echo "$pids" >"$out/$mode.pids"
			# what PipeWire has, and what of it a sandbox with the same socket sees
			sleep 1
			{
				echo "--- host"; ls -l "$PIPEWIRE_RUNTIME_DIR"; pw-cli ls Node
				echo "--- sandbox"
				timeout 30 flatpak run --user --filesystem="$PIPEWIRE_RUNTIME_DIR" --env=PIPEWIRE_RUNTIME_DIR="$PIPEWIRE_RUNTIME_DIR" \
					--command=sh de.nexumia.atl.BaseApp -c \
					"ls -l \$PIPEWIRE_RUNTIME_DIR; pw-cli ls Node; gst-device-monitor-1.0 Video/Source"
			} >"$out/$mode.diagnostics" 2>&1
			("$@" >"$out/$mode.log" 2>&1; echo "ATL ENDED, status $?" >>"$out/$mode.log") &
			exec sleep 600' sh "$out" "$mode" "$tools/../tests/camera/virtual-cameras.sh" \
		flatpak run --user --socket=wayland --share=ipc --device=dri --unshare=network \
		--filesystem="$PIPEWIRE_RUNTIME_DIR" --env=PIPEWIRE_RUNTIME_DIR="$PIPEWIRE_RUNTIME_DIR" \
		--filesystem="$(dirname "$apk"):ro" \
		--env=ATL_UGLY_ENABLE_CAMERA=1 --env=ATL_DISABLE_WINDOW_DECORATIONS=1 --env=GST_DEBUG=2 \
		"$engine" -w 360 -h 720 --sdk-int 34 "$apk" -e "mode=$mode" || failed=1
	flatpak kill "$engine" 2>/dev/null
	# shellcheck disable=SC2046
	kill $(cat "$out/$mode.pids") 2>/dev/null
	tr -d '\000' <"$out/$mode.log" | grep -a -E 'ATLTRACE|^ATL: camera|camerax|Exception|FATAL|Fatal signal|^\s+at ' | head -400
	tr -d '\000' <"$out/$mode.log" | grep -a -q 'camerax: done' || { failed=1; echo "camerax $mode: not done"; tail -n 60 "$out/$mode.log"; grep -a -v -E '^\[[DT]\]' "$out/$mode.diagnostics" | head -150; cat "$out/pipewire.log" "$out"/atl-test-*.log
		grep -a 'ATL ENDED' "$out/$mode.log"; sudo -n dmesg 2>/dev/null | tail -n 60; }
	echo "::endgroup::"
done
exit $failed
