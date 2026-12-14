#!/bin/sh
# Turn one APK into its own Flatpak and install it into the user
# installation (docs/hardening-roadmap.md). ATL's --install-flatpak runs
# it (installed as libexec/android-translation-layer/make-app-flatpak)
# with the name, icon, URL schemes and permissions read from the APK;
# by hand it is a development tool.
#
# Usage: flatpak/make-app.sh [options] <apk> [split apks...]
#
#   -p PACKAGE  Android package name (required)
#   -n NAME     app name for the launcher (default: PACKAGE)
#   -i ICON     PNG or SVG icon
#   -b BASE     base app with the ATL engine (default: de.nexumia.atl.BaseApp)
#   -a ARGS     extra ATL arguments, e.g. "--sdk-int 26 -w 360 -h 720"
#   -m TYPES    MIME types the launcher handles, ';'-separated
#               (x-scheme-handler/<scheme> from the APK's intent filters)
#   -P PERMS    Android permissions the APK requests, ';'-separated;
#               mapped to Flatpak permissions (phase 4 table)
#   -V VERSION  the APK's versionName, shown in App info (--app-info)
#   -N yes|no   internet: the user's answer for an app with android.permission.INTERNET,
#               written as a user override (flatpak override --user); without -N an
#               earlier answer stays, and without any answer the app has no network
#   -B yes|no   Bluetooth: the user's answer for an app with a Bluetooth permission
#               (BlueZ on the system bus), a user override like -N; also stored as the
#               answer to BLUETOOTH_CONNECT and BLUETOOTH_SCAN in the permission store
#   -T SDK      the APK's target SDK (the permission service reviews apps below 23)
#   -I PACKAGE  the app store that installs it (installer of record); none for a file
#   -f ARG      extra finish-arg, repeatable, e.g. -f --share=network
#   -r DIR      local repository (default: ~/.local/share/android_translation_layer/flatpak-repo)
#
# Every app gets Wayland, the GPU, IPC, feedbackd (vibration), audio
# playback through a pulse server that refuses recording (microphone/)
# and the installer service's runtime permissions, plus what -P maps and
# -f adds. The app id is de.nexumia.atl.<PACKAGE>, so it cannot collide
# with a real Flatpak of the same name.
set -eu

base=de.nexumia.atl.BaseApp
repo=$HOME/.local/share/android_translation_layer/flatpak-repo
version= target_sdk= installer= pkg= name= icon= atl_args= finish= mime_types= permissions= network= bluetooth=

usage() { awk 'NR > 1 && /^#/ { sub(/^# ?/, ""); print; next } NR > 1 { exit }' "$0"; exit "${1:-0}"; }

while getopts "p:n:i:b:a:m:P:N:B:V:f:r:hT:I:" opt; do
	case $opt in
	p) pkg=$OPTARG ;;
	n) name=$OPTARG ;;
	i) icon=$OPTARG ;;
	b) base=$OPTARG ;;
	a) atl_args=$OPTARG ;;
	m) mime_types=$OPTARG ;;
	P) permissions=$OPTARG ;;
	T) target_sdk=$OPTARG ;;
	N) network=$OPTARG ;;
	B) bluetooth=$OPTARG ;;
	V) version=$OPTARG ;;
	I) installer=$OPTARG ;;
	f) finish="$finish $OPTARG" ;;
	r) repo=$OPTARG ;;
	h) usage 0 ;;
	*) usage 1 ;;
	esac
done
shift $((OPTIND - 1))
[ $# -ge 1 ] && [ -n "$pkg" ] || usage 1
case $network in yes | no | '') ;; *) echo "-N: yes or no, not $network" >&2; exit 1 ;; esac
case $bluetooth in yes | no | '') ;; *) echo "-B: yes or no, not $bluetooth" >&2; exit 1 ;; esac
# The package name, label and schemes come from the APK: check the name
# like Android does, and keep the label to one line of a desktop file.
if ! printf '%s\n' "$pkg" | grep -Eqx '[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+'; then
	echo "invalid package name: $pkg" >&2
	exit 1
fi
name=$(printf '%s' "${name:-$pkg}" | tr '\000-\037\177' ' ')
id=de.nexumia.atl.$pkg

# Android permission -> Flatpak permission (docs/hardening-roadmap.md,
# phase 4); the rest needs portals or the broker and is not granted.
# Internet is never in the metadata: the user is asked (-N), and the
# answer is a user override that updates keep.
wants_network= wants_bluetooth=
for perm in $(printf '%s' "$permissions" | tr ';' ' '); do
	case $perm in
	# network (asked separately), and the host's UnifiedPush distributor for push messages (docs/push.md)
	android.permission.INTERNET) wants_network=1; finish="$finish --talk-name=org.unifiedpush.Distributor.*" ;;
	# app stores: the host's installer service, which asks the user (for updates without asking only if allowed in App info)
	android.permission.REQUEST_INSTALL_PACKAGES) finish="$finish --talk-name=de.nexumia.atl.Installer" ;;
	# BlueZ on the system bus (asked separately, like the network)
	android.permission.BLUETOOTH | android.permission.BLUETOOTH_ADMIN | android.permission.BLUETOOTH_CONNECT | android.permission.BLUETOOTH_SCAN) wants_bluetooth=1 ;;
	# NFC tags through the host's pcscd (android.nfc on PC/SC, docs/nfc.md)
	android.permission.NFC) finish="$finish --socket=pcsc" ;;
	esac
