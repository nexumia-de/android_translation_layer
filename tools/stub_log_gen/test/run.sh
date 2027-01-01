#!/bin/sh
# Test of the stub log on a plain JVM: instruments Fixture.class, runs it
# with and without ATL_STUB_LOG and compares the stubs logged and their
# counts with expected.txt. No ATL build is needed.
#
# Usage: run.sh WORKDIR [run.py options, e.g. --asm JAR --asm-tree JAR]
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$here/../../..
work=$1
shift
rm -rf "$work"
mkdir -p "$work/classes"

javac -nowarn -d "$work/classes" "$here/Fixture.java" "$root/src/api-impl/android/atl/StubLog.java"
(cd "$work/classes" && jar cf ../in.jar .)
python3 "$here/../run.py" --outdir "$work/tool" --input "$work/in.jar" --output "$work/out.jar" "$@"

# off: nothing is printed, except by the JVM when JAVA_TOOL_OPTIONS is set
if java -cp "$work/out.jar" Fixture 2>&1 | grep -qv '^Picked up '; then
	echo "FAIL: output without ATL_STUB_LOG"
	exit 1
fi

ATL_STUB_LOG=1 java -cp "$work/out.jar" Fixture 2>"$work/log" >/dev/null

# every stub is logged once with its caller, and counted
grep '^ATL-STUB ' "$work/log" | cut -d' ' -f2 | sort >"$work/logged"
grep '^ATL-STUB-COUNT ' "$work/log" | sed 's/^ATL-STUB-COUNT //' | awk -F'\t' '{ print $2 "\t" $1 }' | LC_ALL=C sort >"$work/counted"
cut -f1 "$here/expected.txt" | sort >"$work/expected-names"
LC_ALL=C sort "$here/expected.txt" | diff -u - "$work/counted"
sort "$work/expected-names" | diff -u - "$work/logged"
grep -q '    at Fixture.main' "$work/log" || { echo "FAIL: no caller frame"; exit 1; }

# the report tool reads the same log
python3 -I "$root/tools/atl-stub-hits.py" "$work/log" >"$work/hits"
grep -q "^Fixture.empty	3	Fixture.empty$" "$work/hits" || { echo "FAIL: atl-stub-hits.py"; cat "$work/hits"; exit 1; }
echo "stub log test ok"
