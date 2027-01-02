---
type: Playbook
title: Development environment
description: The owner's Phosh phone as build and test device - separate user, build into ~/.local, headless test display - and cloud sessions, which build ATL and run its tests on x86_64; required hosts.
tags: [development, phone, cloud, testing, network]
generated: { by: claude-code/2.1.358, at: 2027-01-01T11:10:00Z }
sources:
  - id: cloud-environments
    resource: https://code.claude.com/docs/en/cloud-environments.md
    title: Claude Code documentation, cloud environments (setup scripts and environment caching)
---

# Why the phone

ATL runs the app's ARM64 native libraries directly, so testing an app
that has some needs an aarch64 machine. The phone is real hardware with
the real Phosh. A [cloud session](#cloud-sessions) has an x86_64
container: it builds ATL, runs `meson test` and starts APKs without
native libraries, but could run ARM64 ones only in qemu-user, 5-20 times
slower and without a GPU.

# Rules on the phone

The phone is the owner's daily driver.

- The agent runs as the user `claude`, which is in neither `wheel` nor
  `sudo`. The owner's home directory is `chmod 700`.
- The owner installs system packages; the agent asks with the exact
  command.
- ATL and its dependencies are built and installed into `~/.local` of
  the `claude` user.
- Apps are tested in a headless Wayland compositor started by the
  `claude` user, not in the owner's Phosh session.
- Long builds keep all cores busy: announce them so the phone is on its
  charger. Automatic suspend must be off while the agent works.
- The owner allows tests on the phone's own hardware (2026-11-08), within
  what the `claude` user can reach without root; see
  [tests with the owner](#tests-with-the-owner-on-the-real-screen) for
  what it cannot reach.

# Running the agent

```sh
sudo su - claude              # doas on postmarketOS
tmux new -s claude
cd ~/work/android_translation_layer && claude remote-control
```

Close the terminal window; the session keeps running and shows up in
the Claude Code app. Back in with `tmux attach -t claude`.

Checkouts in `~/work`: this fork and, next to it, `phosh-toolkit`
(`AGENTS.md` imports `../phosh-toolkit/AGENTS.md`):

```sh
git clone https://github.com/nexumia-de/android_translation_layer
git clone https://github.com/nexumia-de/phosh-toolkit
```

# Agent on a laptop over SSH

For measurements the agent runs on the owner's laptop and reaches the
phone over SSH (since 2026-11-08). An agent running on the phone would
distort what it measures: Claude Code itself holds a few hundred MB,
its tool calls wake the CPU every few seconds, and the memory cage
(`agents.slice`) pushes other processes into swap. On the laptop only
the app under test and the measuring scripts run on the phone.

The SSH configuration on the laptop (`~/.ssh/config`) has one host
alias; the address and the key stay on the laptop, never in this
repository:

```
Host phone
    User claude
    IdentityFile ~/.ssh/<key>
    IdentitiesOnly yes
    BatchMode yes
    ControlMaster auto
    ControlPath ~/.ssh/cm-%r@%h:%p
    ControlPersist 10m
```

`ControlMaster` keeps one connection open, so the many short commands
of a session do not each pay a key exchange. The phone has to be
reachable: over USB networking (postmarketOS brings up `usb0` when the
cable is plugged in, which is also the stable choice for long runs) or
over the LAN by its host name; a `Match host phone exec` block can pick
the one that answers. Key login as `claude` needs the laptop's public
key in `/home/claude/.ssh/authorized_keys` (mode 700/600), which the
owner creates once with root, since `claude` cannot log in with a
password.

Commands run as `ssh phone '<command>'`; builds and runs need ATL's
environment first, so a build is

```sh
ssh phone 'cd ~/work/android_translation_layer && git pull --ff-only && flock /tmp/atl-heavy.lock tools/phone-setup.sh atl'
```

and a measurement is `ssh phone 'cd ~/work/android_translation_layer && tools/perf-run.sh ... -- <apk>'`
(see [performance](performance.md)). Long runs start on the phone with
`systemd-run --user` (see below) and write into `~/work/perf-runs/`, so
a dropped connection does not end them; results come back with `scp`. The phone
checkout is `~/work/android_translation_layer` on `phosh`; the agent
commits on the laptop and pulls on the phone, or copies single scripts
with `scp` while they are being developed. Logging in as `claude`
starts its systemd user session (dbus-broker, gnome-keyring, gvfs,
pipewire-pulse, mmsd-tng, vvmd, cellbroadcastd). Those daemons belong
to the login, not to the app, and are left out of the measurements.

**Jobs that must outlive the SSH connection** run as user units:
`systemd-run --user --unit=NAME --collect sh -c '...'`. logind on the
phone has `KillUserProcesses=yes`: when an SSH connection ends, the
login's session scope is killed with every process in it, including
jobs started with `nohup setsid` or inside `tmux` (they stay in the
scope). That ended the baseline series at 16:28 on 2026-11-08 (journal:
sshd "Read error ... Operation timed out" at 16:31:01, then the user
manager exited). The owner enabled linger for `claude` the same day
(`loginctl show-user claude -p Linger` is `yes`), which keeps the user
manager (`user@1000.service`) and its units running without a login;
it does not protect the session scope.

# The phone

Recorded by the first session on the phone, 2026-10-28:

| Property | Value |
|---|---|
| Device | Fairphone (Gen. 6), devicetree `fairphone,fp6` |
| SoC, GPU | Qualcomm `qcom,milos`, 8 cores, aarch64; Adreno 810 with Mesa 26.2.5 (freedreno) |
| Memory | 7.1 GiB RAM, 10.7 GiB swap; about 1-2 GiB free next to the owner's session |
| Distribution | Nura edge (`ID=nura`, `ID_LIKE=alpine`), based on postmarketOS edge |
| Kernel | `7.2.0-postmarketos-qcom-milos` |
| Shell | phosh `99990.58.0-r0` (0.58.0), phoc 0.58.0, wlroots 0.20.2, libadwaita 1.10.0 |
| apk repositories | postmarketOS main and systemd, Alpine edge main, community and testing, a Fairphone 6 repository (`forgejo.catcrafts.net`) |
| Sandboxing (2026-10-29) | unprivileged user namespaces work (`unshare -U`, `bwrap` 0.13.1 without setuid); LSMs `capability,bpf` only, no Landlock, AppArmor or SELinux; seccomp available |
| Flatpak (2026-10-29) | Flatpak 1.18.4, system remote `flathub` with `org.gnome.Platform` 49 and 50; xdg-desktop-portal 1.22.1 with the phosh, gtk and wlr backends; PipeWire 1.6.9, WirePlumber 0.5.18, xdg-dbus-proxy 0.1.9, feedbackd 0.8.10, iio-sensor-proxy 3.9 |

The `claude` user has uid 1000 and only its own group. It is not in
`video` or `render`, but `/dev/dri/renderD128` is mode `0666`, so the
GPU is usable for rendering. `XDG_RUNTIME_DIR=/run/user/1000` exists.
The shell is busybox `ash`: scripts stay POSIX `sh`, and busybox tools
lack some GNU options (`readlink -e`, `ps -u`).

Alpine testing packages ATL and its dependencies
(`android-translation-layer`, `art_standalone`, `bionic_translation`,
`libopensles-standalone`). They are not used: ATL and its dependencies
are built from source into `~/.local`, so fixes can be tested.

# System packages

Installed by the owner on 2026-10-28 (`openjdk17-jdk` was added later,
see below); `tools/phone-setup.sh check`
lists any that are missing:

```sh
apk add build-base meson samurai bash zip python3 java-common java-cacerts openjdk8-jdk openjdk17-jdk maven \
  elfutils-dev libbsd-dev libucontext-dev mesa-dev \
  bsd-compat-headers expat-dev icu-dev libcap-dev libpng-dev libselinux-dev lz4-dev openssl-dev \
  valgrind-dev wolfssl-jni-dev xz-dev zlib-dev vixl-dev \
  libsndfile-dev sdl2-compat-dev \
  alsa-lib-dev ffmpeg-dev fontconfig-dev glib-dev gtk4.0-dev gtk4-layer-shell-dev libdrm-dev \
  libadwaita-dev libgudev-dev libportal-dev libsecret-dev openxr-dev vulkan-loader-dev wayland-protocols webkit2gtk-6.0-dev \
  cage grim wlr-randr
```

The list follows the `makedepends` of Alpine's APKBUILDs for the four
packages, with four differences:

- **No `libunwind-dev`.** It conflicts with `llvm-libunwind`, which
  `libc++` needs, and `libc++` is needed by `imsd` (VoLTE calls) and
  `fingerprintd`. Only `bionic_translation` needs it (`pkg-config
  libunwind >= 1.8.0`); art_standalone builds its own libunwind fork.
  The runtime package `libunwind` is installed, so
  `tools/phone-setup.sh libunwind` downloads `libunwind-dev` of the same
  version as the `claude` user (`apk fetch`), unpacks it into
  `~/.local/opt/libunwind-dev`, points its `.pc` files there and its
  `.so` links at `/usr/lib`. It leaves out the package's `unwind.h`:
  with `-I` it would shadow GCC's own `unwind.h`, which wins over
  `/usr/include` in a system-wide install. Its `-lucontext` needs
  `libucontext-dev`.
- **`sdl2-compat-dev` instead of `sdl2-dev`.** The phone has
  `sdl2-compat` installed, and `sdl2-dev` would pull the conflicting
  `sdl2`.
- **`maven` in addition.** ATL's `tools/jni_upcall_gen` (newer than
  Alpine's ATL package) needs the Java libraries asm, asm-tree and
  java-getopt. Alpine has no `xmvn5-resolve`, so ATL is configured with
  `-Ddownload_tool_deps=true` and `mvn` downloads them from Maven
  Central.

- **`openjdk17-jdk` in addition.** `tools/jni_upcall_gen` uses
  `Path.of` (Java 11) and `Files.mismatch` (Java 12) and does not
  compile with JDK 8. Upstream's nightly packages
  (`android_translation_layer/aports`, branch `atl-nightlies-atl`)
  build ATL with `openjdk17-jdk`; the Java sources still target 1.8
  (`-source 1.8 -target 1.8`). art_standalone is built with JDK 8 like
  Alpine's package. `tools/phone-setup.sh` sets `JAVA_HOME` and `PATH`
  per step, so the system's default JVM does not matter: installing
  `openjdk17-jdk` moved `/usr/lib/jvm/default-jvm` from JDK 8 to
  `java-17-openjdk`.

# Building into ~/.local

```sh
tools/phone-setup.sh            # check, libunwind, bionic, art, opensles, atl, tools
tools/phone-setup.sh atl        # only rebuild ATL from this checkout
```

The script clones the dependencies into `~/work/deps` at pinned commits
(variables at its top) and installs everything into `~/.local`
(`PREFIX`). It runs `make` and `meson compile` with 4 jobs (`JOBS`):
with 8 jobs the build would compete with the owner's session for the
little free memory.

| Step | What | Time on the phone |
|---|---|---|
| `bionic` | `meson setup --prefix ~/.local --libdir lib`, compile, install | 6 s |
| `art` | `make ____PREFIX=~/.local ____LIBDIR=lib`, then `make ... install` | 18 min |
| `opensles` | meson as for `bionic` | 19 s |
| `atl` | meson as for `bionic`, with `-Ddownload_tool_deps=true` | 1 min (rebuild after a Java change: 47 s) |
| `tools` | `wayland-scanner` and `cc` for `tools/wl-pointer` | 1 s |

Details that are not obvious:

- art_standalone's AOSP makefiles have no pkg-config support; they link
  `-ldl_bio` and rely on the compiler's default search paths. The script
  exports `LIBRARY_PATH` and `CPATH` for `~/.local`.
- bionic_translation reads its configuration from
  `$XDG_DATA_DIRS/bionic_translation/cfg.d`, so `~/.local/share` must be
  in `XDG_DATA_DIRS` at runtime.
- The script's ART is upstream's. The conformance tests `Java9Test`,
  `BufferTest` and `AppUpdateTest#testEmptySslParameters` need the fork's:
  run the step `art` with
  `ART_URL=https://github.com/nexumia-de/art_standalone.git` and the
  `ART_COMMIT` of `tools/cloud-setup.sh`.
- ATL built against an ART with the `Buffer` methods of 2027-01-01 does not
  start on an older ART, because `javac` links ATL's own calls to them
  (`NoSuchMethodError: No virtual method position(I)Ljava/nio/ByteBuffer;`).
  An older ATL runs on a newer ART. `ninja` does not notice another ART:
  after changing it, run `meson setup --wipe builddir`.

# Running ATL from ~/.local

```sh
eval "$(tools/phone-setup.sh env)"
android-translation-layer path/to/app.apk [-l activity/Class]
```

`env` sets `PATH`, `LD_LIBRARY_PATH` (for `libdl_bio` and the other
bionic_translation libraries in `~/.local/lib`), `XDG_DATA_DIRS` and the
build variables. Without `-l`, ATL starts the APK's main activity.

- The launcher's `RUNPATH` covers only `~/.local/lib/art` and ATL's
  `natives` directory, not `~/.local/lib`. Without `LD_LIBRARY_PATH` it
  fails with `Error loading shared library libdl_bio.so.0`; check with
  `ldd ~/.local/bin/android-translation-layer`.
- ATL takes `api-impl.jar`, `framework-res.apk` and its natives from
  the prefix libart.so is in (`main.c`, `find_jar_or_die`), not from
  its own. An ATL built into another prefix (`~/.atl-<topic>`, for an
  agent working next to others) with art in `~/.local` therefore runs
  the `~/.local` copy of the Java code. Run it from its build
  directory instead: `cd builddir && RUN_FROM_BUILDDIR=1
  LD_LIBRARY_PATH=~/.local/lib/art:$LD_LIBRARY_PATH
  ./android-translation-layer ...`.
- App data goes to `~/.local/share/android_translation_layer/<apk
  name>_/`, the dex2oat cache to `~/.cache/art/`.
- ATL opens the phone's vibrator (`/dev/input/event4`); as `claude` this
  fails with "Permission denied", which is harmles## Alpine's ATL packages

The owner had installed Alpine's `android-translation-layer` on
2026-10-23, which pulled `art_standalone`, `bionic_translation` and
`libopensles-standalone` into `/usr`. They hid the missing
`LD_LIBRARY_PATH` above (the launcher found `/usr/lib/libdl_bio.so.0`),
and bionic_translation reads `bionic_translation/cfg.d` from every
`XDG_DATA_DIRS` entry, so both copies were in play. The owner removed
them on 2026-10-28 (`apk del android-translation-layer`); the Blokish
smoke test gave the same screenshot afterwards. Do not install them
again next to the `~/.local` build.

`.

# Headless test display

Apps run in an own [cage](https://github.com/cage-kiosk/cage) instance
with the wlroots headless backend, never in the owner's Phosh session:

```sh
eval "$(tools/phone-setup.sh env)"
tools/headless-shot.sh -o shot.png -l app.log -- android-translation-layer app.apk
```

`tools/headless-shot.sh` (options in its header):

1. creates a temporary `XDG_RUNTIME_DIR`, so the Wayland socket and
   the session bus cannot collide with the owner's session;
2. starts `WLR_BACKENDS=headless cage` with a placeholder client that
   reports the socket name and keeps cage running;
3. sets the output to 720×1440 at scale 2 with `wlr-randr` (360×720
   logical, the Phosh target size); cage shows the app maximized like
   Phosh;
4. starts the app with `dbus-run-session`, waits (`-d`, default 15 s;
   GTK's first start on the phone took more than 5 s, and a screenshot
   taken earlier is black), and takes the screenshot with `grim`
   (wlr-screencopy);
5. before that runs the `-x` steps in order, with helpers `tap X Y`,
   `swipe X1 Y1 X2 Y2 [MS]` and `shot FILE` (see below), waiting `-w`
   seconds after each;
6. stops the placeholder client (cage exits with it) and the app
   (`dbus-run-session` then ends the bus), and unmounts the FUSE
   mounts gvfs and the document portal leave in the runtime directory.

With `-c sway` the script starts sway instead of cage, with the mode in
sway's configuration and the app's window without borders. CI uses it
([App smoke test in CI](ci-smoke-test.md)): cage 0.1.5 of Ubuntu 24.04
aborts when the output's mode is set.

## Input

cage supports the wlroots virtual pointer and keyboard protocols.
`tools/wl-pointer` (built by `tools/phone-setup.sh tools` into
`~/.local/bin`) clicks and drags through one virtual pointer, in
logical pixels with absolute positions:

```sh
tools/headless-shot.sh -d 45 -w 3 -x 'tap 320 695' -x 'shot page2.png' -- android-translation-layer app.apk
# inside a step, for a long press with a screenshot while holding:
#   -x 'wl-pointer -s 360x720 move 180 380 down wait 9000 up & sleep 4; shot hold.png; wait'
```

ATL turns the pointer into single-finger touch events, so taps, long
presses and swipes work. There is no virtual touch protocol, so
gestures with several fingers cannot be tested headless.

`wlrctl` (installed on 2026-10-28) does not work for clicks: every call
creates its own virtual pointer and destroys it on exit, so the seat
loses and regains its pointer capability. GTK then binds a new
`wl_pointer` that never got an enter event and drops the click; in GNOME
Calculator, `wlrctl pointer move` plus `wlrctl pointer click` typed
nothing, `wl-pointer tap` typed the digits. `wl-pointer` keeps one
device for all its commands and waits 300 ms after creating it until
clients have bound it.

`wlrctl keyboard type` reaches GTK dialogs (gnome-keyring's prompt got
the text), but on 2026-10-28 text typed into DB Navigator's station
field did not arrive; keyboard input into ATL apps is unverified
headless. The first tap after a new window often only focuses it; tap
twice when a tap seems lost.

`wl-pointer key NAME ...` (one virtual keyboard, xkb keysym names, e.g.
`key Shift+b key e key r`) types into a page in a WebView since 2026-12-09
(#298; before, GTK's focus was never in the `WebKitWebView`): Doctolib's
search field got "dentist" and "Berlin".

To test a form anyway, preload `tools/atl-fill-text.c`: it fills every
`EditText` shortly after it is created, through GTK's own setter, so the
app's text listeners run as with typing. It found the Duolingo sign-in
abort that an empty form hides, because SIGN IN stays disabled.

ATL logs contain NUL bytes, so `grep` can take them for binary and print
nothing. Search `tr -d '\000' < r.log` instead.

## Keyring

Apps using the Android keystore (Tink, androidx.security) make ATL
store keys through the Secret Service. In the test display's own
session bus gnome-keyring then asks for a password for a new "Default
keyring", and that prompt did not take typed text. Create an
unencrypted default keyring in the test's `XDG_DATA_HOME` first, then no
prompt appears. D-Bus starts gnome-keyring with the session's environment,
so set `XDG_DATA_HOME` for the whole session (`env XDG_DATA_HOME=...
dbus-run-session -- phoc ...`), not only for the app:

```sh
mkdir -p "$XDG_DATA_HOME/keyrings" && cd "$XDG_DATA_HOME/keyrings"
printf 'Default_keyring' > default
printf '[keyring]\ndisplay-name=Default keyring\nctime=0\nmtime=0\nlock-on-idle=false\nlock-after=false\n' > Default_keyring.keyring
chmod 600 default Default_keyring.keyring
```

Runs need the environment from `tools/phone-setup.sh env`
(`LD_LIBRARY_PATH`): the phone has Alpine's `bionic_translation` in
`/usr/lib` again (a dependency of `android-translation-layer@nexumia`),
and without it ATL loads that copy instead of the `~/.local` build.

cage renders on the GPU through the render node (wlroots GLES2
renderer, Adreno 810); `WLR_RENDERER=pixman` switches to software
rendering. Verified with GNOME Calculator: it filled the 360×720
screen.

## Headless phoc

cage shows windows as they are, but the phone runs phoc, which in its
phone mode maximizes every toplevel and does not draw what is below a
maximized window. Bugs with dialogs or other extra windows (e.g. a
transparent window showing the accent colour) only show under phoc,
which also runs headless (`/usr/sbin/phoc`, 2026-10-29):

```sh
cat > phoc.ini <<EOF
[output:HEADLESS-1]
mode=720x1440
scale=2
EOF
R=$(mktemp -d)
env XDG_RUNTIME_DIR=$R WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 WLR_RENDERER=pixman \
  dbus-run-session -- phoc -C phoc.ini -E ./steps.sh
```

WebKit needs a short `XDG_RUNTIME_DIR` (its bus proxy socket must fit
into a Unix socket path, or the app aborts): use `mktemp -d -p
/run/user/1000`, not the scratchpad. With `WLR_RENDERER=pixman` a
WebView stays dark unless the app runs with
`WEBKIT_DISABLE_COMPOSITING_MODE=1 WEBKIT_DISABLE_DMABUF_RENDERER=1`.

`steps.sh` starts the app in the background, then uses `grim FILE` and
`wl-pointer -s 360x720 tap X Y` like `headless-shot.sh`'s steps. The
window has a title bar of about 46 logical px. For the owner's look set
`gsettings set org.gnome.desktop.interface accent-color green` and
`color-scheme prefer-dark` for `claude` (settings reach the app through
the portal).

## Inspecting a running app

* **A page in a WebView.** With `WEBKIT_INSPECTOR_HTTP_SERVER=127.0.0.1:9333`
  in the app's environment (`flatpak run --env=...`), WebKit lists its pages
  on `http://127.0.0.1:9333/` and serves the inspector protocol on
  `ws://127.0.0.1:9333/socket/<connection>/<target>/WebPage`. A page is
  reached through `Target.sendMessageToTarget` with the `page-...` target
  id from the first `Target.targetCreated` event; `Runtime.evaluate` then
  reads anything the page sees (`navigator.language`, `innerWidth`,
  `devicePixelRatio`, `navigator.onLine`, `document.activeElement`,
  `document.hasFocus()`) or finds an element's position for a tap. A
  stdlib-only Python client is about 70 lines (no `websocket` module on
  the phone).
* **Java.** `JDWP_LISTEN=<port>` starts the VM suspended until `jdb
  -attach 127.0.0.1:<port>` connects. jdb's `monitor` commands race with
  `monitor cont` ("Thread has been resumed"); drive jdb from a script that
  waits for `Breakpoint hit`, sends `where`, `print`, `eval`, then `cont`.
  `eval` calls methods, natives too: `this.native_measure(this.widget, 0, 0)`
  followed by `getMeasuredWidth()` gives a GTK label's natural width, which
  showed that a label was drawn at another size than its text was measured
  (Doctolib's tab labels). A breakpoint suspends all threads for about a
  second per command, which changes timing (races at start look different).

## Which app methods ran

When an app hangs with all threads idle and neither the static list nor the
stub log of [bringing up an app](app-bring-up.md) explains it, ART's method
tracing shows how far it got. With streaming output every method's name is written into the
trace the first time it runs, so `strings` is enough to read it:

```sh
android-translation-layer -X -Xmethod-trace -X -Xmethod-trace-stream \
  -X -Xmethod-trace-file:$PWD/trace.bin app.apk
strings -n 6 trace.bin | grep -P '\tSomeClass\t'
```

The app runs much slower and the file grows by about 10 MB a second.
Obfuscated class names come from disassembling the APK's `classes*.dex`
with art_standalone's `dexdump2` (`make dexdump2` in art_standalone; it
needs `#include <algorithm>` in `art/dexdump/dexdump.cc` and
`LD_LIBRARY_PATH=out/host/linux-x86/lib64`). `Thread.getAllStackTraces()`
from a temporary hook shows where threads wait; SIGQUIT gives no dump and
there is no JDWP agent.

# Cloud sessions

A Claude Code cloud session runs as root in a container with Ubuntu
24.04 (x86_64, 4 cores, 15 GB RAM). When the cloud environment "ATL"
makes a new container, its setup script starts `tools/cloud-setup.sh`.
That installs what building and testing ATL needs: Ubuntu packages (GTK
4.14, libadwaita 1.5, WebKitGTK 2.52, cage, sway, JDK 8 for ART), and
into `/usr/local` meson, libunwind, wolfSSL with JNI,
bionic_translation, libopensles-standalone, `wl-pointer` and ART. Finish
it in the session before the first build:

```sh
tools/cloud-setup.sh
```

After that the checkout builds and tests without further settings:

```sh
meson setup builddir
meson compile -C builddir
meson test -C builddir
```

**Why it runs twice.** The environment keeps what its setup script
installed for later sessions, but only if the script ends within about
five minutes; a longer one runs again for every session and can keep it
from starting.[^cloud-environments] ART alone takes longer. So when the
environment runs the script, every step is stopped 240 seconds after the
start (`LIMIT`, but no step in its first minute) and reported as
`unfinished`. That is normal for ART. For another step it means that a
download hangs or is very slow; the steps after it are then `not run`, and
the run in the session catches up. In a session there is no limit, and
what is up to date is skipped. Measured on 2027-01-01 in a new container:

| Step | Time |
|---|---|
| Ubuntu packages, libunwind and wolfSSL, side by side | 48 s |
| bionic_translation, libopensles-standalone, `wl-pointer` | 7 s |
| ART until the limit | 185 s |
| ART, the rest, in the session | 154 s |
| `meson setup`, `meson compile`, `meson test` | 3 s, 27 s, 15 s |

**Logs.** `/var/log/atl-cloud-setup.log` has one line per step of the
environment's run, `/var/log/atl-cloud-setup/<step>.log` the output of
the last run of each step.

**Changes in the dependencies.** bionic_translation and art_standalone
are built from the checkouts next to this one. The script takes what is
committed there: commit, run it again, and only the changed files are
compiled (one C or C++ file of ART: 10 s; a change in libcore: 2 minutes).
After a change in libcore, `meson setup --wipe builddir` makes ATL build
against it. ART's large modules are built with `-O1 -g1` to save time, so
do not measure speed here.

Without these checkouts the script builds the forks at the commits pinned
at its top, next to the other versions. ART's pin must contain
[art_standalone#23](https://github.com/nexumia-de/art_standalone/pull/23),
without which ART does not compile with Ubuntu's GCC 13
(`fake_log_device.c: unknown type name 'bool'`), and the Java 9 methods
of libcore, without which the conformance tests `Java9Test` and
`BufferTest` fail.

## Tests in the container

The `camera` suite ([camera](camera.md#tests)) runs against virtual
PipeWire cameras that it starts itself and passes in the container; it is
skipped where cage, PipeWire or GStreamer's PipeWire plugin is missing.

State of 2027-01-01: 8 of the 9 meson tests pass. `conformance` fails,
with 199 of its 202 tests passed:

| Failing test | Cause |
|---|---|
| `AppUpdateTest#testEmptySslParameters` | The container's kernel has no IPv6 (`ipv6.disable=1`), and Android's Java library opens every socket as an IPv6 one (`EAFNOSUPPORT`) |
| `SaveLayerTest#testDstInLayerMasksContent` | Ubuntu has GTK 4.14; ATL combines layers with a function of GTK 4.22 |
| `LocaleTest#testResourcesFollowLocale` | Not the container: ATL's `framework-res.apk` has no German strings, so the test fails everywhere |

An APK without native libraries can be started (tried with a small one:
text, a button, a tap), in sway because Ubuntu's cage cannot set the size
([above](#headless-test-display)). Keep the default wait of 15 seconds
for an app's first start; a tap after 4 came too early:

```sh
meson install -C builddir && ldconfig
tools/headless-shot.sh -c sway -o shot.png -l app.log -- android-translation-layer app.apk
```

What the container cannot test:

- apps with ARM64 native libraries;
- network access from an app's Java code (no IPv6, see above);
- what needs a GPU;
- `android_atl_ATLKeyboardDialog.c`, which is not even compiled: Ubuntu
  24.04 has no `gtk4-layer-shell`.

Ubuntu's GTK 4.14 and libadwaita 1.5 are older than those of the engine
Flatpak. ATL builds with them, but looks different in places, so compare
pictures with the engine's:

- a `SurfaceView` with a translucent format shows the window's content
  behind it instead of black
  (`gtk_graphics_offload_set_black_background()`, GTK 4.16);
- layers and rectangles with a transfer mode (`PorterDuffXfermode`) other
  than `SRC_OVER` are left out, and bitmaps with `CLEAR` or `DST_OUT` are
  not drawn (GTK 4.22,
  the failing test above);
- in the launcher, button rows are plain rows with the title at the start,
  and the spinner is GTK's (`adw_compat.h`, libadwaita 1.6).

# App Flatpaks

For the [hardening roadmap](hardening-roadmap.md) apps run as their own
Flatpaks in the `claude` user's own installation (`flatpak --user`, no
root):

- `flathub` is added as a user remote. Installed for `claude`: the GNOME
  50 SDK and `org.freedesktop.Sdk.Extension.openjdk17//25.08` to build
  the engine, and upstream's `io.gitlab.android_translation_layer.BaseApp`
  pinned to commit `86e04253` (2026-09-13, the last one on GNOME 50;
  newer ones need GNOME 51, a 416 MB download), masked with `flatpak
  mask --user`. A plain `flatpak update --user` still installs GNOME 51
  next to it (2026-11-04); update single refs instead.
- `flatpak/de.nexumia.atl.BaseApp.yml` builds the engine from this
  checkout and the dependency forks with `flatpak-builder` (system
  package `flatpak-builder`). Keep the state and build directories on
  disk: `/tmp` is a 3.6 GiB tmpfs in RAM, and art_standalone filled it
  (`No space left on device` while linking dex2oat):

  ```sh
  C=~/.cache/atl-flatpak
  flatpak-builder --user --jobs=4 --disable-rofiles-fuse --force-clean \
    --state-dir=$C/state --repo=~/.local/share/android_translation_layer/flatpak-repo \
    $C/build flatpak/de.nexumia.atl.BaseApp.yml
  ```
- The engine CI publishes it to the owner's repository. To use that
  build instead of a local one (the local one is in the remote
  `atl-local` on the same branch `master`):

  ```sh
  flatpak remote-add --user --if-not-exists nexumia https://flatpak.nexumia.de/nexumia.flatpakrepo
  flatpak uninstall --user -y de.nexumia.atl.BaseApp
  flatpak install --user -y nexumia de.nexumia.atl.BaseApp
  ```

  Generated apps copy the engine. `flatpak/update-apps.sh` moves them
  to the installed engine: it replaces the engine part of each app from
  `atl-local` and keeps the app's own files (`share/atl/`, `bin/atl-app`,
  launcher, icon, D-Bus service) and metadata, so permissions and
  overrides stay; `share/atl/engine` records the base app commit an app
  was built from. `-n` lists the apps that are behind, `-f` rebuilds all.
  `make-app.sh` installs two user units through `update-apps.sh -i`:
  `atl-update-apps.path` watches the base app's deployment directory
  (Flatpak replaces its `active` link on every update, however the
  update was started) and `atl-update-apps.service` runs the script then
  and at login. The apps it moved, and every app `make-app.sh` installs,
  are queued for `flatpak/compile-apps.sh` (units
  `atl-compile-apps.service` and `.timer`, written by `compile-apps.sh
  -i` or on the first `-q`), which compiles them in the background with
  `atl-app --compile-only`
  ([performance](performance.md#compiling-in-the-background-287)).
  Testing it without the installed engine: `flatpak run
  --app-path=<copy of a CI engine plus the app's share/atl and bin/atl-app>
  --command=env <id> XDG_CACHE_HOME=<dir> /app/bin/atl-app
  --compile-only`; Flatpak overrides `--env=XDG_CACHE_HOME`, so set it
  inside.
- `flatpak/make-app.sh -p <package> -n <name> <apk>` generates
  `de.nexumia.atl.<package>` from an APK, exports it into
  `~/.local/share/android_translation_layer/flatpak-repo` (user remote
  `atl-local`, unsigned) and installs or updates it, and runs `flatpak
  build-update-repo` so the repository has appstream branches (without
  them `flatpak update --user` fails with "No such ref
  'appstream2/aarch64' in remote atl-local"; a repository from before
  2026-11-04 needs one `flatpak build-update-repo
  ~/.local/share/android_translation_layer/flatpak-repo`). `-b` picks another
  base app, `-f` adds permissions.
- `dbus-run-session -- flatpak/escape-test.sh <app id>` tries each escape
  from inside the app's sandbox and fails if one works. Its controls (the
  portal reachable, the app's own data writable) stop a broken test from
  looking green. Inside a Flatpak `$HOME` is private, so writes into it
  are checked from outside.
- Headless: `tools/headless-shot.sh -- flatpak run --user <app id>`;
  `flatpak run` starts the portals in the test's own session bus.
- Headless with the owner's logged-in app (agent running as the owner,
  2026-11-15). **Only with the owner's explicit permission for that app
  in the current session** (owner, 2026-11-29): the owner's data puts
  personal data (names, addresses, messages, logins) into screenshots,
  logs and dumps, and so into the agent's context. Without permission,
  and always for regression checks of other apps, use an empty
  `ANDROID_APP_DATA_DIR` or skip the app. With permission: copy the contents of
  `~/.var/app/<id>/data/android_translation_layer` to `<copy>/data` and
  `~/.var/app/<id>/data/keyrings` to `<copy>/keyrings`, and run
  `flatpak run --user --filesystem=<copy> --env=ANDROID_APP_DATA_DIR=<copy>/data/
  --env=XDG_DATA_HOME=<copy> <app id>`, so the app's data stays untouched.
  The app's keystore keys sit in its file keyring, encrypted with its
  portal secret, which the Secret portal gets from gnome-keyring. In the
  test bus gnome-keyring starts on the owner's login keyring and asks for
  its password; never unlock it. Instead put a directory with service
  files for `org.freedesktop.secrets` and `org.gnome.keyring` first in
  `XDG_DATA_DIRS` of `headless-shot.sh`; the first runs
  `/usr/bin/env REAL_BUS=$DBUS_SESSION_BUS_ADDRESS /usr/bin/python3 -I tools/portal-secret-forward.py`
  (absolute path), the second `/bin/false`. Without the secret the app is
  logged out, and DB Navigator aborts with `Keystore cannot load the key`
  when the secret service is missing altogether.
- Java-only changes in a Flatpak app: a directory with the build's
  `api-impl.jar`, symlinks `ghax.jar`, `gstub.jar` and the two natives to
  `/app/lib/java/dex/android_translation_layer/...` and
  `res/framework-res/framework-res.apk`, passed with
  `--filesystem=<dir> --env=RUN_FROM_BUILDDIR=<dir>`. dex2oat then writes
  its output for that directory into the app's real
  `~/.var/app/<id>/cache/art/`; delete those files afterwards.
  **Does not work with current engine Flatpaks** (2026-11-29, engine of
  2026-11-29): their ART boot jars carry no dex (it lives only in the
  boot image), and with another `api-impl.jar` the boot image no longer
  matches, so ART falls back to imageless running, finds no dex in
  `core-oj-hostdex.jar` and aborts (`Failed to return pre-allocated
  NoClassDefFoundError`). Test the engine the pull request's CI builds
  instead.

# ATL for the owner

The owner uses ATL in Phosh from the package `android-translation-layer`
of [nexumia-de/aports](https://github.com/nexumia-de/aports), which pins
a commit of `phosh` and publishes a signed apk repository at
`https://apk.nexumia.de/edge` (tag `@nexumia`); how it works is in that
repository's `docs/repository.md`. After a fix is merged into `phosh`,
its daily update check (or `scripts/update.sh android-translation-layer`
there) moves the pin. It needs the `art_standalone` of the same
repository: it does not start on an older one than it was built against
([details](#building-into-local)), and `apk upgrade` alone keeps Alpine's
`art_standalone`, because the package's dependency names no version. Once:
`sudo apk add art_standalone@nexumia`; `apk policy art_standalone` shows
which one is installed. Alpine's own `android-translation-layer`
lacks the fork's fixes. The owner runs root commands themselves with `sudo`.
# Tests with the owner on the real screen

The headless display has one pointer and no hardware: several fingers at
once, the vibrator and the owner's Phosh session are out of its reach,
and as `claude` ATL cannot open the vibrator (`/dev/input/event4`) nor
reach the owner's Wayland socket (`/run/user/10000`). For those tests
the owner starts the app as their user `user` in a terminal, with the
log in `/tmp` where `claude` can read it:

```sh
android-translation-layer /home/claude/work/apks/<app>.apk 2>&1 | tee /tmp/<app>.log
```

This uses the installed package (`/usr`). To try a fix before it is in
the apk repository, the owner runs the `~/.local` build of `claude`
instead:

```sh
env PATH=/home/claude/.local/bin:$PATH LD_LIBRARY_PATH=/home/claude/.local/lib \
  XDG_DATA_DIRS=/home/claude/.local/share:/usr/local/share:/usr/share \
  android-translation-layer /home/claude/work/apks/<app>.apk 2>&1 | tee /tmp/<app>.log
```

For that, `~/.local` and `~/.local/share` of `claude` are `o+x` only
(traverse, not list) and `bin`, `lib`, `share/atl` and
`share/bionic_translation` are world-readable; app data and keyrings
stay private. The agent says what to do in the app and reads the log
when the owner reports back. `apks/` is world-readable.

# GitHub access

`gh` is logged in on the phone as the owner's account `suitably` with a
fine-grained personal access token, and `~/.gitconfig` uses
`gh auth git-credential` as credential helper. Commits are authored as
`Claude (phone) <noreply@anthropic.com>`. The token has admin rights on
this repository and can see all of the owner's repositories
(`nexumia-de/*` and `suitably/*`), so it is broader than a deploy key
for this repository only. There is no deploy key.

# Required hosts

Tested on the phone on 2026-10-28:

| Host | Used for | State |
|---|---|---|
| `gitlab.com` | Upstream ATL, its dependencies, the upstream issue tracker API | reachable |
| `repo.maven.apache.org` | Java libraries for `tools/jni_upcall_gen` | reachable |
| `f-droid.org` | Test apps and their `.asc` signatures | reachable |
| `keys.openpgp.org` | F-Droid's signing key, to verify APKs | reachable |
| `github.com`, `api.github.com`, `raw.githubusercontent.com` | This fork, `gh`, Alpine's aports mirror | reachable |
| `dl-cdn.alpinelinux.org` | Alpine packages (`apk fetch`) | reachable |
| `gitlab.alpinelinux.org` | Alpine's aports (APKBUILDs) | connection timed out; the GitHub mirror `alpinelinux/aports` works |

Tested from the cloud dev container on 2026-10-28:

| Host | Used for | State |
|---|---|---|
| `gitlab.com` | Upstream ATL and its dependencies | reachable |
| `dl-cdn.alpinelinux.org` | Alpine packages (ATL is packaged in Alpine) | blocked by the proxy (`403`) |
| `mirror.postmarketos.org` | postmarketOS packages | connection failed |
| `community.e.foundation`, `community.iode.tech`, `discuss.grapheneos.org`, `forum.sailfishos.org` | App compatibility reports from de-Googled Android systems (Duolingo login) | blocked by the proxy (`403`) until added to the cloud environment on 2026-11-08; Discourse threads read as `<thread url>.json`, Flarum as `/api/posts?filter[discussion]=<id>` |

Tested from a cloud session on 2027-01-01, all but the last four rows
needed by `tools/cloud-setup.sh`:

| Host | Used for | State |
|---|---|---|
| `archive.ubuntu.com`, `security.ubuntu.com` | Ubuntu packages (http) | reachable |
| `pypi.org`, `files.pythonhosted.org` | meson | reachable |
| `github.com`, `release-assets.githubusercontent.com` | libunwind, wolfSSL, and the forks of ART and bionic_translation if they are not checked out | reachable |
| `gitlab.com` | libopensles-standalone | reachable |
| `repo.maven.apache.org`, `repo1.maven.org` | `-Ddownload_tool_deps=true` | answered `429` (too many requests); the script installs these Java libraries from Ubuntu instead |
| `gitlab.gnome.org` | GTK's source code | blocked by the proxy (`403`); the GitHub mirror `GNOME/gtk` works |
| `android.googlesource.com` | AOSP's source code | blocked by the proxy (`403`); for libcore `git fetch` from `https://github.com/LineageOS/android_libcore` works (branch `lineage-18.1` is Android 11 and has AOSP's commits, `lineage-21.0` is Android 14) |
| `android.clients.google.com`, `auroraoss.com` | Google Play downloads with Aurora Store's anonymous login, to get an app's APK for the static list | allowed since 2027-01-01; `auroraoss.com/api/auth` itself answers requests from the cloud container with Cloudflare's block page (`403`), so no anonymous login and no Play download there. Get Play apps on the phone |

The phone itself has unrestricted network access.

# Parallel agents and handoff

Work may be split across subagents, and a session can end at any time
(token budget, interrupt). A stopped agent cannot be resumed, so its
knowledge must not live only in its context.

- After every step, append findings, dead ends (what failed and why)
  and the next step to `~/work/handoff/<task>.md`, and keep the app's
  section in [apps.md](apps.md) current.
- Commit and push at least once per task; unfinished work as a commit
  marked `WIP`.
- Each agent builds and installs into its own prefix (`~/.atl-<task>`),
  never the shared `~/.local`, runs ATL with `RUN_FROM_BUILDDIR=1`, and
  wraps every build and app run in `flock /tmp/atl-heavy.lock`.
- Secrets the owner hands over (keys, passwords) never go into handoff
  files, docs, logs read by the agent or screenshots.
