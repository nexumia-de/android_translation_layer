#!/bin/sh
# Builds atl-gms-maps.apk: microG's Google Maps implementation on MapLibre
# (play-services-maps-core-mapbox, Apache-2.0), unmodified, at a pinned
# commit, wrapped in an APK with OpenFreeMap's Liberty style in place of
# microG's (no API keys: microG's MAPBOX_KEY and STADIA_KEY stay empty).
# Needs JDK 17 and an Android SDK (ANDROID_HOME). usage: build.sh OUTDIR
set -eu
MICROG_REPO=https://github.com/microg/GmsCore.git
MICROG_COMMIT=f686900c68aa84d1605b52304f6615f3593c6f50
here=$(cd "$(dirname "$0")" && pwd)
out=$(mkdir -p "$1" && cd "$1" && pwd)
work=${WORK:-$here/work}
rm -rf "$work"; mkdir -p "$work"; cd "$work"
git init -q gmscore; cd gmscore
git fetch -q --depth 1 "$MICROG_REPO" "$MICROG_COMMIT"; git checkout -q FETCH_HEAD
unset MAPBOX_VECTOR_TILES_KEY STADIA_API_KEY
mkdir -p atl-gms-maps; cp -r "$here/build.gradle" "$here/src" atl-gms-maps/
printf "\ninclude ':atl-gms-maps'\n" >> settings.gradle
GRADLE_MICROG_VERSION_WITHOUT_GIT=1 ./gradlew --no-daemon --console=plain :atl-gms-maps:assembleDebug
apk=$(find atl-gms-maps/build/outputs/apk -name '*.apk' | head -1)
[ -n "$apk" ] || { echo "no APK built" >&2; exit 1; }
cp "$apk" "$out/atl-gms-maps.apk"
cp LICENSE "$out/LICENSE.microG"
echo "$MICROG_COMMIT" > "$out/MICROG_COMMIT"
ls -l "$out"
