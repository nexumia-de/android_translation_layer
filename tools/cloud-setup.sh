#!/bin/sh
# Install what building and testing ATL needs in a Claude Code cloud session
# (Ubuntu 24.04, x86_64, root), so that in this checkout
#
#   meson setup builddir && meson compile -C builddir && meson test -C builddir
#
# works without further settings (docs/dev-environment.md#cloud-sessions).
#
# Usage: tools/cloud-setup.sh
#
# Steps, the first three side by side; one that is up to date is skipped:
#   packages   Ubuntu packages, and meson from PyPI
#   libunwind  libunwind, Ubuntu's is too old for bionic_translation
#   wolfssl    wolfSSL with JNI, which Ubuntu's lacks
#   bionic     bionic_translation
#   opensles   libopensles-standalone
#   tools      tools/wl-pointer
#   art        art_standalone, the long one
#
# bionic_translation and art_standalone come from the checkouts next to this
# one (what is committed there), or else from the forks on GitHub (the commits
# pinned below).
#
# The cloud environment runs this for a new container and keeps the result for
# later sessions, but only if that ends within about five minutes. So a step
# is stopped LIMIT seconds after the start, though not in its first minute.
# ART takes longer than that; run the script again in the session to finish
# it. LIMIT is 240 by default, and 0 (none) in a session.
#
# The log of each step is in /var/log/atl-cloud-setup. Exits non-zero if one
# failed.
set -eu

ATL=$(cd "$(dirname "$0")/.." && pwd)
LOGS=/var/log/atl-cloud-setup
LIMIT=${LIMIT:-${CLAUDECODE:+0}}
LIMIT=${LIMIT:-240}

# for tools/phone-setup.sh, which has the steps bionic, opensles, tools and
# art. LIBDIR is meson's default on Ubuntu: an installed ATL looks for ART in
# its own.
export PREFIX=/usr/local LIBDIR=lib/x86_64-linux-gnu SRC=/usr/local/src
JOBS=$(nproc)
export JOBS
DONE=$SRC/.cloud-setup # what each step installed last

# Pinned versions. wolfSSL's is in the Flatpak manifest, and that of
# libopensles-standalone in tools/phone-setup.sh.
# meson: Ubuntu's 1.3 starts one javac per source file, more than 10 minutes
# for ATL instead of half a minute
MESON=1.13.1
LIBUNWIND=1.8.4
LIBUNWIND_SHA256=4a0e1ce7e945f6b484852aae2c9b34a74732c58f2f84eb074afe2a2ea6985e1b
# The forks at phosh, for a session without their checkouts. ART needs
# "liblog: build with compilers before GCC 15" for Ubuntu's GCC 13, and
# "libcore: add the covariant *Buffer methods" and the commit before it for
# the conformance tests Java9Test and BufferTest.
BIONIC_COMMIT=4f6d5e4808c96a3e2bd827e16a3130217a442dd3
ART_COMMIT=bf550ca43e35804c7f5639f70effacc09ed0a681

# The JDK that ATL is built with is the container's own (21).
packages="build-essential clang ninja-build pkg-config zip unzip autoconf automake libtool openjdk-8-jdk-headless
  libelf-dev libbsd-dev libgl-dev libegl-dev libgles-dev
  libexpat1-dev libicu-dev libcap-dev libpng-dev libselinux1-dev liblz4-dev libssl-dev
  valgrind liblzma-dev zlib1g-dev
  libsndfile1-dev libsdl2-dev
  libasound2-dev libgstreamer-plugins-base1.0-dev libavcodec-dev libavformat-dev libavutil-dev libswscale-dev libswresample-dev
  libfontconfig-dev libglib2.0-dev libgtk-4-dev libdrm-dev libgstreamer1.0-dev libsqlite3-dev libpsl-dev
  pipewire pipewire-bin gstreamer1.0-pipewire gstreamer1.0-plugins-base gstreamer1.0-plugins-good
  libadwaita-1-dev libgudev-1.0-dev libportal-dev libsecret-1-dev libopenxr-dev libvulkan-dev libebook1.2-dev
  libasm-java libgetopt-java
  wayland-protocols libwayland-dev libxkbcommon-dev libwebkitgtk-6.0-dev
  cage sway grim wlr-randr dbus-daemon"

