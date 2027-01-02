#!/bin/sh
# Builds the CameraX test app of the CI camera test with a pinned Gradle. Needs JDK 17, an Android SDK
# (ANDROID_HOME) and network (Gradle's distribution, Google's Maven repository, Maven Central).
# usage: tests/camerax-app/build.sh OUTDIR
set -eu
GRADLE_VERSION=8.11.1
GRADLE_SHA256=f397b287023acdba1e9f6fc5ea72d22dd63669d59ed4a289a29b1a76eee151c6
here=$(cd "$(dirname "$0")" && pwd)
out=$(mkdir -p "$1" && cd "$1" && pwd)
work=${WORK:-$here/work}
mkdir -p "$work"
if [ ! -x "$work/gradle-$GRADLE_VERSION/bin/gradle" ]; then
	curl -fsSL --retry 3 -o "$work/gradle.zip" "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
	echo "$GRADLE_SHA256  $work/gradle.zip" | sha256sum -c -
	unzip -q -o "$work/gradle.zip" -d "$work"
fi
cd "$here"
"$work/gradle-$GRADLE_VERSION/bin/gradle" --no-daemon --console=plain --project-cache-dir "$work/gradle-cache" assembleDebug
cp build/outputs/apk/debug/*.apk "$out/atl-camerax-app.apk"
ls -l "$out"
