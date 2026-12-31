---
type: Decision Record
title: A SurfaceView buffer is one dmabuf texture, handed back by reference count
description: Accepted - every buffer of a SurfaceView or TextureView is exported once as a dmabuf and shown through one long-lived GdkTexture; the buffer returns to the app when GTK holds no reference to it (toggle reference); the frame is shown when its sync file is signalled; Android's opaque formats; what graphics offload does and does not do on this phone.
tags: [decision, drawing, performance, gtk, surfaceview, textureview, dmabuf, offload]
status: accepted
generated: { by: claude-code, at: 2026-12-10T01:00:00Z }
sources:
  - id: gtk-offload
    resource: https://docs.gtk.org/gtk4/class.GraphicsOffload.html
    title: GTK, GtkGraphicsOffload
  - id: gtk-dmabuf
    resource: https://docs.gtk.org/gdk4/class.DmabufTextureBuilder.html
    title: GTK, GdkDmabufTextureBuilder
  - id: gobject-toggle
    resource: https://docs.gtk.org/gobject/method.Object.add_toggle_ref.html
    title: GObject, g_object_add_toggle_ref()
  - id: android-textureview
    resource: https://developer.android.com/reference/android/view/TextureView#setOpaque(boolean)
    title: Android, TextureView.setOpaque()
  - id: android-surfaceview
    resource: https://developer.android.com/reference/android/view/SurfaceView
    title: Android, SurfaceView (the surface is behind the window, which punches a hole)
---

# Status

Accepted with issue #286 (2026-12-10). Implemented in
`src/libandroid/egl.c` (`buffer_export_dmabuf()`, `buffer_texture()`,
`buffer_texture_toggled()`, `buffer_fence()`, `queue_texture()`) and
`src/api-impl-jni/widgets/android_view_SurfaceView.c`. Read against GTK
4.22.5, the GTK of the GNOME 50 runtime the app Flatpaks use.

# Context

An app renders a `SurfaceView` or `TextureView` with EGL into buffers ATL
owns (GL textures behind framebuffers, four for a `TextureView`, three
for a `SurfaceView`). Before, every swapped frame became a new
`GdkGLTexture`, and the buffer went back to the app from the texture's
destroy callback. GTK's renderer keeps the GPU image of a texture per
texture object (`gsk/gpu/gskgpucache.c`): with the Vulkan renderer each
frame was exported from GL as a dmabuf, imported into Vulkan
(`gsk_vulkan_frame_upload_texture()`) and collected later
(`GSK_DEBUG=cache`: a pre-frame collection every few frames with three
dead window-sized textures on Duolingo's home screen).

The widget has been wrapped in a `GtkGraphicsOffload` since before this
decision, so GTK already tried to hand frames to the compositor as a
subsurface: GL textures are exported as a dmabuf at every attach
(`gdk/wayland/gdksubsurface-wayland.c`), dmabuf textures are attached
as they are.

# Decision

- **One texture per buffer allocation.** The app's thread exports the
  buffer's `EGLImage` once per allocation
  (`EGL_MESA_image_dma_buf_export`); the main thread wraps it in one
  `GdkDmabufTexture` the first time the allocation is shown and keeps
  it. Without the extension, or when GTK refuses the format, the
  `EGLImage` is imported into a GL texture in GDK's contexts (the old
  path), again for every frame: GTK's Vulkan renderer copies a GL
  texture once per texture object, so a kept one showed its first frame
  for good (found without a GPU, see
  [the CI smoke test](../ci-smoke-test.md)). An export that reports
  success without a file descriptor (llvmpipe) counts as failed.
- **The buffer goes back by reference count.** The surface holds a
  toggle reference[^gobject-toggle] on each texture. When every other
  reference is gone (the widget, render nodes, a GPU frame that still
  samples it, the `wl_buffer` of an offloaded subsurface until the
  compositor releases it), the buffer is free. GTK's GPU image holds a
  reference to its texture only while a frame uses the image
  (`gsk_gpu_image_toggle_ref_texture()`), so this is the same moment
  the destroy callback marked before.
- **The frame is shown when the GPU has finished it.** GTK waits for the
  producer of a dmabuf only when it imports it (the sync file taken in
  `gsk_vulkan_image_new_for_dmabuf()`), which now happens once per
  buffer. The app's thread therefore makes a sync file after each frame
  (`EGL_ANDROID_native_fence_sync`) and the main loop shows the frame
  when it is readable. A blocking `eglClientWaitSync()` on the main
  thread was tried first: on Duolingo's home screen it blocked the main
  thread for 1.1 s of every 5 s (up to 16 ms at once). Without the
  extension the blocking wait is used.
