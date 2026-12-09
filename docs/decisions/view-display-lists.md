---
type: Decision Record
title: A view's draw() is recorded once and replayed
description: Accepted - the wrapper widget keeps what a view's draw() appended and shows it again until that view is invalidated, with the nodes of the widgets drawn inside it replaced by their current ones; what invalidates a recording and what does not.
tags: [decision, drawing, performance, gtk, view, compose]
status: accepted
generated: { by: claude-code, at: 2026-12-09T14:00:00Z }
sources:
  - id: android-hwaccel
    resource: https://developer.android.com/topic/performance/hardware-accel#model
    title: Android developers, hardware acceleration - the drawing model with display lists
  - id: gtk-queue-draw
    resource: https://docs.gtk.org/gtk4/method.Widget.queue_draw.html
    title: GTK, gtk_widget_queue_draw()
---

# Status

Accepted with issue #285 (2026-12-09). Implemented in
`src/api-impl-jni/widgets/WrapperWidget.c` (`wrapper_widget_snapshot()`,
`wrapper_widget_record()`, `wrapper_widget_replay()`) and
`src/api-impl-jni/graphics/node_patch.c`.

# Context

A view whose class has its own `onDraw()`, `draw()` or `dispatchDraw()`
is drawn by calling its Java `draw()` from the snapshot function of its
wrapper widget. GTK keeps the render node of a widget that was not
queued for drawing, but `gtk_widget_queue_draw()` also drops the nodes of
all ancestors.[^gtk-queue-draw] So one view that changes in every frame
(a `TextureView` with an animation, a progress indicator, a blinking
cursor) made every ancestor run its Java `draw()` in every frame.

Android does not: a view's drawing is recorded into a display list, and
an invalidation marks the view itself as invalid and its ancestors only
as dirty. The ancestors keep their display lists; only the invalidated
view records again.[^android-hwaccel] Apps are written for that
contract: whatever changes a view's drawing calls `invalidate()` on it.

# Decision

The wrapper keeps what `draw()` appended:

- `draw()` runs with a snapshot of its own. The result is one render
  node, `draw_node`.
- The widgets that `draw()` snapshots (the background widget, the content
  widget with the children in it, single children through
  `ViewGroup.drawChild()`) go through `wrapper_widget_snapshot_child()`.
  Each is snapshotted on its own, its node is appended to the recording
  and remembered in `draw_children`.
- When GTK asks the wrapper for a snapshot again and the view was not
  invalidated, each of those widgets is snapshotted again. GTK returns
  the kept node of a widget that did not change, so this is cheap. Then
  the old nodes in the recording are replaced by the new ones
  (`atl_node_patch_apply()`, the same code Compose's `RenderNode` layers
  use), and the result is appended.

A view below a changed view is not touched at all (GTK's own cache); a
view above it replaces one node in its recording; only the changed view
runs Java code.

# What invalidates a recording

`draw()` runs again when:

| Cause | Where |
|---|---|
| `View.invalidate()` and everything that calls it (`invalidateDrawable`, `scrollTo`, `setClipToOutline`, `setOutlineProvider`, `invalidateOutline`, the setters of the framework's views) | `wrapper_widget_queue_draw()` |
| `requestLayout()` on the view (what it draws may depend on its layout) | `native_requestLayout` |
| A child was added or removed (a parent that draws its children one by one has to draw the new list) | `native_addView`, `native_removeView` |
| The background widget or the content widget was created or removed | `wrapper_widget_set_background()`, `wrapper_widget_set_child()` |
| The view's size or the scale factor of its window changed | compared in `wrapper_widget_replay()` |
| A widget drawn inside drew nothing and now draws something, or the other way round; or it was unparented | `wrapper_widget_replay()` |
| A widget drawn inside is not in the recording (GTK left it out as invisible, or it is below a node type the patch does not rebuild) and its bounds changed | `wrapper_widget_replay()` |
| The parent draws the view through `drawChild()` (kept from before: Compose does not always invalidate such a child) | `native_drawChild` |

What does not, as on Android: an invalidation of a descendant; alpha,
translation, scale, rotation and visibility (GTK applies them outside of
the view's snapshot function); a child that moved (its position is part
of its own node, which is taken again at every replay); a background
drawable that changed (the background widget is one of the widgets drawn
inside).

# Cases looked at

- `setWillNotDraw()`: ATL calls `draw()` for every view with its own
  drawing methods, whatever the flag says; unchanged.
- A view drawn into a bitmap by the app (`view.draw(bitmapCanvas)`): goes
  through GTK's snapshot of the widget and so through the recording. A
  view that draws itself this way from inside its own `draw()` is drawn
  without recording.
- `dispatchDraw()` overrides that draw between children: each
  `drawChild()` is one entry of `draw_children`, in order, and the
  drawing between them is part of `draw_node`.
- Clipping, canvas transforms, layers and color filters around a child:
  the child's node is found below container, transform, clip, rounded
  clip, opacity, color matrix, blur, shadow, mask, blend, fill, stroke,
  cross-fade and debug nodes. Below anything else the replay fails and
  the view draws as before the recordings.
- Compose: `AndroidComposeView` is invalidated by Compose itself when a
  layer changed and then draws again, as on Android; its layers are
  `RenderNode`s with their own recordings. The views above it replay.
- HiDPI (`AtlRotateBox`, scale 3): the recording is in the view's own
  coordinates; a change of the scale factor records again.
- `LAYER_TYPE_SOFTWARE`: not implemented in ATL, nothing to keep.

# Measured

Duolingo's home screen (`ATL_DRAW_STATS=1`): `FragmentContainerView` and
`ConstraintLayout` replay 61 times per second with no failed replay;
`AndroidComposeView` below them still draws in every frame, because
Compose invalidates it. The two ancestors were 0.3 ms of a 4.1 ms pass,
so the gain on that screen is small
([performance, section 13](../performance.md)). The gain is for views
above something that changes without Compose in between: a list above a
progress indicator, a screen above a blinking cursor or a video.

# Consequences

- A view of the framework (`api-impl`) that draws in Java and changes
  what it draws without calling `invalidate()` now shows stale pixels.
  On Android the same code would too; the framework's setters have to
  invalidate as Android's do.
- `ATL_VIEW_DISPLAY_LISTS=0` draws as before, to tell such a case from
  another bug; `ATL_DRAW_STATS=1` prints per class how often `draw()` ran
  and how often the recording was used
  ([environment variables](../environment-variables.md)).
- The conformance tests `ViewRedrawTest` pin the contract (invalidate of
  a child, of a parent, alpha and translation, scroll, an added child);
  they pass on Android.

[^android-hwaccel]: Android developers, [hardware acceleration - the drawing model with display lists](https://developer.android.com/topic/performance/hardware-accel#model).
[^gtk-queue-draw]: GTK, [gtk_widget_queue_draw()](https://docs.gtk.org/gtk4/method.Widget.queue_draw.html).
