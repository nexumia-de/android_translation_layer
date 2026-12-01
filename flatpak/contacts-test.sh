#!/bin/sh
# Headless check of Contact Scopes (src/installer-service/contacts.c): a fake ATL app (bwrap with a
# /.flatpak-info) asks the permission service for its contacts; evolution-data-server runs in a
# private session bus with its own, temporary configuration and address book holding three fake
# contacts, so the user's address book is never opened. No display needed.
#   flatpak/contacts-test.sh            (ATL_PERMISSION_SERVICE: the service binary, default builddir/)
# With ATL_TEST_APK (an APK that queries com.android.contacts and prints "CT: ..." lines, ending with
# "CT: done") it also runs ATL from builddir/ in a fake app sandbox (a /.flatpak-info, so ATL takes the
# Flatpak paths) on the current Wayland display, e.g. inside tools/headless-shot.sh.
# With ATL_APP_INFO_STEPS (shell commands, run with WAYLAND_DISPLAY set; "shot NAME" saves
# $ATL_SHOTS/NAME.png, "tap X Y" taps) it opens App info of that fake app from builddir/ and runs
# them, e.g. to pick a contact; the picks are printed afterwards. Example (taps for 360x720):
#   tools/headless-shot.sh -d 560 -l log -- env ATL_TEST_APK=test.apk ATL_APP_INFO_STEPS="tap 180 305; tap 180 536; tap 180 238; tap 320 142; shot picked" flatpak/contacts-test.sh
# Exit status 0 when every check is ok.
if [ -z "$ATL_CONTACTS_TEST_INNER" ]; then
	T=$(mktemp -d)
	# the display's socket by its full path, since XDG_RUNTIME_DIR moves
	[ -n "$WAYLAND_DISPLAY" ] && case $WAYLAND_DISPLAY in /*) ;; *) export WAYLAND_DISPLAY=$XDG_RUNTIME_DIR/$WAYLAND_DISPLAY ;; esac
	export ATL_BUILDDIR="$(realpath builddir)" ATL_SHOTS="$(realpath "${ATL_SHOTS:-.}")"
	[ -n "$ATL_TEST_APK" ] && export ATL_TEST_APK="$(realpath "$ATL_TEST_APK")"
	mkdir -p $T/run && chmod 700 $T/run
	# everything EDS reads and writes lives in $T; the bus is private, so the user's EDS is unreachable
	exec env ATL_CONTACTS_TEST_INNER=$T HOME=$T/home XDG_CONFIG_HOME=$T/config XDG_DATA_HOME=$T/data \
		XDG_CACHE_HOME=$T/cache XDG_RUNTIME_DIR=$T/run GSETTINGS_BACKEND=memory \
		FLATPAK_USER_DIR=$T/flatpak ATL_PERMISSION_SERVICE="$(realpath "${ATL_PERMISSION_SERVICE:-builddir/atl-permission-service}")" \
		dbus-run-session -- sh "$0" "$@"
fi
T=$ATL_CONTACTS_TEST_INNER
case "$XDG_DATA_HOME" in "$T"/*) ;; *) echo "not isolated"; exit 1 ;; esac
mkdir -p $HOME $XDG_CONFIG_HOME $XDG_DATA_HOME $XDG_CACHE_HOME $XDG_RUNTIME_DIR
chmod 700 $XDG_RUNTIME_DIR
id=de.nexumia.atl.org.example.contacts
other=de.nexumia.atl.org.example.other
for app in $id $other de.nexumia.atl.org.example.contactstest; do
	mkdir -p $FLATPAK_USER_DIR/app/$app/current/active/files/share/atl
	printf 'android.permission.READ_CONTACTS\n' > $FLATPAK_USER_DIR/app/$app/current/active/files/share/atl/permissions
	printf '[Application]\nname=%s\n' $app > $T/info-$app
done
/usr/libexec/xdg-permission-store --replace >$T/store.log 2>&1 &
store=$!
$ATL_PERMISSION_SERVICE >$T/service.log 2>&1 &
service=$!
trap 'kill $store $service 2>/dev/null; wait 2>/dev/null' EXIT
trap 'exit 1' INT TERM HUP
sleep 2

# three fake contacts in the private EDS's local address book; prints their scope keys
python3 -I - > $T/keys <<'EOF'
import gi
gi.require_version('EBook', '1.2')
gi.require_version('EBookContacts', '1.2')
gi.require_version('EDataServer', '1.2')
from gi.repository import EBook, EBookContacts, EDataServer
registry = EDataServer.SourceRegistry.new_sync(None)
source = registry.ref_builtin_address_book()
client = EBook.BookClient.connect_sync(source, 30, None)
cards = [
    "BEGIN:VCARD\nVERSION:3.0\nUID:test-alice\nFN:Alice Example\nN:Example;Alice;;;\nTEL;TYPE=CELL:+49 151 0000001\nEMAIL;TYPE=WORK:alice@example.org\nEND:VCARD",
    "BEGIN:VCARD\nVERSION:3.0\nUID:test-bob\nFN:Bob Sample\nN:Sample;Bob;;;\nTEL;TYPE=HOME:030 0000002\nEND:VCARD",
    "BEGIN:VCARD\nVERSION:3.0\nUID:test-carol\nFN:Carol Hidden\nTEL;TYPE=CELL:+49 151 0000003\nEND:VCARD",
]
for card in cards:
    client.add_contact_sync(EBookContacts.Contact.new_from_vcard(card), EBookContacts.BookOperationFlags.NONE, None)
for uid in ("test-alice", "test-bob", "test-carol"):
    print(source.get_uid() + "\t" + uid)
EOF
sandboxed() { info=$1; shift; bwrap --ro-bind /usr /usr --symlink usr/lib /lib --symlink usr/bin /bin --symlink usr/sbin /sbin --ro-bind /etc /etc --bind /tmp /tmp --proc /proc --dev /dev --ro-bind $info /.flatpak-info --setenv DBUS_SESSION_BUS_ADDRESS "$DBUS_SESSION_BUS_ADDRESS" -- "$@"; }
call() { app=$1; shift; sandboxed $T/info-$app gdbus call --session --timeout 60 --dest de.nexumia.atl.Permissions --object-path /de/nexumia/atl/Permissions --method de.nexumia.atl.Permissions.$1 2>&1; }
store_set() { gdbus call --session --dest org.freedesktop.impl.portal.PermissionStore --object-path /org/freedesktop/impl/portal/PermissionStore \
	--method org.freedesktop.impl.portal.PermissionStore.SetPermission de.nexumia.atl true "$1" "$2" "$3" >/dev/null; }
fail=0
check() { # what, expected substring, actual
	case $3 in *"$2"*) res=ok ;; *) res=FAIL; fail=1 ;; esac
	echo "$res: $1: $3"
}
check_not() { # what, unexpected substring, actual
	case $3 in *"$2"*) res=FAIL; fail=1 ;; *) res=ok ;; esac
	echo "$res: $1: $3"
}
alice=$(sed -n 1p $T/keys); bob=$(sed -n 2p $T/keys)
{
check "three fake contacts created" "3" "$(wc -l < $T/keys)"
check "address book for App info on the host" "Carol Hidden" "$(gdbus call --session --dest de.nexumia.atl.Permissions --object-path /de/nexumia/atl/Permissions --method de.nexumia.atl.Permissions.AddressBook 2>&1)"
check "address book refused to an app" AccessDenied "$(call $id AddressBook)"
check "nothing before READ_CONTACTS" "@a(xsssa(uss)a(uss)) []" "$(call $id ScopedContacts)"
store_set android.permission.READ_CONTACTS $id "['yes']"
check "allowed, none picked: empty" "@a(xsssa(uss)a(uss)) []" "$(call $id ScopedContacts)"
store_set atl.contact-scopes $id "['$alice', '$bob']"
r=$(call $id ScopedContacts)
check "picked contact Alice" "'Alice Example', 'Alice', 'Example', [(uint32 2, '+49 151 0000001', '')], [(uint32 2, 'alice@example.org', '')]" "$r"
check "picked contact Bob" "'Bob Sample', 'Bob', 'Sample', [(1, '030 0000002', '')]" "$r"
check_not "contact not picked stays hidden" "Carol" "$r"
check_not "address book uid not shown" "$(printf '%s' "$alice" | cut -f1)" "$r"
check "another app with the same permission sees nothing" "@a(xsssa(uss)a(uss)) []" "$(store_set android.permission.READ_CONTACTS $other "['yes']"; call $other ScopedContacts)"
r2=$(store_set atl.contact-scopes $other "['$alice']"; call $other ScopedContacts)
check_not "  ...and gets other ids for the same contact" "$(echo "$r" | grep -o '[0-9]\{6,\}' | head -1)" "$r2"
store_set android.permission.READ_CONTACTS $id "['no', '0']"
check "denied again: empty" "@a(xsssa(uss)a(uss)) []" "$(call $id ScopedContacts)"
store_set android.permission.READ_CONTACTS $id "['yes']"
store_set atl.contact-scopes $id "['$alice', 'no-such-book	x']"
check_not "a pick from a missing address book is left out" "Bob" "$(call $id ScopedContacts)"
if [ -n "$ATL_TEST_APK" ]; then
	app=de.nexumia.atl.org.example.contactstest
	printf 'android.permission.READ_CONTACTS\nandroid.permission.WRITE_CONTACTS\n' > $FLATPAK_USER_DIR/app/$app/current/active/files/share/atl/permissions
	# the host's root, plus a /.flatpak-info
	root=""
	for e in /*; do
		if [ -L "$e" ]; then root="$root --symlink $(readlink "$e") $e"; elif [ -d "$e" ]; then root="$root --dev-bind $e $e"; fi
	done
	runapp() { (cd $ATL_BUILDDIR && timeout 120 bwrap --tmpfs / $root --ro-bind $T/info-$app /.flatpak-info --chdir $ATL_BUILDDIR -- env RUN_FROM_BUILDDIR=1 LD_LIBRARY_PATH=. \
		ANDROID_APP_DATA_DIR=$T/appdata/ ./android-translation-layer "$ATL_TEST_APK" 2>&1) | tee -a $T/app-full.log | grep "^CT:" | tee -a $T/app.log; }
	echo "-- app, READ_CONTACTS not answered"; out=$(runapp)
	check "app: query refused without READ_CONTACTS" "read refused" "$out"
	store_set android.permission.READ_CONTACTS $app "['yes']"
	store_set atl.contact-scopes $app "['$alice', '$bob']"
	echo "-- app, allowed, Alice and Bob picked"; out=$(runapp)
	check "app: permission granted" "READ_CONTACTS check: 0" "$out"
	check "app: phones, sorted" "phones: 2 rows | contact_id=" "$out"
	check "app: Alice's mobile" "display_name=Alice Example, data1=+49 151 0000001, data2=2, data4=+491510000001" "$out"
	check_not "app: Carol hidden" "Carol" "$out"
	check "app: contacts with phone" "contacts: 2 rows" "$out"
	check "app: email via Data.CONTENT_URI" "data1=alice@example.org" "$out"
	check "app: structured names sorted by family name" "names via data: 2 rows | data2=Alice, data3=Example | data2=Bob, data3=Sample" "$out"
	check "app: phone lookup by national number" "phone lookup: 1 rows | _id=" "$out"
	check "app: phone filter" "phone filter bob: 1 rows | display_name=Bob Sample" "$out"
	check "app: unknown column reads NULL, no account" "account_type=null, vendor_column=null" "$out"
	check "app: groups empty" "groups: 0 rows" "$out"
	check "app: write refused without WRITE_CONTACTS" "write refused" "$out"
	store_set android.permission.WRITE_CONTACTS $app "['yes']"
	echo "-- app, WRITE_CONTACTS yes"; out=$(runapp)
	check "app: write accepted and dropped" "insert: content://com.android.contacts/raw_contacts/0" "$out"
	check "  ...nothing new in the address book" "Carol Hidden" "$(gdbus call --session --dest de.nexumia.atl.Permissions --object-path /de/nexumia/atl/Permissions --method de.nexumia.atl.Permissions.AddressBook 2>&1 | grep -v org.example)"
fi
if [ -n "$ATL_APP_INFO_STEPS" ]; then
	app=de.nexumia.atl.org.example.contactstest
	mkdir -p $FLATPAK_USER_DIR/exports/share/applications
	printf '[Desktop Entry]\nType=Application\nName=Contacts Test\nExec=true\n' > $FLATPAK_USER_DIR/exports/share/applications/$app.desktop
	(cd $ATL_BUILDDIR && exec env RUN_FROM_BUILDDIR=1 LD_LIBRARY_PATH=. ./android-translation-layer --app-info org.example.contactstest) >$T/app-info.log 2>&1 &
	appinfo=$!
	sleep 6
	shot() { grim -s 0.5 "$ATL_SHOTS/$1.png"; }
	tap() { wl-pointer -s 360x720 tap "$1" "$2"; sleep 2; }
	eval "$ATL_APP_INFO_STEPS"
	kill $appinfo 2>/dev/null
	echo "picks after App info: $(gdbus call --session --dest org.freedesktop.impl.portal.PermissionStore --object-path /org/freedesktop/impl/portal/PermissionStore --method org.freedesktop.impl.portal.PermissionStore.GetPermission de.nexumia.atl atl.contact-scopes $app 2>&1)"
fi
check "Version 5" "5" "$(gdbus call --session --dest de.nexumia.atl.Permissions --object-path /de/nexumia/atl/Permissions --method org.freedesktop.DBus.Properties.Get de.nexumia.atl.Permissions Version 2>&1)"
} 2>&1 | tee $T/result.txt
echo "results in $T/result.txt"
! grep -q "^FAIL" $T/result.txt