- **GTK treats a texture as immutable.** That holds where it matters:
  GTK never reads a buffer while the app renders into it (the buffer is
  not free while GTK holds the texture), the GPU image GTK keeps is the
  imported dmabuf itself (`GDK_DEBUG=dmabuf` on Duolingo's home
  screen: one "Vulkan uploaded … dmabuf" import per texture, no
  download, no import per frame), and two frames in a row are always
  two different texture objects (the shown buffer is not free), so
  GTK's diff damages the widget as for any new texture.
- **Android's opaque formats.** A `TextureView` is opaque until
  `setOpaque(false)`[^android-textureview]; a `SurfaceView` is opaque
  unless its holder's format has alpha (`setFormat`). An opaque view
  gets a texture without alpha (the same memory as `XBGR8888`). A
  translucent `SurfaceView` lies below the window on
  Android[^android-surfaceview] and shows black where it is transparent:
  the offload widget gets a black background
  (`gtk_graphics_offload_set_black_background()`), except after
  `setZOrderOnTop(true)` or `setZOrderMediaOverlay(true)`, where it
  blends with the window as before. Both let GTK put the subsurface
  below the window when something is drawn over the view.
- **`TextureView.getBitmap()`** reads the frame from the texture the
  widget holds (`gdk_texture_downloader`), so it does not depend on
  whether GTK drew the frame or the compositor shows it. It returned an
  empty bitmap before.

# What graphics offload does on this phone

GTK decides per frame (`GDK_DEBUG=offload` prints why). Measured with
empty data in a headless cage at 1116x2484, scale 3:

| App | Before | After |
|---|---|---|
| AusweisApp (Qt, whole UI in one `SurfaceView`, translucent format) | offloaded above the window, the GL texture exported at every attach | offloaded above, or below with a black background when a popup overlaps; the dmabuf attached as it is |
| CoMaps (map in a `SurfaceView`, buttons over it) | not offloaded: "Non-opaque texture below" | offloaded below the window (opaque) |
| Duolingo home screen (owner's data, five Rive `TextureView`s, transparent) | not offloaded | not offloaded, unchanged |

Duolingo's views cannot be offloaded with any texture type: each is
transparent and has Compose content drawn over it (a subsurface with
alpha must lie above the window), one is partly clipped by the scrolled
list, and one sits at a fractional position (141, 311.667): the
subsurface protocol takes whole logical pixels, and ATL lays out in
device pixels at scale 3 (HiDPI). Android composes these views in the
app's own GPU pass too.

Screenshots of the cage (`grim`, wlr-screencopy) show offloaded
subsurfaces: AusweisApp's screenshot is the same before and after.

# Consequences

- GTK's texture cache no longer sees window-sized textures die and come
  back with every frame; what still dies per frame on Duolingo's home
  screen are small bitmaps drawn by Compose (issue #289).
- A frame reaches the screen a few milliseconds later than before
  (mean 3.5 ms, the time the GPU needs for it); GTK did that wait on the
  GPU side before.
- Offload works only where GTK allows it: opaque content, or translucent
  content with nothing drawn over it, not clipped, at whole logical
  pixels. A view at a fractional position (HiDPI) is drawn by GTK as
  before.
- An app that rendered transparent pixels into a `SurfaceView` without
  asking for a translucent format, or into a `TextureView` without
  `setOpaque(false)`, now gets black there, as on Android.
- Not implemented, as before: `TextureView.setTransform()`, a
  `SurfaceView` on top covering the views drawn after it, `PixelCopy`.

[^gtk-offload]: GTK, [GtkGraphicsOffload](https://docs.gtk.org/gtk4/class.GraphicsOffload.html).
[^gtk-dmabuf]: GTK, [GdkDmabufTextureBuilder](https://docs.gtk.org/gdk4/class.DmabufTextureBuilder.html).
[^gobject-toggle]: GObject, [g_object_add_toggle_ref()](https://docs.gtk.org/gobject/method.Object.add_toggle_ref.html).
[^android-textureview]: Android, [TextureView.setOpaque()](https://developer.android.com/reference/android/view/TextureView#setOpaque(boolean)): "The content is assumed to be opaque by default."
[^android-surfaceview]: Android, [SurfaceView](https://developer.android.com/reference/android/view/SurfaceView): the surface is Z ordered behind the window, which punches a hole to show it.
