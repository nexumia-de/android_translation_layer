---
type: Checklist
title: Checks only the phone can do
description: Short list of measurements and tests that need the owner's phone, left by cloud sessions that could not run them; each entry says what to run, what to look at and which change waits for it.
tags: [phone, measurement, performance, owner]
generated: { by: claude-code/2.1.319, at: 2026-11-22T12:00:00Z }
sources:
  - "issue #118 and docs/performance.md"
---

# Checks only the phone can do

Cloud sessions have no phone. What they could not measure or test is
listed here; an agent on the phone (or the owner) works through it and
moves the result into the linked document. Remove an entry once done.
Nothing here has been run.

## Issue #118: base cost of ATL apps

Setup and how to run long series without the login being killed:
[dev-environment.md](dev-environment.md),
[performance.md](performance.md#how-it-is-measured).

1. **Transparent huge pages off (R1), merged without a phone test.**
   The owner merged #174 to test it in use. Build `phosh` with
   `disable_transparent_huge_pages()` (`src/main-executable/memory.c`)
   into `~/.local`, then run the A/B
   (about 50 minutes):
   `systemd-run --user --unit=perf-thp --collect ~/work/perf-runs/run-thp.sh`
   (copy of `docs/performance/scripts/run-thp.sh`; its "default" arm
   keeps huge pages with `ATL_TRANSPARENT_HUGE_PAGES=1`).
   - Confirm the flag: `grep THP_enabled /proc/<atl pid>/status` is `0`
     without the variable and `1` with it.
   - Compare with `scripts/thp-idle-growth.py`: anonymous memory at start
     and after 10 minutes and `AnonHugePages` (expected: the 7 to 20 MB
     idle growth gone, `AnonHugePages` 0), first frame in `start.tsv`
     and CPU in `idle.tsv` (must not get worse beyond the ~15 % drift).
   - Smoke test of all apps in [apps.md](apps.md) on the branch.
   - Write the numbers into performance.md under "Transparent huge pages
     off". If memory does not fall or start/CPU get worse, revert the
     commit `main: turn transparent huge pages off for the app process`.
2. **Item 11 (MediaPlayer pipeline on first use), merged but not
   measured**: Chooser `-i 0` against the commit before it, then the
   sound test (performance.md, "Item 11").
3. **Long run (G)**: Gadgetbridge covered for 12 hours,
   `perf-run.sh -c -i 43200`, to see whether memory keeps growing over a
   day (with R1 merged, so the growth is not `khugepaged`'s).
4. **Reference on Android (stretch goal)**: if Waydroid is still
   installed, `dumpsys meminfo nodomain.freeyourgadget.gadgetbridge`
   in it.

## PR #321: domain filter (not merged, waits for this)

[Domain filter](domain-filter.md). CI checks Java lookups, sockets and a
WebView request in the engine; only the phone shows real apps, native
code and App info. Setup:

- Engine: the artifact `de.nexumia.atl.BaseApp-aarch64` of the PR's last
  `Engine Flatpak` run; `flatpak uninstall --user -y
  de.nexumia.atl.BaseApp`, `flatpak install --user -y
  de.nexumia.atl.BaseApp-aarch64.flatpak`, then `flatpak/update-apps.sh -f`.
  `flatpak run --command=wc de.nexumia.atl.BaseApp -l
  /app/share/atl/blocked-domains` must print about 91000.
- App info (host side): build the PR's branch into `~/.local`
  ([dev environment](dev-environment.md#building-into-local), with
  `libpsl-dev` installed) and run
  `~/.local/bin/android-translation-layer --app-info <package>`.

Checks, F-Droid as its own Flatpak with internet
(`F=de.nexumia.atl.org.fdroid.fdroid`):

1. **A rule blocks.** F-Droid's own repositories have mirrors on other
   hosts, so use an address only one host serves. `flatpak override
   --user --env=ATL_DOMAIN_RULES=-example.com $F`, then `flatpak run $F
   2>&1 | tee fdroid.log`, and in F-Droid add the repository
   `https://example.com/fdroid/repo`.
   Pass: `fdroid.log` has `ATL domain filter: blocked example.com (rule
   for this app)` and F-Droid cannot add the repository.
   Fail: no such line.
2. **Without the rule it is not blocked.** `flatpak override --user
   --unset-env=ATL_DOMAIN_RULES $F`, `rm -f
   ~/.var/app/$F/config/atl/domains*`, then `flatpak run $F 2>&1 | tee
   fdroid2.log` and try to add it again.
   Pass: no `blocked example.com` line in `fdroid2.log`, and
   `grep -P '^example\.com\t\d+$' ~/.var/app/$F/config/atl/domains`
   prints one line (F-Droid finds no repository there, which is right).
   Fail: anything else.
3. **App info.** `--app-info org.fdroid.fdroid`: the "Servers" row's
   first number equals `cat ~/.var/app/$F/config/atl/domains* | cut -f1
   | sort -u | wc -l`; the page lists `example.com` and its text at the top ends with "Best
   effort against tracker libraries, not a security boundary." With F-Droid
   running, switch `example.com` off: a restart banner appears, and
   `grep DOMAIN ~/.local/share/flatpak/overrides/$F` shows
   `ATL_DOMAIN_RULES=-example.com`. Then "App Not Working? Allow All and
   Restart": F-Droid restarts and the line reads `ATL_DOMAIN_RULES=!list`.
   Then the row menu's "Block for All Apps": `grep DOMAIN
   ~/.local/share/flatpak/overrides/global` shows
   `ATL_DOMAIN_RULES_ALL=-example.com` (undo on the "Android apps" page).
   Fail: any of these differs.
4. **Tracker list off and on again**, one app. On the "Servers" page
   switch "Block Known Trackers" off, close the page, open it again; then
   switch it on, close and open again. After off:
   `grep ^ATL_DOMAIN_RULES= ~/.local/share/flatpak/overrides/$F` has
   `!list` and the switch is off. After on: that command shows no `!list`
   and the switch is on. Do the same after "Allow All and Restart".
   Then all apps, on the "Android apps" page: the same with
   `grep ^ATL_DOMAIN_RULES_ALL= ~/.local/share/flatpak/overrides/global`,
   closing and opening the whole window.
   Fail: `!list` stays, or the switch is off again after reopening.
5. **Native code** (FluffyChat, Dart's own network code): enter the
   homeserver `matrix.org`. Pass:
   `grep -P '^matrix\.org\t' ~/.var/app/de.nexumia.atl.chat.fluffy.fluffychat/config/atl/domains`
   prints a line. Fail: it prints nothing although the server was found.
6. **Trackers without breakage**: use DB Navigator, DHL, komoot and
   Duolingo as usual for a few days. Pass: everything that worked before
   works. Fail: something works only after "Allow All"; note the app and
   the servers marked "Tracker list".
   Remove the test rules afterwards (`flatpak override --user
   --unset-env=ATL_DOMAIN_RULES $F`).

## PR #384: SurfaceView buffers without dmabufs

The CI smoke test ([ci-smoke-test.md](ci-smoke-test.md)) changed
`src/libandroid/egl.c` for buffers that reach GTK as GL textures instead
of dmabufs. CI has no GPU and only runs that path; that the phone takes
the dmabuf path is known from
[the decision record](decisions/surface-textures.md), not from a run with
this engine. The PR waits for this check before the engine goes to the
phone for daily use.

Since the PR, ATL prints `ATL: SurfaceView buffers go to GTK as GL
textures` once per process whenever a buffer takes the GL texture path,
for every reason (no export extension, an export without a file
descriptor, GTK refusing the dmabuf). In CI the line is in the test
app's log and in the job's output.

1. Install the engine of the PR's CI run (or of `phosh` once merged).
   Start CoMaps with a downloaded map, hidden cage, and keep the log:
   `tools/headless-shot.sh -d 60 -l comaps.log -x 'swipe 180 400 100 300'
   -- flatpak run --env=GDK_DEBUG=dmabuf de.nexumia.atl.app.comaps.fdroid`
2. Dmabuf path (expected): `tr -d '\000' < comaps.log | grep -a 'as GL'`
   prints nothing, **and** `grep -a -i dmabuf comaps.log` shows GTK
   importing the map's buffers (lines like "Vulkan uploaded ... dmabuf").
   Both together: the first alone would also be empty if no frame was
   drawn at all.
3. Fallback (not expected): the `as GL textures` line is there. Then the PR
   changed what the phone runs: compare the CPU load of a panned map
   (`tools/perf-run.sh`) with the engine before the PR and write the
   result into [performance.md](performance.md).
4. Either way the map appears and follows the swipe in the screenshot;
   the same for DB Navigator's "Nearby".
