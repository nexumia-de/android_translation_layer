#!/bin/sh
# Compile the app Flatpaks make-app.sh generated in the background, so that
# their first start after an engine update or an install does not run
# dex2oat while the user waits (docs/performance.md, "Compiling in the
# background"). Each app is compiled in its own sandbox by the engine
# itself (android-translation-layer --compile-only, which creates the class
# loader the app's start creates and so runs the same dex2oat into the same
# files), one app at a time, at the lowest priority, the most recently used
# app first, and only on mains power or with enough battery and memory.
#
# Usage: flatpak/compile-apps.sh [options] [APP_ID...]
#
#   -q       queue the given apps and start the user service that compiles
#            them, then exit (update-apps.sh and make-app.sh do this)
#   -i       install (or refresh) the user units, then exit
#   -f       compile now even on battery or with little free memory
#   -l       list the queue
#
# Without -q, -i or -l: compile the queued apps (what the service runs);
# APP_IDs given are queued first. The queue is a directory of files named
# after the apps, so it survives a reboot; an app leaves it when its compile
# finished, or after three attempts that did not end with compiled code
# (dex2oat failed on it, see art_standalone's OatFileAssistant). A start of
# the app while it is compiled does not compile a second time: it runs
# without compiled code and uses the result at its next start.
#
# Installed as libexec/android-translation-layer/compile-app-flatpaks.
set -eu

queue=${XDG_STATE_HOME:-$HOME/.local/state}/android_translation_layer/compile-queue
user_dir=${FLATPAK_USER_DIR:-${XDG_DATA_HOME:-$HOME/.local/share}/flatpak}
# battery level below which nothing is compiled without mains power, in percent
min_battery=30
# MemAvailable below which nothing is compiled, in MiB: dex2oat -j2 of a large
# app (WhatsApp, Duolingo) takes about 500 to 700 MB
min_memory=1500
# limits of the compile's cgroup (see run_compile)
memory_high=700M
cpu_weight=20
max_attempts=3

mode=run force=

usage() { awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "$0"; exit "${1:-0}"; }

while getopts "qiflh" opt; do
	case $opt in
	q) mode=queue ;;
	i) mode=install ;;
	f) force=1 ;;
	l) mode=list ;;
	h) usage 0 ;;
	*) usage 1 ;;
	esac
done
shift $((OPTIND - 1))

script=$(cd "$(dirname "$0")" && pwd)/$(basename "$0")

install_units() {
	units_dir=
	for dir in "$(dirname "$0")/compile-apps" "$(dirname "$0")/../../share/android-translation-layer/compile-apps"; do
		[ -f "$dir/atl-compile-apps.service" ] && { units_dir=$dir; break; }
	done
	[ -n "$units_dir" ] || { echo "compile-apps/ not found" >&2; return 1; }
	config=${XDG_CONFIG_HOME:-$HOME/.config}/systemd/user
	mkdir -p "$config"
	changed=
	for unit in atl-compile-apps.service atl-compile-apps.timer; do
		sed -e "s|@SCRIPT@|$script|" -e "s|@MEMORY_HIGH@|$memory_high|" -e "s|@CPU_WEIGHT@|$cpu_weight|" \
			"$units_dir/$unit" > "$config/$unit.new"
		if cmp -s "$config/$unit.new" "$config/$unit"; then
			rm "$config/$unit.new"
		else
			mv "$config/$unit.new" "$config/$unit"
			changed=1
		fi
	done
	[ -z "$changed" ] || systemctl --user daemon-reload 2>/dev/null || true
	systemctl --user enable --now atl-compile-apps.timer >/dev/null 2>&1 ||
		echo "warning: the timer for compiling apps is not enabled" >&2
}

queue_apps() {
	mkdir -p "$queue"
	for id in "$@"; do
		# a new engine or APK: earlier attempts no longer count
		rm -f "$queue/$id"
		: > "$queue/$id"
	done
}

case $mode in
install)
	install_units
	exit
	;;
queue)
	[ $# -gt 0 ] || exit 0
	queue_apps "$@"
	install_units || true
	# --no-block: the caller (an install, the engine update) does not wait. A run in progress
	# reads the queue again after each app.
	systemctl --user start --no-block atl-compile-apps.service 2>/dev/null ||
		echo "warning: atl-compile-apps.service did not start; the apps compile at their next start" >&2
	exit 0
	;;
list)
	ls "$queue" 2>/dev/null || true
	exit 0
	;;
esac

