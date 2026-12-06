#!/bin/sh
# Test of android.atl.AppDefaults and of res/app-defaults.txt on a plain
# JVM (docs/app-defaults.md). No ATL build is needed.
#
# Usage: run.sh WORKDIR
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$here/../..
work=$1
rm -rf "$work"
mkdir -p "$work/classes" "$work/dir"
javac -nowarn -d "$work/classes" "$here/AppDefaultsTest.java" "$here"/stubs/android/atl/*.java \
	"$root/src/api-impl/android/atl/AppDefaults.java"
cp "$root/res/app-defaults.txt" "$work/dir/"
run() { java -cp "$work/classes" -Dtest.dir="$work/dir" -Dtest.package="$1" AppDefaultsTest "$2"; }
unset ATL_GMS_STUB
run de.dhl.paket 1
run org.fdroid.fdroid -
ATL_GMS_STUB=0 run de.dhl.paket 1
# a broken file is reported, and apps run without defaults
echo "broken" >"$work/dir/app-defaults.txt"
run de.dhl.paket - 2>"$work/err"
grep -q "apps run without their default settings" "$work/err"
echo "app defaults test ok"
