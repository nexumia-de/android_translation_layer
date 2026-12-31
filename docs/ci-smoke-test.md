---
type: Playbook
title: App smoke test in CI
description: The CI job that starts F-Droid, CoMaps and an own test app with the engine Flatpak of the same run, without a GPU, and fails on a crash, a blank picture or a SurfaceView that shows no new frames - how it works, what it found, how to change it and what it does not cover.
resource: ../tools/ci-smoke/run.sh
tags: [testing, ci, smoke-test, flatpak, software-rendering, surfaceview, compose]
generated: { by: claude-code/2.1.358, at: 2026-12-30T22:00:00Z }
---

# What it does

The job `App smoke test` of the workflow `Engine Flatpak`
(`.github/workflows/engine-flatpak.yml`) runs for every pull request
against `phosh` that changes more than documentation. On the runner
`ubuntu-24.04-arm` it installs the engine Flatpak the job `Build` of the
same run made, and `tools/ci-smoke/run.sh` starts nine times, each with
empty app data and without network:

| Start | What | Must give |
|---|---|---|
| `fdroid` | F-Droid 2.0.2 | `ok` |
| `comaps` | CoMaps 2026.10.05-19 | `ok` |
| `smoke-frames` | the test app | `ok` |
| `smoke-stall` | the test app, `-e mode=stall`: one frame, then none | `stalled` |
| `smoke-blank` | the test app, `-e mode=blank`: one colour | `blank` |
| `smoke-crash` | the test app, `-e mode=crash`: throws in `onCreate` | `crash` |
| `smoke-bitmap` | the test app, `-e mode=bitmap`: draws into a 1024x1024 bitmap and shows it | `ok` |
| `smoke-bitmap-small` | the test app, `-e mode=bitmap-small`: the same with 256x256 | `cpu` |
| `conformance-LayoutBarrierTest` | that class of the [conformance tests](conformance-tests.md), in ATL | `ok` |

`stall`, `blank`, `crash` and `bitmap-small` must not give `ok`. They show in every run that the checks
trip; the job fails when any start gives another result than the table
says. The results are in the job's summary, and the artifact
`app-smoke-test` has three screenshots and the log of every start and
`results.tsv`.

# How a start is judged

`run.sh` waits (90 s for F-Droid and CoMaps, 45 s for the test app; the
first start compiles the app with dex2oat), then takes three screenshots
about 2.5 and 2 seconds apart.

- `pixels`, the bitmap starts only: the app did not log
  `bitmap ... pixels right` (it reads five pixels back with `getPixel`).
