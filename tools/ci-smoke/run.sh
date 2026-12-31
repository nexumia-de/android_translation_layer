#!/bin/sh
# App smoke test for CI: start F-Droid, CoMaps and the test app (tests/smoke-app) with the installed
# engine Flatpak, each with empty data and without network, in an own headless sway with software
# rendering (tools/headless-shot.sh), and judge each start from its log and three screenshots taken
# about 2.5 and 2 seconds apart.
#
# usage: tools/ci-smoke/run.sh [-o OUT] APKDIR SMOKE_APK
#
#   -o OUT     output directory (default smoke-out): NAME.log, NAME-1.png to NAME-3.png, results.tsv
#   APKDIR     the directory tools/ci-smoke/fetch.sh filled
#   SMOKE_APK  the APK tests/smoke-app/build.sh built
#
# Results of a start:
#   ok       running at every screenshot, no crash line in the log, a picture that is not blank
#   crash    the app exited before the last screenshot, or its log has a crash line
#   blank    the last screenshot is one colour, or nearly (check-shot.py)
#   stalled  the test app only: two of the three screenshots are the same, so its SurfaceView
#            inside Compose showed no new frame, or went back to an old one
#   pixels   the bitmap modes only: the app did not log that its bitmap's pixels are right
#   cpu      the bitmap modes only: the pixels are right, but ATL did not say that it drew with the
#            renderer of the default display
#
# The test app is started six times: as it is; with a large bitmap (-e mode=bitmap), which ATL
# draws with the GPU renderer of the default display; and four times in a mode that must give
# another result than ok (-e mode=stall, blank, crash, bitmap-small: a bitmap too small for that
# renderer, so "cpu"). So every run shows that the checks trip. Exit status 0 when every start gave the result expected of it.
set -u
tools=$(cd "$(dirname "$0")/.." && pwd)
engine=de.nexumia.atl.BaseApp
out=smoke-out
while getopts "o:h" opt; do
	case $opt in
	o) out=$OPTARG ;;
	h) awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "$0"; exit 0 ;;
	*) exit 1 ;;
	esac
done
shift $((OPTIND - 1))
[ $# -eq 2 ] || { echo "usage: $0 [-o OUT] APKDIR SMOKE_APK" >&2; exit 1; }
apks=$(cd "$1" && pwd)
smoke_apk=$(cd "$(dirname "$2")" && pwd)/$(basename "$2")
mkdir -p "$out"
out=$(cd "$out" && pwd)

apk_of() { echo "$apks/$(awk -v name="$1" '$1 == name { print $2 }' "$tools/ci-smoke/apps.txt")"; }
crash='ATL: uncaught Java exception in activity_start|FATAL EXCEPTION|Fatal signal|SIGSEGV|SIGABRT|Unable to Launch JVM|Failed to map image|java.lang.UnsatisfiedLinkError|Aborted'
failed=0
printf 'start\texpected\tresult\tseconds\tdetail\n' >"$out/results.tsv"

# start NAME EXPECTED MOVING DELAY APK [ATL arguments]
start() {
	name=$1 expected=$2 moving=$3 delay=$4 apk=$5
	shift 5
	echo "::group::$name"
	# empty data
	flatpak kill "$engine" 2>/dev/null
	rm -rf "$HOME/.var/app/$engine"
	t0=$(date +%s)
	result=ok
	# WLR_RENDERER=pixman: sway composes in software; without a GPU Mesa gives the app llvmpipe.
	# No title bar and no back button, so a blank app is a blank picture.
	WLR_RENDERER=pixman "$tools/headless-shot.sh" -c sway -d "$delay" -w 2 -l "$out/$name.log" \
		-x "shot '$out/$name-1.png'" -x "sleep 0.45; shot '$out/$name-2.png'" -o "$out/$name-3.png" -- \
		flatpak run --user --socket=wayland --share=ipc --device=dri --unshare=network \
		--filesystem="$(dirname "$apk"):ro" \
		--env=ATL_DISABLE_WINDOW_DECORATIONS=1 --env=ATL_NAVIGATION=gesture \
		"$engine" -w 360 -h 720 --sdk-int 26 "$@" "$apk" || result=crash
	flatpak kill "$engine" 2>/dev/null
	detail=$(tr -d '\000' <"$out/$name.log" 2>/dev/null | grep -a -m1 -E "$crash" | cut -c1-160)
	[ -n "$detail" ] && result=crash
	# what ATL itself reported, e.g. that SurfaceView buffers are GL textures here (no dmabufs)
	tr -d '\000' <"$out/$name.log" 2>/dev/null | grep -a '^ATL: ' | sort | uniq -c
	if [ "$result" = ok ] && ! "$tools/ci-smoke/check-shot.py" blank "$out/$name-3.png"; then
		result=blank
	fi
	if [ "$result" = ok ] && [ "$moving" = bitmap ]; then
		if ! tr -d '\000' <"$out/$name.log" | grep -a -q 'bitmap [0-9x]* pixels right'; then
			result=pixels
		elif ! tr -d '\000' <"$out/$name.log" | grep -a -q '^ATL: off-screen drawing uses '; then
			result=cpu
		fi
		tr -d '\000' <"$out/$name.log" | grep -a 'bitmap [0-9x]* pixels'
	fi
	if [ "$result" = ok ] && [ "$moving" = moving ]; then
		for pair in "1 2" "2 3" "1 3"; do
			"$tools/ci-smoke/check-shot.py" same "$out/$name-${pair% *}.png" "$out/$name-${pair#* }.png" || result=stalled
		done
	fi
	[ "$result" = "$expected" ] || failed=1
	printf '%s\t%s\t%s\t%s\t%s\n' "$name" "$expected" "$result" "$(($(date +%s) - t0))" "${detail:--}" | tee -a "$out/results.tsv"
	echo "::endgroup::"
}

start fdroid ok still 90 "$(apk_of fdroid)"
start comaps ok still 90 "$(apk_of comaps)"
start smoke-frames ok moving 45 "$smoke_apk"
start smoke-stall stalled moving 45 "$smoke_apk" -e mode=stall
start smoke-blank blank still 45 "$smoke_apk" -e mode=blank
start smoke-crash crash still 45 "$smoke_apk" -e mode=crash
start smoke-bitmap ok bitmap 45 "$smoke_apk" -e mode=bitmap
start smoke-bitmap-small cpu bitmap 45 "$smoke_apk" -e mode=bitmap-small

echo
column -t -s "$(printf '\t')" "$out/results.tsv"
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
	{
		echo "### App smoke test"
		echo
		awk -F'\t' 'NR == 1 { print "| " $1 " | " $2 " | " $3 " | " $4 " | " $5 " |"; print "|---|---|---|---|---|"; next }
			{ print "| " $1 " | " $2 " | " ($2 == $3 ? $3 : "**" $3 "**") " | " $4 " | " $5 " |" }' "$out/results.tsv"
	} >>"$GITHUB_STEP_SUMMARY"
fi
[ $failed -eq 0 ] || echo "A start did not give the result expected of it." >&2
exit $failed