done

mime_line=
exec_args=
for type in $(printf '%s' "$mime_types" | tr ';' ' '); do
	if printf '%s\n' "$type" | grep -Eqx 'x-scheme-handler/[A-Za-z][A-Za-z0-9+.-]*'; then
		mime_line="$mime_line$type;"
	fi
done
if [ -n "$mime_line" ]; then
	mime_line="MimeType=$mime_line"
	exec_args=" --uri %u"
fi

base_dir=$(flatpak info --user --show-location "$base" 2>/dev/null || flatpak info --show-location "$base")
runtime=$(flatpak info --show-runtime "$base")

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
build=$work/build
mkdir -p "$build/files"

cp -a "$base_dir/files/." "$build/files/"
rm -f "$build/files/manifest.json"

# the APK first, split APKs after it, as ATL takes them on the command line
apks=
i=0
for apk in "$@"; do
	install -D -m 644 "$apk" "$build/files/share/atl/apk$i.apk"
	apks="$apks /app/share/atl/apk$i.apk"
	i=$((i + 1))
done

# the <uses-permission> list, one per line: the permission service grants only what the APK requests
printf '%s' "$permissions" | tr ';' '\n' > "$build/files/share/atl/permissions"
# the target SDK, for the legacy permission review
printf '%s\n' "$target_sdk" | tr -cd '0-9\n' > "$build/files/share/atl/target-sdk"
# the installer of record: the only app store that may update it without asking (--install-ask --unattended)
printf '%s\n' "$installer" | tr -cd 'A-Za-z0-9_.\n' > "$build/files/share/atl/installer"
# the engine it copied: update-apps.sh moves it to the next one
(flatpak info --user --show-commit "$base" 2>/dev/null || flatpak info --show-commit "$base") > "$build/files/share/atl/engine"
# every app may ask the permission service (atl-permission-service), which asks the user
finish="$finish --talk-name=de.nexumia.atl.Permissions"

cat > "$build/files/bin/atl-app" <<EOF
#!/bin/sh
exec android-translation-layer --gapplication-app-id=$id $atl_args$apks "\$@"
EOF
chmod 755 "$build/files/bin/atl-app"

icon_line=
if [ -n "$icon" ]; then
	case $icon in
	*.svg) install -D -m 644 "$icon" "$build/files/share/icons/hicolor/scalable/apps/$id.svg" ;;
	*) install -D -m 644 "$icon" "$build/files/share/icons/hicolor/512x512/apps/$id.png" ;;
	esac
	icon_line="Icon=$id"
fi
# D-Bus activation, as ATL's launchers outside a sandbox: a link or Open reaches the running app
# instead of starting a second one; Flatpak exports the service file and runs it in the sandbox
mkdir -p "$build/files/share/dbus-1/services"
cat > "$build/files/share/dbus-1/services/$id.service" <<EOF
[D-BUS Service]
Name=$id
Exec=/app/bin/atl-app --dbus-activated
EOF

# the APK's version for App info (--app-info); the <uses-permission> list comes with #75
printf '%s\n' "$version" | tr -d '\000-\011\013-\037' | head -n 1 > "$build/files/share/atl/version"

mkdir -p "$build/files/share/applications"
cat > "$build/files/share/applications/$id.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=$name
DBusActivatable=true
Exec=atl-app$exec_args
$icon_line
$mime_line
X-Purism-FormFactor=Workstation;Mobile;
StartupNotify=true
Actions=app-info;

[Desktop Action app-info]
Name=App Info
Exec=atl-app --dbus-activated
EOF

cat > "$build/metadata" <<EOF
[Application]
name=$id
runtime=$runtime
command=atl-app
EOF