# Values of the lines "$2 value" of module $1 in the Flatpak manifest, which
# pins the versions of the engine that CI builds.
manifest() {
	awk -v module="$1" -v key="$2" '
		$1 == "-" && $2 == "name:" { name = $3 }
		name == module && $1 == key { print $2 }
	' "$ATL/flatpak/de.nexumia.atl.BaseApp.yml"
}

# What step $1 installs. A step is up to date when this is unchanged.
version() {
	case $1 in
	packages) echo "meson $MESON $packages" && cksum <"$ATL/flatpak/xmvn5-resolve" ;;
	libunwind) echo "$LIBUNWIND" ;;
	bionic) echo "$BIONIC_COMMIT" ;;
	opensles) grep '^OPENSLES_COMMIT=' "$ATL/tools/phone-setup.sh" ;;
	tools) cksum <"$ATL/tools/wl-pointer/wl-pointer.c" ;;
	wolfssl) manifest wolfssl commit: && manifest wolfssl - ;;
	art) echo "$ART_COMMIT" ;;
	esac
}

step_packages() {
	export DEBIAN_FRONTEND=noninteractive
	apt="apt-get -q -o Acquire::Retries=5 -o DPkg::Lock::Timeout=120"
	# the first finishes an install that was interrupted; if one of these
	# fails, the install tells whether that matters
	dpkg --configure -a || true
	$apt update || true
	# shellcheck disable=SC2086
	$apt install -y --no-install-recommends $packages
	PIP_BREAK_SYSTEM_PACKAGES=1 pip install --root-user-action=ignore "meson==$MESON"
	# tools/jni_upcall_gen asks this for its Java libraries; without it, meson
	# needs -Ddownload_tool_deps=true and Maven Central
	sed -e 's|^dir=.*|dir=/usr/share/java|' -e 's|=java-getopt|=gnu-getopt|' \
		"$ATL/flatpak/xmvn5-resolve" >"$PREFIX/bin/xmvn5-resolve"
	chmod 755 "$PREFIX/bin/xmvn5-resolve"
}

step_libunwind() {
	dir=$SRC/libunwind-$LIBUNWIND
	rm -rf "$dir"
	mkdir -p "$SRC"
	curl -sSfL --retry 3 -o "$dir.tar.gz" \
		"https://github.com/libunwind/libunwind/releases/download/v$LIBUNWIND/libunwind-$LIBUNWIND.tar.gz"
	echo "$LIBUNWIND_SHA256  $dir.tar.gz" | sha256sum -c -
	tar -xzf "$dir.tar.gz" -C "$SRC"
	cd "$dir"
	./configure --prefix="$PREFIX" --disable-tests --disable-documentation --disable-static
	make -j "$JOBS"
	make install
	rm "$PREFIX/include/unwind.h" # would shadow GCC's, see phone-setup.sh
	rm -rf "$dir" "$dir.tar.gz"
}

step_bionic() {
	"$ATL/tools/phone-setup.sh" bionic
}

step_opensles() {
	CC=clang "$ATL/tools/phone-setup.sh" opensles # GCC 13 does not know -std=gnu23
}

step_tools() {
	"$ATL/tools/phone-setup.sh" tools
}

step_wolfssl() {
	dir=$SRC/wolfssl
	rm -rf "$dir"
	git init -q "$dir"
	cd "$dir"
	git fetch -q --depth 1 "$(manifest wolfssl url:)" "$(manifest wolfssl commit:)"
	git -c advice.detachedHead=false checkout FETCH_HEAD
	./autogen.sh
	# shellcheck disable=SC2046
	./configure --prefix="$PREFIX" --disable-static $(manifest wolfssl - | grep '^--')
	make -j "$JOBS"
	make install
	rm -rf "$dir" # 230 MB
}

