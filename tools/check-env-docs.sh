#!/bin/sh
# Fails when an ATL_* environment variable read in src/ is described neither
# in doc/Envs.md (upstream's) nor in docs/environment-variables.md (this
# fork's).
#
# Usage: tools/check-env-docs.sh
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
missing=0
for name in $(grep -rhoE 'getenv\("ATL_[A-Z0-9_]+"' "$root/src" | sed 's/.*"\(.*\)"/\1/' | sort -u); do
	if ! grep -qw "$name" "$root/doc/Envs.md" "$root/docs/environment-variables.md"; then
		echo "undocumented: $name"
		missing=1
	fi
done
exit $missing
