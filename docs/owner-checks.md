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

## PR #319: bitmaps without a second GdkDisplay

PR [#319](https://github.com/nexumia-de/android_translation_layer/pull/319)
(issue #289) waits for this check; do not merge it before. It needs two
engines: the one of the PR's CI run (artifact
`de.nexumia.atl.BaseApp-aarch64`, "new") and the current one of `phosh`
("old"), and the test app (artifact `smoke-app` of the same run). Run
check 1 with each engine.

1. In a checkout of the PR's branch, with `atl-smoke-app.apk` in it:

   ```sh
   tools/headless-shot.sh -d 45 -o bitmap.png -l bitmap.log \
     -x 'cat /proc/$(pgrep -f "^de.nexumia.atl.smoke" | head -1)/fdinfo/* 2>/dev/null | grep drm-client-id | sort -u | tee clients.txt | wc -l' \
     -- flatpak run --filesystem="$PWD":ro de.nexumia.atl.BaseApp -w 360 -h 720 -e mode=bitmap "$PWD/atl-smoke-app.apk"
   grep -a -E 'bitmap [0-9x]+ pixels|off-screen drawing' bitmap.log; wc -l < clients.txt
   ```

   **Pass** (all of them): with "new", the log has
   `bitmap 1024x1024 pixels right` and
   `ATL: off-screen drawing uses GskVulkanRenderer on the default display`;
   `bitmap.png` shows four squares (red, green, blue, orange) with a white
   circle in the middle; the number of DRM clients is at least 1 and
   **lower** than with "old".
   **Fail**: `pixels wrong`, no `off-screen drawing` line, a black or
   garbled picture, or as many DRM clients as with "old" or more.
   A count of 0 means the process was not found: no result.
2. `RuntimeShader` content, which CI does not run: the owner opens Claude with "new"
   (`--sdk-int 33`) in a chat and keep the log.
   **Pass**: the log has `RuntimeShader: first AGSL shader drawn ... with
   content`, the frosted header shows the text behind it blurred, and there
   is no line with `RuntimeShader:` that says `not drawn`.
   **Fail**: the line with `with content` is missing after scrolling text
   under the header, or the header is black, empty or shows garbage.
3. Duolingo with the owner's data (allowed for Duolingo), "new", 5 minutes
   on the home screen. **Pass**: the animation keeps moving and looks as
   with "old", and `grep -a -c 'Fatal signal' LOG` counts no crash of the
   app (the known dex2oat one at the first start aside). **Fail**: the app
   ends, the animation freezes or parts of it are missing.