step_art() {
	# A stopped build can leave half a list of dependencies (.P) without its
	# object file, which make cannot read.
	if [ -d "$SRC/art_standalone/out" ]; then
		find "$SRC/art_standalone/out" -name '*.P' | while read -r list; do
			[ -e "${list%.P}.o" ] || rm "$list"
		done
	fi
	# ART's large modules with -O1 -g1 instead of -O2 -ggdb3: three quarters of
	# the build time, a quarter of the disk space (see build/core/binary.mk)
	flags='HOST_CUSTOM_DEBUG_CFLAGS=-O1\ -g1'
	for module in libart libart-compiler libart-dex2oat libart-dexlayout libartbase libdexfile dex2oat libandroidfw; do
		flags="$flags DEBUG_MODULE_$module=1"
	done
	MAKEFLAGS=$flags "$ATL/tools/phone-setup.sh" art
}

# the agent's proxy settings for Java: JDK 8 does not know all options, and no
# step needs the network in Java
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS

BIONIC_URL=https://github.com/nexumia-de/bionic_translation.git
if [ -e "$ATL/../bionic_translation/.git" ]; then
	BIONIC_URL=$(cd "$ATL/../bionic_translation" && pwd)
	BIONIC_COMMIT=$(git -C "$BIONIC_URL" rev-parse HEAD)
fi
ART_URL=https://github.com/nexumia-de/art_standalone.git
if [ -e "$ATL/../art_standalone/.git" ]; then
	ART_URL=$(cd "$ATL/../art_standalone" && pwd)
	ART_COMMIT=$(git -C "$ART_URL" rev-parse HEAD)
fi
export BIONIC_URL BIONIC_COMMIT ART_URL ART_COMMIT

mkdir -p "$DONE" "$LOGS"

# run() starts the script again with the name of a step, so that set -e ends
# the step at its first error and timeout can stop it
if [ $# -gt 0 ]; then
	version=$(version "$1")
	("step_$1")
	echo "$version" >"$DONE/$1"
	exit
fi

# Run step $1 unless it is up to date, and print how that went.
run() {
	if [ -e "$DONE/$1" ] && [ "$(cat "$DONE/$1")" = "$(version "$1")" ]; then
		echo "up to date  $1"
		return
	fi
	if [ -e "$LOGS/failed" ]; then
		echo "not run     $1"
		return
	fi
	begin=$(date +%s)
	left=
	if [ "$LIMIT" -gt 0 ]; then
		left=$((start + LIMIT - begin))
		[ "$left" -ge 60 ] || left=60
	fi
	status=0
	${left:+timeout -k 10 "$left"} sh "$ATL/tools/cloud-setup.sh" "$1" >"$LOGS/$1.log" 2>&1 9>&- || status=$?
	seconds=$(($(date +%s) - begin))
	case $status in
	0) echo "ok          $1, $seconds s" ;;
	124 | 137) # timeout stopped or killed it
		echo "unfinished  $1, $seconds s: run tools/cloud-setup.sh again in the session"
		# expected of ART only; the steps after another one need it
		[ "$1" = art ] || touch "$LOGS/failed"
		;;
	*)
		# with several jobs the error is not at the end
		grep -anE '\b[Ee]rror:|\*\*\*' "$LOGS/$1.log" | tail -n 15 || true
		tail -n 10 "$LOGS/$1.log"
		echo "failed      $1, $seconds s: see $LOGS/$1.log"
		touch "$LOGS/failed"
		;;
	esac
}

exec 9>"$DONE/lock"
flock -n 9 || { echo "waiting for another run to end"; flock 9; }

start=$(date +%s)
rm -f "$LOGS/failed"
# one downloads while the others compile, with the compilers that the
# container comes with
run packages &
run libunwind &
run wolfssl &
wait
ldconfig
run bionic
run opensles
run tools
run art
ldconfig
echo "$(($(date +%s) - start)) s in total"
[ ! -e "$LOGS/failed" ]
