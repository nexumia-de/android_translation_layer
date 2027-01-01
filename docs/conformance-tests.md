---
type: Concept
title: Conformance tests
description: A test APK of framework behaviour that is built with ATL (no Android SDK), runs in ATL as a meson test and installs on a real Android phone - what goes into it, how to run it on both, the list of known failures, and what it found.
resource: ../tests/conformance/meson.build
tags: [testing, conformance, compatibility, instrumentation, build]
generated: { by: claude-code/2.1.312, at: 2026-12-06T18:30:00Z }
sources:
  - id: touchhle-tests
    resource: https://github.com/touchHLE/touchHLE/blob/trunk/tests/README.md
    title: touchHLE, integration tests (one test app, run in the emulator by cargo test and on a real device)
  - id: darling-agents
    resource: https://github.com/darlinghq/darling/blob/master/AGENTS.md
    title: Darling, AGENTS.md (documented contract, quirks pinned by a test)
  - id: wine-testing
    resource: https://goma.googlesource.com/wine/+/refs/tags/wine-20021007/documentation/testing.sgml
    title: Wine documentation, conformance tests that must pass on Windows
  - id: am-instrument
    resource: https://developer.android.com/studio/test/command-line#am-instrument
    title: Android developers, run tests with am instrument
---

# Why

"Like on Android" was checked by looking at screenshots
([bringing up an app](app-bring-up.md#5-comparison-with-real-android)).
That finds wrong screens, not a method that returns the wrong value. Other
compatibility layers test the API itself with a program that runs on both
sides: touchHLE builds one test app, runs it in the emulator on every
`cargo test` and can run it on a real device;[^touchhle-tests] Wine's
conformance tests must pass on Windows;[^wine-testing] Darling wants every
quirk pinned by a test.[^darling-agents]

# What it is

`tests/conformance/` holds JUnit 3 tests in the package
`de.nexumia.atl.conformance`. The build makes `conformance.apk` from them
with `javac` (against ATL's own framework classes), `dx` and
`tools/conformance/axml.py`, which writes the binary `AndroidManifest.xml`
that `aapt` would write. No Android SDK is needed, so the phone and the
engine Flatpak build make it on every build.

A test belongs here when:

- it checks behaviour that Android documents, with a value that is the same
  on every Android phone (not a screen size, a locale or a vendor's choice);
- it needs no display, account, network or permission dialog;
- it passes on Android; the workflow `Conformance on Android` checks that.

Methods of the Java library that are newer than the APK's minSdk (21) are
called by reflection, as in `Java9Test`. For a lower minSdk d8 replaces
direct calls of many of them (`List.of`, `Objects.checkIndex`) with its own
copies, and the run on Android would test those. A test that needs only
`java.*` and JUnit also runs on OpenJDK 21, whose collections are close to
Android 14's; it found an assertion that only Android 11's pass
(`List.of(...).get()` throws a subclass of the documented exception since).

# Running it

In ATL, with the other tests (the phone needs the environment of
`tools/phone-setup.sh env`, a cloud session
[`tools/cloud-setup.sh`](dev-environment.md#cloud-sessions)):

```sh
meson test -C builddir conformance
```

That runs `tools/conformance/run.sh builddir`: ATL starts the APK with
`--instrument android.test.InstrumentationTestRunner` in an own headless
cage, with its data and ART cache in `builddir/conformance`, and
`tools/conformance/report.py` judges the output. One class or method:
`tools/conformance/run.sh builddir -e class=de.nexumia.atl.conformance.UriTest#testParse`.
Without `cage` the test is skipped; the engine Flatpak build has none, so CI
builds the APK and does not run it there. Single classes run in ATL in the
[app smoke test](ci-smoke-test.md#conformance-classes), with the engine of
the same run.

On Android, automatically: the workflow `Conformance on Android` starts an
Android 14 emulator for every pull request that touches the tests and runs
`tools/conformance/run-android.sh`. That script builds the APK against the
Android SDK's `android.jar` (so a test that uses something Android does not
have fails to compile), installs it with `adb` and runs it:[^am-instrument]

```sh
adb shell am instrument -w -r de.nexumia.atl.conformance/android.test.InstrumentationTestRunner
```

Any failure there fails the job: a test that fails on Android is wrong and
gets corrected, never listed. The script works the same with a phone on USB
(`ANDROID_HOME` set, USB debugging on). The emulator action is
`ReactiveCircus/android-emulator-runner` (Apache-2.0), pinned by commit.

# Known failures

`tests/conformance/known-failures.txt` lists the tests that fail in ATL,
each with what is wrong. The run fails when a test fails that is not
listed, and when a listed test passes, so the list cannot go stale. A new
test that fails gets fixed in the same pull request, or listed with the
reason when the fix is too big for it, and an issue.

# What the first tests found (2026-12-06)

| Finding | State |
|---|---|
| `--instrument` could not start an APK that tests itself (`targetPackage` = own package) | fixed |
| `--instrument` found no `InstrumentationTestRunner` since the framework is on the boot class path | fixed |
| `TextUtils.htmlEncode` returned its input | fixed |
| `Context.fileList()` was always empty | fixed |
| `Context.MODE_APPEND` missing, `openFileOutput` always truncated | fixed |
| All 20 tests pass on Android 14 (emulator, first run of the workflow) | the expected values are confirmed |
| `Parcel.readBundle()` declares a checked exception Android's does not | noted; apps are compiled against Android and do not notice |
