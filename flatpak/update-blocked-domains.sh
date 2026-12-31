#!/bin/sh
# update-blocked-domains.sh: fetch the newest block list of the domain filter (HaGeZi Multi LIGHT,
# docs/domain-filter.md) into flatpak/blocked-domains/. The list is kept in this repository: HaGeZi's
# GitHub account has disappeared more than once, and the mirrors keep no old versions, so a URL
# pinned in the manifest breaks every engine build. Both of HaGeZi's own mirrors must serve the
# same file. The list reaches the phone with the engine.
set -eu
dir=$(dirname "$0")/blocked-domains
file=dns-blocklists/wildcard/light-onlydomains.txt
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
curl -sSfL -o "$tmp/gitlab" "https://gitlab.com/hagezi/mirror/-/raw/main/$file"
curl -sSfL -o "$tmp/codeberg" "https://codeberg.org/hagezi/mirror2/raw/branch/main/$file"
cmp "$tmp/gitlab" "$tmp/codeberg" || { echo "the mirrors differ, try again later" >&2; exit 1; }
[ "$(grep -vc '^#' "$tmp/gitlab")" -gt 10000 ] || { echo "too short" >&2; exit 1; }
! grep -v '^#' "$tmp/gitlab" | grep -q -v -E '^[A-Za-z0-9._-]*$' || { echo "not a list of names" >&2; exit 1; }
gzip -9 -n -c "$tmp/gitlab" >"$dir/light-onlydomains.txt.gz"
sed -n 's/^# \(Version: .*\)/\1/p' "$tmp/gitlab"
