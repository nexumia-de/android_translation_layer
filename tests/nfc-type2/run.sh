#!/bin/sh
# Test of android.nfc.Type2Tag (reading NDEF from an NFC Forum Type 2 tag,
# docs/nfc.md) on a plain JVM. No ATL build is needed.
#
# Usage: run.sh WORKDIR
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$here/../..
work=$1
rm -rf "$work"
mkdir -p "$work/classes"
javac -nowarn -d "$work/classes" "$here/Type2TagTest.java" "$root/src/api-impl/android/nfc/Type2Tag.java"
java -cp "$work/classes" Type2TagTest