[ $# -eq 0 ] || queue_apps "$@"

# one run at a time: the timer, a queue request and a manual run may overlap
exec 9>"${XDG_RUNTIME_DIR:-/tmp}/atl-compile-apps.lock"
flock -n 9 || { echo "another run compiles the apps"; exit 0; }

# mains power, or a battery above min_battery, or no battery at all
power_ok() {
	battery=
	for supply in /sys/class/power_supply/*; do
		[ -r "$supply/type" ] || continue
		case $(cat "$supply/type") in
		Mains | USB | USB_* | Wireless)
			[ "$(cat "$supply/online" 2>/dev/null)" = 1 ] && return 0
			;;
		Battery)
			[ "$(cat "$supply/scope" 2>/dev/null)" = Device ] && continue
			case $(cat "$supply/status" 2>/dev/null) in Charging | Full) return 0 ;; esac
			level=$(cat "$supply/capacity" 2>/dev/null) || continue
			[ -z "$battery" ] || [ "$level" -gt "$battery" ] && battery=$level
			;;
		esac
	done
	[ -z "$battery" ] || [ "$battery" -ge "$min_battery" ]
}

memory_ok() {
	available=$(awk '/^MemAvailable:/ { print int($2 / 1024) }' /proc/meminfo)
	[ "$available" -ge "$min_memory" ]
}

# the app's last use: its data changes while it runs (shared_prefs, databases); its compiled
# code is in cache/, which this script changes itself
last_used() {
	newest=0
	for path in "$HOME/.var/app/$1/data/android_translation_layer"/*_ \
		"$HOME/.var/app/$1/data/android_translation_layer"/*_/shared_prefs \
		"$HOME/.var/app/$1/data/android_translation_layer"/*_/databases \
		"$HOME/.var/app/$1/data/android_translation_layer"/*_/files; do
		[ -e "$path" ] || continue
		t=$(stat -c %Y "$path")
		[ "$t" -gt "$newest" ] && newest=$t
	done
	echo "$newest"
}

# skipped: apps not to try again in this run
skipped=" "
next_app() {
	for f in "$queue"/*; do
		[ -f "$f" ] || continue
		id=${f##*/}
		case $skipped in *" $id "*) continue ;; esac
		echo "$(last_used "$id") $id"
	done | sort -rn | awk 'NR == 1 { print $2 }'
}

# flatpak run moves the app into its own scope under app.slice, out of this service's cgroup:
# give that scope this service's limits once it exists
limit_scope() {
	i=0
	while [ $i -lt 50 ] && kill -0 "$1" 2>/dev/null; do
		cgroup=$(sed -n 's|^0::||p' "/proc/$1/cgroup" 2>/dev/null) || cgroup=
		case $cgroup in
		*/app-flatpak-*.scope)
			systemctl --user set-property --runtime "${cgroup##*/}" \
				MemoryHigh="$memory_high" CPUWeight="$cpu_weight" IOWeight=10 2>/dev/null ||
				echo "warning: could not limit ${cgroup##*/}" >&2
			return 0
			;;
		esac
		sleep 0.1
		i=$((i + 1))
	done
}

while :; do
	id=$(next_app)
	[ -n "$id" ] || break
	if [ -z "$force" ] && ! power_ok; then
		echo "on battery below $min_battery %: compiling later"
		break
	fi
	if [ -z "$force" ] && ! memory_ok; then
		echo "less than $min_memory MiB of memory available: compiling later"
		break
	fi
	if [ ! -f "$user_dir/app/$id/current/active/files/bin/atl-app" ]; then
		echo "$id: not installed, or not an app make-app.sh generated; removed from the queue"
		rm -f "$queue/$id"
		continue
	fi
	attempts=$(cat "$queue/$id" 2>/dev/null) || attempts=
	attempts=$((${attempts:-0} + 1))
	echo "$attempts" > "$queue/$id"

	echo "$id: compiling (attempt $attempts)"
	start=$(date +%s)
	# -j2: half of dex2oat's threads and less of its memory; the result is the same
	flatpak run --command=atl-app "$id" --compile-only -X -Xcompiler-option -X -j2 </dev/null &
	pid=$!
	limit_scope "$pid"
	rc=0
	wait "$pid" || rc=$?
	if [ $rc -eq 0 ]; then
		echo "$id: compiled in $(($(date +%s) - start)) s"
		rm -f "$queue/$id"
	elif [ "$attempts" -ge $max_attempts ]; then
		echo "$id: no compiled code after $attempts attempts (status $rc); removed from the queue" >&2
		rm -f "$queue/$id"
	else
		# the app's start compiled it at the same time, or dex2oat was stopped: next run
		echo "$id: not compiled (status $rc), tried again later" >&2
		skipped="$skipped$id "
	fi
done
# a postponed compile is no failure of the service; the timer runs it again
exit 0
