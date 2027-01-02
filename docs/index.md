---
okf_version: "0.2"
---

# Android Translation Layer (Phosh fork) knowledge bundle

[Open Knowledge Format](https://github.com/GoogleCloudPlatform/knowledge-catalog/blob/main/okf/SPEC.md)
(OKF v0.2) bundle of this fork. Upstream's own documentation is in
[../doc/](../doc/). Shared Phosh knowledge lives in
[../../phosh-toolkit/docs/index.md](../../phosh-toolkit/docs/index.md).
Change history: one file per entry in [log.d/](log.d/), entries until
2026-12 in [log.md](log.md).

# Development

* [Fork workflow](fork-workflow.md) - Branches, updating from upstream, how fixes go upstream as GitLab merge requests, and the fixes not yet upstream.
* [Development environment](dev-environment.md) - The owner's phone as test device (separate user, build into `~/.local`, headless test display) and cloud sessions (`tools/cloud-setup.sh`, building ATL and running its tests on x86_64, what cannot be tested there), required hosts.
* [Back navigation](navigation.md) - Header bar button, edge swipe and Escape/Alt+Left as Android back (KEYCODE_BACK), the ATL_NAVIGATION setting, headless tests with wl-pointer key.
* [Base cost of ATL apps](performance.md) - Plan to lower memory and idle cost of every ATL app (Gadgetbridge first): measures, order of work, the code analysis of the base cost, the measured fixes, and the evaluation of all measurements with what can still be implemented (GPU memory, app image, anonymous memory), with what apps can share in per-app Flatpaks.
* [Apps at the output's resolution (HiDPI)](hidpi.md) - The output's scale as the apps' density, the scaled window box, app versus GTK pixels, GTK-styled widgets, popups, `ATL_SCALE`, checks and gaps.
* [Environment variables of this fork](environment-variables.md) - Every `ATL_*` variable this fork adds, its effect, default and the page that explains it; checked against the source by `tools/check-env-docs.sh`.
* [App smoke test in CI](ci-smoke-test.md) - The CI job that starts F-Droid, CoMaps and an own test app (a `SurfaceView` in Compose) with the engine Flatpak, without a GPU, and fails on a crash, a blank picture or stalled frames.
* [Checks only the phone can do](owner-checks.md) - Measurements and tests cloud sessions left for the phone, with what to run, what to look at and which change waits for each.

# Apps

* [Bringing up and auditing an app](app-bring-up.md) - The order of work for every app: manifest, static gap and stub list, run-time stub log, comparison with real Android, per-feature audit.
* [Stub log](stub-log.md) - `ATL_STUB_LOG=1` prints every framework stub an app reaches with its caller and number of calls, in every build: log format, the tools that read it, what counts as a stub, how the build adds it, tests.
* [Conformance tests](conformance-tests.md) - A test APK of framework behaviour, built with ATL without the Android SDK, run in ATL by `meson test` and installable on an Android phone; known failures; what the first tests found.
* [Default settings per app](app-defaults.md) - `res/app-defaults.txt`: the settings single apps need (`ATL_GMS_STUB`), one line per app, instead of package names in the code.
* [App status](apps.md) - Every Android app tried with ATL, its state, the cause of failures and the fixes.
* [App audit](app-audit.md) - Per app and feature: what works, what is stubbed or missing, what is wrong or untested, with the evidence.
* [Google Play services compatibility](gms-compat.md) - GMS, Firebase and Play APIs in the tested apps, local or server-only, why a local GMS needs Google's certificate, and `ATL_GMS_STUB`.
* [Duolingo login and Play Integrity](duolingo-login.md) - Why Duolingo rejects a correct password as "Wrong username or password" on devices that show a Play Store but fail Play Integrity, what ATL's GMS stub has to do with it, and the two ways to log in without Google.
* [Domain filter (server log and tracker blocking)](domain-filter.md) - Which servers each app contacts, trackers blocked by default, rules per app and for all apps, App info's Servers page, limits and tests.
* [Push messages](push.md) - FCM, UnifiedPush or own connection per app, why FCM cannot be routed to ntfy, the UnifiedPush D-Bus bridge, Linux distributors.
* [NFC on PC/SC](nfc.md) - How android.nfc (reader mode, foreground dispatch, Tag, IsoDep) maps onto the host's pcscd; kernel NFC chips through ifdnlnfc; what is left out.
* [Camera on PipeWire](camera.md) - How android.hardware.camera2 maps onto PipeWire cameras through GStreamer and the camera portal; threading, formats, orientation, permission, tests, what is left out.
* [Bluetooth on BlueZ](bluetooth.md) - How android.bluetooth maps onto BlueZ over D-Bus: adapter, discovery, bonding, GATT client, notifications; what is not implemented and how to test.
* [Android keyboards as the Phosh keyboard](android-keyboard.md) - Feasibility of HeliBoard as Phosh OSK through ATL's IME host: sm.puri.OSK0, input-method-v2, existing host, gaps, size M, risks.
* [Installing apps with F-Droid and Aurora Store](installing-apps.md) - How ATL installs, lists and uninstalls APKs, also split APKs from Google Play, how to set up F-Droid and Aurora Store, and the gaps.

# Security

* [Hardening roadmap](hardening-roadmap.md) - Threat model, current state and phased plan to run every Android app as its own Flatpak generated at install time: ATL engine for Flatpak, host installer and broker, permission mapping, portals, APK signatures.

* [Environment disguise (ATL_FAKE_MAPS, ATL_TRACE_OPEN)](environment-disguise.md) - Owner-configurable Android-like view of the process so apps' client-side anti-tamper / RASP checks pass; off by default, per app.

* [Keystore and confirming the owner](keystore-auth.md) - AndroidKeyStore keys that only the app's keystore operations use, enforced purposes and user authentication, fingerprint (fingerprintd) and password (polkit) confirmation through the permission service, and how it answers attestation, StrongBox and Play Integrity (StrongBox absent; attestation and integrity owner-configurable).

# Decisions

* [Satisfying apps' device-integrity and anti-tamper checks](decisions/gms-local-only.md) - Accepted: local GMS APIs run; environment disguise, Google's certificate and integrity/attestation responses are owner-configurable, off by default, per app; produced on the phone, no Google servers.
* [Back navigation by button, edge swipe and keys](decisions/navigation.md) - Accepted (default both): header button, edge swipe and Escape/Alt+Left go back via KEYCODE_BACK; ATL_NAVIGATION=buttons|gesture|both until the settings app.
* [Every Android app as its own Flatpak](decisions/app-sandbox.md) - Accepted: one Flatpak per app, built on the phone from the APK, on an ATL engine for Flatpak, with a small host broker.
* [System wake windows for Android apps](decisions/wake-windows.md) - Accepted direction: apps never keep the phone awake; a system timer wakes it at a user-set interval and ATL apps run their due alarms in that window.
* [A view's draw() is recorded once and replayed](decisions/view-display-lists.md) - Accepted: the wrapper keeps what draw() appended until the view is invalidated; the widgets drawn inside are replaced by their current nodes; what invalidates a recording.
* [A SurfaceView buffer is one dmabuf texture, handed back by reference count](decisions/surface-textures.md) - Accepted: each buffer exported once and shown through one long-lived GdkTexture, returned when GTK holds no reference (toggle reference), shown when its sync file is signalled; Android's opaque formats; where graphics offload works on the phone.
- [Widevine](widevine.md): DRM playback through the Widevine CDM.
