#!/bin/sh
# Headless end-to-end check of the server log (docs/server-log.md) with the installed engine Flatpak
# and the smoke test app (tests/smoke-app, -e mode=servers), without network: Java's lookups and
# sockets and a WebView page. Two starts:
#   on   the log has every server, and lookups and connections answer as with the log off
#   off  with ATL_SERVER_LOG=off: no log, so the checks of the log above can fail
# Nothing is blocked: no connection may be refused.
#
# usage: flatpak/server-log-test.sh [-o OUT] SMOKE_APK
#
# Needs sway and grim (tools/headless-shot.sh). Writes only OUT and, in the engine's app data, the
# directory cache/atl-server-log-test. Exit status 0 when every check passes.
set -u
root=$(cd "$(dirname "$0")/.." && pwd)
engine=de.nexumia.atl.BaseApp
out=server-log-out
while getopts "o:h" opt; do
	case $opt in
	o) out=$OPTARG ;;
	h) awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "$0"; exit 0 ;;
	*) exit 1 ;;
	esac
done
shift $((OPTIND - 1))
[ $# -eq 1 ] || { echo "usage: $0 [-o OUT] SMOKE_APK" >&2; exit 1; }
apk=$(cd "$(dirname "$1")" && pwd)/$(basename "$1")
mkdir -p "$out"
out=$(cd "$out" && pwd)
logs=$HOME/.var/app/$engine/cache/atl-server-log-test
rm -rf "$logs"
fail=0

# start NAME [flatpak run arguments]; the app's output to $out/NAME.log, its server log to $out/NAME.servers
start() {
	name=$1
	shift
	flatpak kill "$engine" 2>/dev/null
	WLR_RENDERER=pixman "$root/tools/headless-shot.sh" -c sway -d 60 -w 2 -l "$out/$name.log" -o "$out/$name.png" -- \
		flatpak run --user --socket=wayland --share=ipc --device=dri --unshare=network \
		--filesystem="$(dirname "$apk"):ro" --env=ATL_SERVER_LOG_FILE="$logs/$name" "$@" \
		"$engine" -w 360 -h 720 --sdk-int 26 -e mode=servers "$apk" || echo "$name: headless-shot failed"
	flatpak kill "$engine" 2>/dev/null
	cp "$logs/$name" "$out/$name.servers" 2>/dev/null || : >"$out/$name.servers"
}

# check yes|no DESCRIPTION PATTERN FILE
check() {
	found=no
	tr -d '\000' <"$4" 2>/dev/null | grep -a -q -E "$3" && found=yes
	if [ "$found" = "$1" ]; then
		echo "ok: $2"
	else
		echo "FAIL: $2 (pattern '$3' in $(basename "$4"): $found, expected $1)"
		fail=1
	fi
}

# what the app saw of its lookups and connections
answers() {
	tr -d '\000' <"$out/$1.log" | grep -a -o -E '(lookup|connect) [^ ]+: .*' | sort
}

start on
start off --env=ATL_SERVER_LOG=off

for entry in app-measurement.com example.com 192.0.2.1 192.0.2.2 image.example.net beacon.example.net; do
	check yes "server log has $entry with a time" "^$(echo "$entry" | sed 's/\./\\./g')	[0-9]{9,}\$" "$out/on.servers"
done
for name in on off; do
	log=$out/$name.log
	check yes "$name: the app looked up and connected" 'connect 192\.0\.2\.2: ' "$log"
	check no "$name: no connection is refused" 'connect 192\.0\.2\.[0-9]+: .*ECONNREFUSED' "$log"
	check no "$name: the app did not crash" 'FATAL EXCEPTION|Fatal signal|uncaught Java exception' "$log"
done
if [ "$(answers on)" = "$(answers off)" ]; then
	echo "ok: lookups and connections answer the same with and without the log"
else
	echo "FAIL: lookups and connections differ with the log:"
	answers on
	echo "without:"
	answers off
	fail=1
fi
check no "log off: no server log" '.' "$out/off.servers"

rm -rf "$logs"
exit $fail
