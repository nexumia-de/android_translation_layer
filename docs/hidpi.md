---
type: Reference
title: Apps at the output's resolution (HiDPI)
description: How ATL gives apps the output's scale as their display density and draws them at the output's full resolution: the scaled window box, app pixels versus GTK pixels, GTK-styled widgets, popups, ATL_SCALE, how it was checked and what is left.
tags: [display, density, hidpi, rendering, gtk]
generated: { by: claude-code, at: 2026-12-08T23:30:00+01:00 }
---

# Problem

Until 2026-12-08 ATL ran every app at density 1 (160 dpi, `mdpi`): one
Android pixel was one GTK (logical) pixel. On a phone at 300 % (Fairphone 6,
1116x2484 at scale 3) GTK drew text and widgets sharp, but everything an
app rendered into pixels was rendered at a third of the resolution and
scaled up by three: `SurfaceView`/`TextureView` buffers (CoMaps' map and
its labels, AusweisApp's whole Qt interface), bitmaps (`mdpi` resources),
`Canvas` drawings. Upstream report:
[#54](https://gitlab.com/android_translation_layer/android_translation_layer/-/issues/54).

# How it works

* **Density.** The density scale is the output's scale
  (`gdk_monitor_get_scale` of the first monitor), rounded to a whole dpi:
  `atl_display_scale()` in `src/api-impl-jni/widgets/atl_rotate_box.c`.
  Main sets `Display.scale` and `DisplayMetrics.DENSITY_DEVICE` from it
  before app code runs, and `Context.sys_config.densityDpi` gets it, so
  resources are selected for it (`xxhdpi` at 3) and `dp` units become
  `scale` pixels, as on an Android phone with that screen.
* **Window size.** `Display.window_width/height` stay in GTK (logical)
  pixels, which are `dp`; they give `Configuration.screenWidthDp` and
  friends. `Display.pixelWidth()/pixelHeight()` (width times scale) give
  `DisplayMetrics.widthPixels`, `Display.getWidth()`, `getSize()`,
  `Display.Mode` and the metrics `Resources` gets on a resize.
* **The window's box.** `AtlRotateBox` already held the window's content
  (activities and dialogs) to turn it for landscape. It now lays its child
  out at its size times the scale and draws it with a transform scaled
  down by the scale, so the whole view tree is in the app's pixels and
  reaches the output at its full resolution. GTK maps input through the
  same transform. The GL buffers of `SurfaceView`/`TextureView` follow
  the widget size and so get the full resolution without a change.
* **Coordinates.** Raw coordinates of touch, hover and scroll events,
  `View.getGlobalVisibleRect`/`getLocationOnScreen` and the x/y of
  `WindowManager.addView` are app pixels relative to the box's content
  (`atl_compute_app_point`), no longer surface coordinates.
  `getWindowVisibleDisplayFrame` and the fullscreen size are multiplied
  by the scale.
* **Popups.** A `PopupWindow` is a `GtkPopover`, its own surface outside
  the window's box: its content gets its own box; offsets and size
  requests are divided by the scale, the measured size multiplied.
* **GTK-styled widgets.** `CheckBox`, `RadioButton`, the `CompoundButton`
  switch, `ProgressBar`, `SeekBar`, `DatePicker` and `TimePicker` are GTK
  widgets whose sizes come from the GTK theme in GTK pixels; in the box
  they would be a third of their size. Their wrapper shows them enlarged
  by the scale (`WrapperWidget.child_zoom`,
  `wrapper_widget_zoom_gtk_child`); a padding the app sets on them is
  divided by it. Widgets whose text size comes from the app (`TextView`,
  `Button`, `EditText`) are not enlarged.
* **WebView.** The `WebKitWebView` keeps GTK's size and is enlarged by the
  scale like the GTK-styled widgets (`child_zoom`), so a page's CSS pixels
  are `dp` and `devicePixelRatio` is the density, as in Android's WebView.
  Laid out in app pixels (2026-12-08 to 12-09) a page was three times as
  wide as on a phone and a third of the size (Doctolib: `innerWidth` 1116,
  a desktop layout), and WebKit drew nine times the pixels. `wrap_content`
  is the page height times the density.
* **Text sizes.** `TextView.setTextSize(float)` takes `sp`, as on Android;
  ATL took pixels, which at density 1 made no difference.
* **ATL's style sheet.** Its `px` values (dialog card, margins) are
  multiplied by the scale when it is loaded (`load_stylesheet` in
  `main.c`).
* **Install-time icons** were already sharp: see
  [installing apps](installing-apps.md#opening-an-apk-file).

`ATL_SCALE=<factor>` overrides the scale; `ATL_SCALE=1` gives the old
behaviour. The scale is read once at start; moving the window to an
output with another scale needs a restart of the app.

# Checked

Headless cage at the phone's mode (1116x2484, scale 3), host build from
the build directory, empty data dirs (2026-12-08), each also with
`ATL_SCALE=1` for comparison:

* CoMaps (World map files only): map, labels and buttons sharp; dialog
  width correct (was a third, `getWindowVisibleDisplayFrame`); taps
  (Close, zoom) and a drag work.
* AusweisApp (Qt in a `SurfaceView`): whole setup page sharp, same layout.
* F-Droid (main page, settings), DB Navigator (cookie page identical to
  scale 1), Bitwarden, DHL, WhatsApp (language sheet with GTK check boxes
  at their size), Discord, Aurora Store: same layout as before, sharp.
* Voi and Duolingo end with SIGSEGV after the first
  `eglCreateWindowSurface` in the host build on the phone, also with
  `ATL_SCALE=1` (known, see [development environment](dev-environment.md));
  to be checked with the engine Flatpak.
* `meson test`: conformance 44 of 45 passed (one known failure), as
  before.

# Left / watch

* CoMaps at scale 3 shows a few one-pixel light lines across the map
  (inside its GL image, not in ATL's widgets); not seen at scale 1, where
  the blur hid them. Not analysed: compare with real map data and with
  CoMaps on Android.
* Not tested: an activity turned for landscape (rotation and scale in one
  transform), `PopupWindow` content, `DatePicker`/`TimePicker`, the
  `ATL_DIRECT_EGL` subsurface path, `ATLKeyboardDialog` (its own window).
* `EditText`'s caret and GTK scrollbars are one GTK pixel thin, a third
  of before.
* Fractional scales (e.g. 2.5) are used as they are; not tested.
