#!/bin/sh
# Builds the CameraX test app of the CI camera test with the same pinned Gradle as the smoke app. Needs JDK 17, an Android SDK
# (ANDROID_HOME) and network (Gradle's distribution, Google's Maven repository, Maven Central).
# usage: tests/camerax-app/build.sh OUTDIR
set -eu
GRADLE_VERSION=8.10.2
GRADLE_SHA256=31c55713e40233a8303827ceb42ca48a47267a0ad4bab9177123121e71524c26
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
