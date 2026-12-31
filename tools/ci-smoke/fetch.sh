#!/bin/sh
# Download the apps of apps.txt into DIR and check each against its pinned sha256.
# usage: tools/ci-smoke/fetch.sh DIR
set -eu
here=$(cd "$(dirname "$0")" && pwd)
dir=$1
mkdir -p "$dir"
grep -v '^#' "$here/apps.txt" | while read -r name file sha urls; do
	[ -n "$name" ] || continue
	# already there, e.g. from the CI cache
	if [ -f "$dir/$file" ] && [ "$(sha256sum "$dir/$file" | cut -d' ' -f1)" = "$sha" ]; then
		echo "$name: $file ok (not downloaded again)"
		continue
	fi
	for url in $urls; do
		curl -fsSL --retry 3 -o "$dir/$file" "$url" && break
		rm -f "$dir/$file"
	done
	[ -f "$dir/$file" ] || { echo "$name: no download from $urls" >&2; exit 1; }
	got=$(sha256sum "$dir/$file" | cut -d' ' -f1)
	[ "$got" = "$sha" ] || { echo "$name: sha256 is $got, pinned is $sha" >&2; exit 1; }
	echo "$name: $file ok"
done
