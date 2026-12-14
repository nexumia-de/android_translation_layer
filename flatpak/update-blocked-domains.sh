#!/bin/sh
# update-blocked-domains.sh [COMMIT]: pin the domain filter's block list (HaGeZi Multi LIGHT,
# docs/domain-filter.md) in de.nexumia.atl.BaseApp.yml to COMMIT of hagezi/dns-blocklists, by default
# the newest one on main. Updates the URLs and sha256 sums; the list reaches the phone with the engine.
set -eu
manifest=$(dirname "$0")/de.nexumia.atl.BaseApp.yml
repo=hagezi/dns-blocklists
commit=${1:-$(curl -sSf "https://api.github.com/repos/$repo/commits/main" | sed -n 's/^  "sha": "\([0-9a-f]\{40\}\)",$/\1/p' | head -n 1)}
case $commit in
*[!0-9a-f]* | "") echo "no commit" >&2; exit 1 ;;
esac
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
for file in wildcard/light-onlydomains.txt LICENSE; do
	curl -sSfL -o "$tmp/file" "https://raw.githubusercontent.com/$repo/$commit/$file"
	[ "$file" = LICENSE ] || [ "$(grep -vc '^#' "$tmp/file")" -gt 10000 ] || { echo "$file: too short" >&2; exit 1; }
	sum=$(sha256sum "$tmp/file" | cut -d ' ' -f 1)
	# the url line of this file and the sha256 line after it
	sed -i "\\|raw.githubusercontent.com/$repo/[0-9a-f]*/$file\$|{
s|/$repo/[0-9a-f]*/|/$repo/$commit/|
n
s|sha256: [0-9a-f]*|sha256: $sum|
}" "$manifest"
done
grep -n -A 1 "$repo/$commit" "$manifest"
echo "pinned $repo $commit"