- `cpu`, the bitmap starts only: the pixels are right, but ATL did not
  log `ATL: off-screen drawing uses ... on the default display`, so the
  GPU renderer for bitmaps (#289) was not used.
- `crash`: the app exited before the last screenshot, or its log has a
  crash line (a fatal signal, `FATAL EXCEPTION`, an exception out of the
  activity's start, a library that does not load).
- `blank`: one colour covers more than 98 % of the last screenshot, or
  its brightness hardly varies (`tools/ci-smoke/check-shot.py blank`).
  The apps run without title bar and back button
  (`ATL_DISABLE_WINDOW_DECORATIONS=1`, `ATL_NAVIGATION=gesture`), so a
  blank app is a blank picture.
- `stalled`, the test app only: two of its three screenshots are the same
  (`check-shot.py same`, less than 1 % of the pixels changed).

# Conformance classes

The [conformance tests](conformance-tests.md) that need a window and
frames are skipped by `meson test` in CI. `run.sh` can run single classes
of them with the installed engine (`conformance CLASS`, at the end of the
script), judged by `tools/conformance/report.py` without known failures;
the result is `ok` or `fail`. The APK is built in the job
`Smoke test app` with the Android SDK
(`tools/conformance/run-android.sh --build-only`), artifact
`conformance-apk`.

# The test app

`tests/smoke-app` is a Kotlin app with one screen: a `SurfaceView` in a
Compose `AndroidView`, between a text and a coloured bar. An own thread
draws the surface with OpenGL ES every 100 ms (colour bands that rotate,
a white and a black bar that move), so no two frames within minutes look
the same, while Compose never changes after its first composition. Only
new frames of the surface can change the picture: this is the regression
test for "SurfaceView: a new frame invalidates the view" (#363).

Three screenshots, not two: with the bug below the picture alternated
between two old frames, and two screenshots can hit two different ones.

The job `Smoke test app` builds it on the x64 runner (Android SDK) with
`tests/smoke-app/build.sh`, which downloads a pinned Gradle and checks
its sha256; the APK is cached until `tests/smoke-app` changes.

# The display

`tools/headless-shot.sh -c sway` with `WLR_RENDERER=pixman`: sway with
the wlroots headless backend composes in software, 720x1440 at scale 2
like the tests on the phone. Not cage: cage 0.1.5 of Ubuntu 24.04 aborts
when the output's mode is set (`wlr_scene_output_layout_add_output:
Assertion ... failed`). The app gets Mesa's llvmpipe for OpenGL ES, and
GTK picks its Vulkan renderer on lavapipe ("Not using GL: renderer is
llvmpipe", then `GskVulkanRenderer`).

# The pinned apps

`tools/ci-smoke/apps.txt` has the file name, sha256 and URLs of F-Droid
and CoMaps; `fetch.sh` downloads them from f-droid.org and refuses a file
with another hash. The hashes are the ones F-Droid's index
(`index-v2.json`) lists for these versions (checked 2026-12-30). The job
caches the two files, because f-droid.org took three minutes for CoMaps.
For a new version change the line; F-Droid moves old versions from
`/repo` to `/archive`, so both URLs are tried.

# What it found (2026-12-30)

The engine had never run without a GPU. F-Droid and CoMaps started at
the first try; the test app did not:

| Finding | State |
|---|---|
| The app aborted at its first frame (`gdk_dmabuf_do_download_mmap: assertion failed: (i > 0)`): llvmpipe exports a buffer "successfully" without a file descriptor, and ATL made a dmabuf texture of it | fixed: such an export counts as failed (`buffer_export_dmabuf`) |
| The `SurfaceView` alternated between its first two frames: without dmabufs a buffer is a GL texture, kept per buffer, and GTK's Vulkan renderer copies a GL texture once per texture object | fixed: a GL texture is made again for every frame (`buffer_texture`); dmabuf textures stay as they are |
| An exception out of `Activity.onCreate` does not end the app: ATL prints "uncaught Java exception in activity_start" and shows an empty window | not changed; the smoke test counts the line as a crash |

Both fixes are in the path without dmabufs. ATL says once per process
when it takes it (`ATL: SurfaceView buffers go to GTK as GL textures`;
`run.sh` prints ATL's own lines for every start). The phone's buffers
should be dmabufs ([decision](decisions/surface-textures.md)); that was
not run with this engine, see [owner-checks.md](owner-checks.md).

# Not covered

- The app Flatpaks the installer makes (`flatpak/make-app.sh`): the apps
  run in the engine's own sandbox with `flatpak run`.
- Network: F-Droid shows "You're offline", CoMaps its download page; the
  map itself (CoMaps' `SurfaceView`) is not reached.
- The GPU paths: dmabuf textures, graphics offload.
- Input: nothing is tapped.

# Running it elsewhere

With the engine installed (`flatpak install --user
de.nexumia.atl.BaseApp-aarch64.flatpak`), `sway`, `grim` and Pillow:

```sh
tools/ci-smoke/fetch.sh apks
tools/ci-smoke/run.sh -o out apks atl-smoke-app.apk conformance.apk
```

It removes `~/.var/app/de.nexumia.atl.BaseApp` before every start, so not
on a machine where the engine itself holds data. The test app's APK is
in the artifact `smoke-app` of a CI run.

# How it is known to trip

Runs of 2026-12-30 on the branch of #384:

| Run | Engine | Result |
|---|---|---|
| [52838400486](https://github.com/nexumia-de/android_translation_layer/actions/runs/52838400486) | as merged | every start as expected, job green |
| [52840457781](https://github.com/nexumia-de/android_translation_layer/actions/runs/52840457781) | without the fix of #363 (`frameUpdated` does not invalidate) | `smoke-frames` `stalled`, job red |
| [52833628030](https://github.com/nexumia-de/android_translation_layer/actions/runs/52833628030) | before the GL texture fix | `smoke-frames` `stalled`, job red |
| [52832359121](https://github.com/nexumia-de/android_translation_layer/actions/runs/52832359121) | before the export fix | the test app aborts at its first frame, job red |

The conformance class, 2026-12-31, PR #323 (layout barrier):

| Run | Engine | Result |
|---|---|---|
| [52897449604](https://github.com/nexumia-de/android_translation_layer/actions/runs/52897449604) | `phosh` with the test, without the barrier | `conformance-LayoutBarrierTest` `fail`: width 0 instead of 40, 40 instead of 60 |
| [52897453329](https://github.com/nexumia-de/android_translation_layer/actions/runs/52897453329) | with the barrier | 2 of 2 pass, job green |
