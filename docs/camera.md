---
type: Concept
title: Camera on PipeWire
description: How android.hardware.camera2 maps onto PipeWire cameras through GStreamer and the xdg-desktop-portal Camera portal - backend choice, object mapping, threading, formats, orientation, permission, tests and what is left out.
resource: ../src/api-impl/android/hardware/camera2
tags: [camera, camera2, camerax, pipewire, gstreamer, portal, permissions]
generated: { by: claude-code, at: 2027-01-02T00:00:00Z }
sources:
  - id: camera-portal
    resource: https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Camera.html
    title: xdg-desktop-portal, Camera portal
  - id: libcamera-android-rotation
    resource: https://github.com/libcamera-org/libcamera/blob/master/src/android/camera_device.cpp
    title: libcamera's Android HAL, sensor orientation from the Rotation property
  - id: pipewire-libcamera
    resource: https://github.com/PipeWire/pipewire/blob/1.6.2/spa/plugins/libcamera/libcamera-device.cpp
    title: PipeWire 1.6, api.libcamera.location and api.libcamera.rotation
  - id: camera2
    resource: https://developer.android.com/reference/android/hardware/camera2/package-summary
    title: Android developers, android.hardware.camera2
---

# Goal

Camera preview, QR scanning (frames to an app) and taking a photo, for
apps that use `android.hardware.camera2`, mostly through CameraX (ING:
photo transfer and QR codes).

# Prior art (checked 2027-01-02)

* Upstream ATL has no camera backend: `camera2` is stubs, issue #47
  ("virtual camera") is closed without text. Open merge request !439
  (and the closed !413) adds `libcamera2ndk.so` and `libmediandk.so` as
  NDK **stubs** that report no camera; nothing to build on for the Java
  API. No branch or fork looked at has camera work.
* Linux apps (GNOME Snapshot through libaperture) use the Camera portal
  for access and GStreamer's `pipewiredeviceprovider` and `pipewiresrc`,
  with the portal's PipeWire file descriptor. The same is done here.

# Backend: GStreamer on PipeWire

| Choice | For | Against |
|---|---|---|
| **GStreamer (`pipewiresrc`, `appsink`)**, chosen | Already linked; device list with formats, scaling, conversion and JPEG come with it; what libaperture does, so phone cameras are tried with it; the plugins are in the GNOME runtime | Needs the PipeWire and JPEG plugins at run time (without them: no camera) |
| `libpipewire` directly | Fewer layers | Format negotiation, conversion, scaling and JPEG to write or add |
| libcamera directly | Controls (focus, exposure) | Needs `/dev/video*` and `/dev/media*` in the sandbox; the engine gives apps no device access |
| V4L2 | none | The phone's cameras give raw sensor data without libcamera's software ISP |

In a Flatpak the only way to the camera is the portal:
`org.freedesktop.portal.Camera` asks the user once, then
`OpenPipeWireRemote` returns a connection that sees camera nodes only.
Generated app Flatpaks need **no new finish-arg** (portals are reachable
on the session bus) and get no PipeWire socket. Outside a sandbox, and
where no portal answers (tests), ATL connects to the session's PipeWire.

# Mapping

| Android | Here |
|---|---|
| camera id | `"0"` the first camera on the back, `"1"` the first on the front, then the others; by `api.libcamera.location`, else by the description |
| `LENS_FACING` | the same; unknown location: `EXTERNAL` |
| `SENSOR_ORIENTATION` | `(360 - api.libcamera.rotation) % 360`, as libcamera's Android HAL does; without the property: 90 back, 270 front, 0 external |
| `INFO_SUPPORTED_HARDWARE_LEVEL` | `LIMITED` (`EXTERNAL` for an external camera) |
| `SCALER_STREAM_CONFIGURATION_MAP` | the camera's largest size and the common sizes below it; ATL scales and crops, so each size is offered for every output |
| `CameraDevice` + `CameraCaptureSession` | one pipeline `pipewiresrc ! decodebin ! appsink` that runs only while the session has a request |
| `CaptureRequest` targets | each frame is converted for each target (`GstVideoConverter`: centre crop, scale, format) |
| `Surface` of a `SurfaceView` or `TextureView` | the frame as the widget's texture, turned by the sensor orientation, mirrored for the front camera, as Android's preview surfaces are |
| `ImageReader` `YUV_420_888` | planes in direct `ByteBuffer`s, in sensor orientation |
| `ImageReader` `JPEG` | `jpegenc`, in sensor orientation, `JPEG_QUALITY` applied, `JPEG_ORIENTATION` written as Exif; no other Exif tags (no `JPEG_GPS_LOCATION`, time or thumbnail) |
| `SurfaceTexture` of the app's own GL context | frames are dropped (see below) |

