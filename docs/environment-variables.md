---
type: Reference
title: Environment variables of this fork
description: Every ATL_* variable this fork adds to upstream's, what it does, its default and the page that explains it; upstream's own variables are in doc/Envs.md.
resource: ../doc/Envs.md
tags: [configuration, environment, debugging, reference]
generated: { by: claude-code/2.1.312, at: 2026-12-06T16:00:00Z }
---

# Scope

Upstream documents its variables in [doc/Envs.md](../doc/Envs.md). This
fork added the ones below; each was explained only on the page of its
feature, and two not at all. A new variable gets a row here in the same
commit. `tools/check-env-docs.sh` fails when a variable read in
`src/` is in neither file.

App Flatpaks get them with `flatpak override --user --env=NAME=value <app
id>` or `flatpak run --env=NAME=value <app id>`.

# Per app behaviour

| Variable | Effect | Default | Details |
|---|---|---|---|
| `ATL_GMS_STUB=1` | Report Google Play services, GSF and Play Store as installed (upstream's `gstub.jar`, with microG's Maps) | off: the app sees a phone without GMS; on for the apps in [app-defaults.txt](app-defaults.md) | [GMS compatibility](gms-compat.md#atl_gms_stub) |
| `ATL_GMS_MAPS_APK=<file>` | microG Maps APK the GMS stub loads | the one installed with ATL | [GMS compatibility](gms-compat.md) |
| `ATL_SCALE=<factor>` | Density scale of the app (`DisplayMetrics.density`); the window is drawn at the output's resolution | the output's scale | [HiDPI](hidpi.md) |
| `ATL_TEXTURE_VIEW_MAX_PIXELS=<n>` | A `TextureView` with more pixels gets smaller buffers in the same proportions; its frames are scaled up when drawn. The app is told the smaller size, so an app that maps touches with the surface size misses its target in such a view | no limit; `2200000` for Duolingo ([app-defaults.txt](app-defaults.md)) | `src/api-impl-jni/widgets/android_view_SurfaceView.c` |
| `ATL_NAVIGATION=buttons\|gesture\|both` | How Android's back is offered: header button, edge swipe or both | `both` | [Back navigation](navigation.md) |
| `ATL_APP_LANGUAGE=<language>` | The app's language instead of the session's (`de`, `sr-Latn`); set on the app's App info page | the session's (`LC_MESSAGES`, `LANGUAGE`) | [Installing apps](installing-apps.md#installing-an-apk-as-its-own-flatpak) |
| `ATL_APP_REGION=<region>` | The app's region instead of the session's (`AT`, `419`): formats and the country apps take as the user's | the session's (`LC_TIME`) | [Installing apps](installing-apps.md#installing-an-apk-as-its-own-flatpak) |
| `ATL_DOMAIN_FILTER=off` | Turns the domain filter off: no server log, nothing blocked (also `0`, `no`, `false`); for all apps from the "Android apps" page (global override) | on | [Domain filter](domain-filter.md) |
| `ATL_DOMAIN_RULES=<rules>` | This app's server rules, comma-separated: `-name` block, `+name` allow, `!list` tracker list off; names include their subdomains, IPs match exactly; set on App info's Servers page | none | [Domain filter](domain-filter.md#rules) |
| `ATL_DOMAIN_RULES_ALL=<rules>` | The same for all apps (global override, "Android apps" page); an app's own rules come first | none | [Domain filter](domain-filter.md#rules) |
| `ATL_DOMAIN_LIST=<file>` | Tracker block list to use (sorted, one name per line) | `/app/share/atl/blocked-domains` of the engine | [Domain filter](domain-filter.md#block-list) |
| `ATL_DOMAIN_LOG=<file>` | Where the server log is written (tests) | `~/.var/app/<id>/config/atl/domains`; none outside a per-app Flatpak | [Domain filter](domain-filter.md#log) |
| `ATL_ENABLE_NOTIFICATION_LISTENER=1` | Give the app's `NotificationListenerService` the phone's notifications (Gadgetbridge) | off | [App audit](app-audit.md) |
| `ATL_UNIFIEDPUSH_DISTRIBUTOR=<name>` | UnifiedPush distributor to use when several are installed | the first found | [Push messages](push.md) |
| `ATL_WIDEVINE_CDM=<file>` | Path of `libwidevinecdm.so` | `~/.local/share/widevine/libwidevinecdm.so` | [Widevine](widevine.md) |

# Camera

| Variable | Effect | Default | Details |
|---|---|---|---|
| `ATL_UGLY_ENABLE_CAMERA=1` | Grant `android.permission.CAMERA` and offer the PipeWire cameras the process can reach | off: no camera, except through the portal in a Flatpak | [Camera](camera.md#permission) |
| `ATL_CAMERA_PORTAL=1` | Use the Camera portal outside a Flatpak too | off: only in a Flatpak | [Camera](camera.md#permission) |

# Environment disguise

Off by default, per app, on the owner's decision
([decision](decisions/gms-local-only.md)).

| Variable | Effect | Details |
|---|---|---|
| `ATL_FAKE_MAPS=<file>` | Serve `<file>` as `/proc/self/maps` (in bionic_translation) | [Environment disguise](environment-disguise.md) |
| `ATL_TRACE_OPEN=1` | Log every path the app opens (in bionic_translation) | [Environment disguise](environment-disguise.md) |
| `ATL_FAKE_SYSROOT=<dir>` | Redirect `/system/*` and `/apex/*` to files under `<dir>` | [Environment disguise](environment-disguise.md) |
| `ATL_DECOY_LIB=<path>[@<hexbase>]` | Map a real Android library as an inert decoy | [Environment disguise](environment-disguise.md) |
| `ATL_INSTALLER_PACKAGE=<package>` | The install source the app is told for its own package | [Environment disguise](environment-disguise.md) |

# Debugging and measuring

| Variable | Effect | Default | Details |
|---|---|---|---|
| `ATL_DEBUG_EGL=1` | Print the attributes of every EGL config a window surface is made with and the position of every SurfaceView widget (about 30 lines per surface) | off | `src/libandroid/egl.c`, `native_window.c` |
| `ATL_DEBUG_MEDIA=1` | Print `MediaCodec`, `AudioTrack` and ALSA setup and per-frame details (several lines per sound or frame) | off | `src/api-impl-jni/media`, `audio`, `src/api-impl/android/media` |
| `ATL_STUB_LOG=1` | Print every framework stub the app reaches, with a stack, and the number of calls at exit | off | [Stub log](stub-log.md) |
| `ATL_ABORT_ON_CALLBACK_EXCEPTION=1` | Abort when a Java exception escapes a callback ATL called from native code, instead of printing and clearing it | off (`0` or empty also mean off) | `src/api-impl-jni/util.c` |
| `ATL_FRAMEWORK_ON_CLASSPATH=1` | Load the framework from `java.class.path` instead of the boot class path and its boot image | off | [Base cost](performance.md) |
| `ATL_WEBVIEW_CONSOLE=1` | Write the console messages of pages in a `WebView` (`console.log`, script errors) to stdout | off | `src/api-impl-jni/widgets/android_webkit_WebView.c` |
| `ATL_CLOSE_GUARD=1` | Keep ART's CloseGuard on (a stack trace at every guarded open, a report for each resource never closed) | off, as for apps on Android | `src/main-executable/main.c` |
| `ATL_DRAW_STATS=1` | Print every 5 seconds how many `View.draw()` calls ran and how many were replaced by the view's recording, per class | off | `src/api-impl-jni/widgets/WrapperWidget.c` |
| `ATL_VIEW_DISPLAY_LISTS=0` | Run `draw()` of every view on the way to a changed view in every frame, as before the recordings (to tell a stale drawing from another bug) | on | `src/api-impl-jni/widgets/WrapperWidget.c` |
| `ATL_TRANSPARENT_HUGE_PAGES=1` | Keep the system's transparent huge page setting instead of turning it off for the process | off | [Base cost](performance.md) |

`ATL_CHECK_JNI` and `ATL_RELOCATE_BOOT_IMAGE`, which this fork made opt-in
([base cost](performance.md)), are described in upstream's file.

# Installer and services

| Variable | Effect | Default | Details |
|---|---|---|---|
| `ATL_MAKE_FLATPAK=<file>` | Program that builds an app Flatpak from an APK | the installed `make-app-flatpak` (`flatpak/make-app.sh`) | [Installing apps](installing-apps.md) |
| `ATL_BINARY=<file>` | The `android-translation-layer` the installer and permission services start | the one installed with them | `src/installer-service/` |
