#!/bin/sh
# Headless end-to-end check of the domain filter (docs/domain-filter.md) with the installed engine
# Flatpak and the smoke test app (tests/smoke-app, -e mode=domains), without network: Java's lookups
# and sockets and a WebView request. Two starts:
#   on   with "+api.mixpanel.com,-192.0.2.1": listed names and the address are refused and logged
#   off  with ATL_DOMAIN_FILTER=off: nothing is refused or logged, so the checks above can fail
#
# usage: flatpak/domain-filter-test.sh [-o OUT] SMOKE_APK
#
# Needs sway and grim (tools/headless-shot.sh). Writes only OUT and, in the engine's app data, the
# directory cache/atl-domain-filter-test. Exit status 0 when every check passes.
set -u
root=$(cd "$(dirname "$0")/.." && pwd)
engine=de.nexumia.atl.BaseApp
out=domain-filter-out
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
logs=$HOME/.var/app/$engine/cache/atl-domain-filter-test
rm -rf "$logs"
fail=0

# start NAME [flatpak run arguments]; the app's output to $out/NAME.log, its server log to $out/NAME.domains
start() {
	name=$1
	shift
	flatpak kill "$engine" 2>/dev/null
	WLR_RENDERER=pixman "$root/tools/headless-shot.sh" -c sway -d 60 -w 2 -l "$out/$name.log" -o "$out/$name.png" -- \
		flatpak run --user --socket=wayland --share=ipc --device=dri --unshare=network \
		--filesystem="$(dirname "$apk"):ro" --env=ATL_DOMAIN_LOG="$logs/$name" "$@" \
		"$engine" -w 360 -h 720 --sdk-int 26 -e mode=domains "$apk" || echo "$name: headless-shot failed"
	flatpak kill "$engine" 2>/dev/null
	cp "$logs/$name" "$out/$name.domains" 2>/dev/null || : >"$out/$name.domains"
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

start on --env=ATL_DOMAIN_RULES=+api.mixpanel.com,-192.0.2.1
start off --env=ATL_DOMAIN_FILTER=off

log=$out/on.log
check yes "the engine has the block list: a listed name is blocked" 'ATL domain filter: blocked app-measurement\.com \(tracker list\)' "$log"
check yes "  ...the app gets no such host" 'lookup app-measurement\.com: UnknownHostException' "$log"
check no "a '+' rule beats the list" 'ATL domain filter: blocked api\.mixpanel\.com' "$log"
check no "a name that is not listed is not blocked" 'ATL domain filter: blocked example\.com' "$log"
check yes "an address blocked by rule is refused" 'ATL domain filter: blocked 192\.0\.2\.1 \(rule for this app\)' "$log"
check yes "  ...the app gets the refusal" 'connect 192\.0\.2\.1: .*ECONNREFUSED' "$log"
check yes "another address is not refused" 'connect 192\.0\.2\.2: ' "$log"
check no "  ...by the filter" 'connect 192\.0\.2\.2: .*ECONNREFUSED' "$log"
check yes "a WebView request to a listed name is blocked" 'ATL domain filter: blocked api\.amplitude\.com \(tracker list\)' "$log"
check yes "a WebView's sendBeacon to a listed name is blocked" 'ATL domain filter: blocked analytics\.eu\.adjust\.com \(tracker list\)' "$log"
for entry in analytics.eu.adjust.com app-measurement.com api.mixpanel.com example.com 192.0.2.1 192.0.2.2 api.amplitude.com; do
	check yes "server log has $entry with a time" "^$(echo "$entry" | sed 's/\./\\./g')	[0-9]{9,}\$" "$out/on.domains"
done
check no "the app did not crash" 'FATAL EXCEPTION|Fatal signal|uncaught Java exception' "$log"

log=$out/off.log
check yes "filter off: the app ran" 'connect 192\.0\.2\.2: ' "$log"
check no "filter off: nothing is blocked" 'ATL domain filter:' "$log"
check no "filter off: no server log" '.' "$out/off.domains"

rm -rf "$logs"
exit $fail