CameraX (`camera2.pipe`) asks `DevicePolicyManager.getCameraDisabled`
first. Without the service its start fails at once; with an answer and
**no** camera it never ended, and ING, which waits for it on the main
thread, froze. So `getSystemService("device_policy")` answers only when
there is a camera, and is `null` otherwise.

# Threading

* `getCameraIdList` and `getCameraCharacteristics` block for at most a
  few seconds and are cached; device changes come through
  `AvailabilityCallback`.
* One Java thread per open camera pulls frames from `appsink` and fills
  the request's targets. It never runs app code: `StateCallback`,
  `CaptureCallback` and `OnImageAvailableListener` are posted to the
  app's `Handler` or `Executor`.
* Widget textures are set on GTK's main thread.
* A camera that gives no frame ends in `onError(ERROR_CAMERA_DEVICE)`.
  No portal, no PipeWire, no plugin or no permission: an empty camera
  list or a failed open, never a wait.

# Resolution

The camera runs at the mode nearest to the largest preview or analysis
target of the session (`AtlCaptureSession.streamSize`). A still capture
with a larger JPEG target restarts the stream at that size, drops the
first frames so exposure and white balance settle, takes the shot and
goes back: running the software ISP at full size all the time costs too
much. The preview stands still for that moment.

Buffers are copied out of PipeWire (`pipewiresrc always-copy=true`):
without it, reading a held sample crashed with the memory unmapped.

# Permission

In an app Flatpak the portal decides:

* `requestPermissions` calls `AccessCamera`, which asks the user the
  first time; the portal keeps the answer per app.
* `checkSelfPermission` asks for a PipeWire connection
  (`OpenPipeWireRemote`) and closes it: the portal has no query, and
  refuses the connection without a dialog when the app has no grant.
* Enumeration and every stream use a new connection from the portal.
* Before the grant, where the portal says a camera is present
  (`IsCameraPresent`), ATL lists a back camera `"0"` and a front camera
  `"1"` with default characteristics, because Android lists cameras
  without the permission and apps look before they ask. This is a guess:
  a device with other cameras shows them only after the grant.
  `openCamera` throws `SecurityException`.

Outside a Flatpak only `ATL_UGLY_ENABLE_CAMERA=1` grants the permission,
like location and microphone; ATL then connects to the session's
PipeWire. `ATL_CAMERA_PORTAL=1` uses the portal outside a Flatpak too
(tests; for an unsandboxed program the portal's answer depends on its
permission store).

A legacy app (target SDK below 23) never calls `requestPermissions`, so
nothing asks for it yet.

# Tests

There is no camera in CI or in a cloud session. `tests/camera/` (suite
`camera` of `meson test`, skipped without cage or PipeWire) starts an own
PipeWire with two `videotestsrc` nodes that have the properties of
libcamera cameras, and runs an instrumentation APK in ATL: camera list,
`ImageReader` frames, single captures, JPEG stills larger than the
preview, a `TextureView` preview turned by
the sensor orientation, and a `SurfaceView`. The app's code path is the
same as with a real camera. Two further runs go through a mock of the
Camera portal (`tests/camera/mock-portal.c`), once allowing and once
denying, with the session's PipeWire out of reach except through the
portal's connection. A `pw-link` loop stands in for the session manager
(Ubuntu 24.04's WirePlumber 0.4 did not link video streams in the
container). Behaviour that needs no permission is also tested in the
conformance tests, which run on Android too.

CameraX itself is tried in CI only (its libraries come from Google's
Maven repository, which cloud sessions cannot reach):
`tests/camerax-app` binds preview, analysis and capture with CameraX
1.6.2, and `tools/ci-smoke/camera.sh` runs it in the engine Flatpak of
the "App smoke test" job, with a `SurfaceView` and a `TextureView`
preview, against the same virtual cameras.

# Out of scope

* the old `android.hardware.Camera` API and the NDK camera API
* video recording (needs a `MediaCodec` or `MediaRecorder` encoder for camera surfaces)
* torch and flash, focus, exposure and white balance control, zoom
* a `SurfaceTexture` the app reads with OpenGL (`updateTexImage`), which
  needs the frames as GL textures in the app's context: CameraX effects
  and stream sharing, some own QR scanners
* RAW, reprocessing, two cameras at once