# Audio (docs/hardening-roadmap.md, phase 4: microphone): only the socket of
# a second pipewire-pulse that refuses every record stream, never the normal
# one; an app the user allows to record gets the normal socket as a user
# override. Set up here, in the user's own configuration, so no app is
# installed before it exists.
norecord_dir=${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/atl-pulse-norecord
microphone_dir=
for dir in "$(dirname "$0")/microphone" "$(dirname "$0")/../../share/android-translation-layer/microphone"; do
	[ -f "$dir/atl-pulse-norecord.conf" ] && { microphone_dir=$dir; break; }
done
if [ -n "$microphone_dir" ]; then
	config=${XDG_CONFIG_HOME:-$HOME/.config}
	mkdir -p "$config/pipewire/atl-pulse-norecord.conf.d" "$config/systemd/user"
	ln -sf /usr/share/pipewire/pipewire-pulse.conf "$config/pipewire/atl-pulse-norecord.conf"
	sed "s|@RUNTIME_DIR@|${norecord_dir%/atl-pulse-norecord}|" "$microphone_dir/atl-pulse-norecord.conf" \
		> "$config/pipewire/atl-pulse-norecord.conf.d/50-atl.conf"
	if ! cmp -s "$microphone_dir/atl-pulse-norecord.service" "$config/systemd/user/atl-pulse-norecord.service"; then
		cp "$microphone_dir/atl-pulse-norecord.service" "$config/systemd/user/"
		systemctl --user daemon-reload 2>/dev/null || true
	fi
	systemctl --user enable --now atl-pulse-norecord.service >/dev/null 2>&1 ||
		echo "warning: atl-pulse-norecord.service did not start; the app has no sound" >&2
else
	echo "warning: microphone/ not found; the app has no sound" >&2
fi

# shellcheck disable=SC2086 # $finish is a list of arguments
flatpak build-finish "$build" --socket=wayland --device=dri --share=ipc \
	--filesystem=xdg-run/atl-pulse-norecord:ro --env=PULSE_SERVER="unix:$norecord_dir/native" \
	--talk-name=org.sigxcpu.Feedback $finish >/dev/null
flatpak build-export "$repo" "$build" stable >/dev/null
# the appstream branches: without them "flatpak update" fails on the remote
# ("No such ref 'appstream2/aarch64' in remote atl-local")
flatpak build-update-repo "$repo" >/dev/null
flatpak remote-add --user --if-not-exists --no-gpg-verify atl-local "$repo"
flatpak remote-modify --user --url="file://$repo" atl-local
# not "flatpak info": Flatpak 1.18.4 aborts in it for apps from atl-local (exit status 134), which
# looked like "not installed", so updates were skipped
if flatpak list --user --app --columns=application | grep -qxF "$id"; then
	flatpak update --user -y --noninteractive "$id"
else
	flatpak install --user -y --noninteractive atl-local "$id//stable"
fi
# an app that no longer requests INTERNET loses an earlier "yes"
if [ -z "$wants_network" ]; then
	flatpak override --user --unshare=network "$id"
elif [ "$network" = yes ]; then
	flatpak override --user --share=network "$id"
elif [ "$network" = no ]; then
	flatpak override --user --unshare=network "$id"
fi
# Bluetooth the same way; the permission service and App info read the answer from the permission
# store (BLUETOOTH_CONNECT, BLUETOOTH_SCAN) and write this override when it changes
store_bluetooth() {
	for perm in android.permission.BLUETOOTH_CONNECT android.permission.BLUETOOTH_SCAN; do
		gdbus call --session --dest org.freedesktop.impl.portal.PermissionStore \
			--object-path /org/freedesktop/impl/portal/PermissionStore \
			--method org.freedesktop.impl.portal.PermissionStore.SetPermission \
			de.nexumia.atl true "$perm" "$id" "$1" >/dev/null ||
			echo "warning: could not store the Bluetooth answer" >&2
	done
}
if [ -z "$wants_bluetooth" ]; then
	flatpak override --user --system-no-talk-name=org.bluez "$id"
elif [ "$bluetooth" = yes ]; then
	flatpak override --user --system-talk-name=org.bluez "$id"
	store_bluetooth "['yes']"
elif [ "$bluetooth" = no ]; then
	flatpak override --user --system-no-talk-name=org.bluez "$id"
	store_bluetooth "['no', '1']"
fi
# back navigation as chosen on the "Android apps" page (android-translation-layer --android-apps)
settings=${XDG_CONFIG_HOME:-$HOME/.config}/android_translation_layer/settings.ini
navigation=$(sed -n '/^\[navigation\]/,/^\[/s/^mode=//p' "$settings" 2>/dev/null | head -n 1)
case $navigation in
buttons | gesture | both) flatpak override --user --env=ATL_NAVIGATION="$navigation" "$id" ;;
esac
# engine updates reach the app through update-apps.sh, which these units run
update_apps=
for script in "$(dirname "$0")/update-apps.sh" "$(dirname "$0")/update-app-flatpaks"; do
	[ -x "$script" ] && { update_apps=$script; break; }
done
if [ -n "$update_apps" ]; then
	"$update_apps" -b "$base" -i
else
	echo "warning: update-apps.sh not found; engine updates will not reach the app" >&2
fi
# compiled in the background, not at its first start
compile_apps=
for script in "$(dirname "$0")/compile-apps.sh" "$(dirname "$0")/compile-app-flatpaks"; do
	[ -x "$script" ] && { compile_apps=$script; break; }
done
if [ -n "$compile_apps" ]; then
	"$compile_apps" -q "$id"
else
	echo "warning: compile-apps.sh not found; the app compiles at its first start" >&2
fi
echo "installed $id"
