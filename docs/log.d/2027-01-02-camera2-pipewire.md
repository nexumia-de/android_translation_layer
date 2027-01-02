* **camera2 on PipeWire: list, preview and frames** ([camera](../camera.md)).
  * `CameraManager` lists PipeWire cameras, sessions fill `ImageReader` (YUV, RGBA, private) and the preview widgets of `SurfaceView`/`TextureView`; only with `ATL_UGLY_ENABLE_CAMERA=1`. `SurfaceHolder.setFixedSize` works, `android.util.Size` is a value.
  * Dead ends: `GstVideoConverter` refuses different frame rates (returns `NULL`); holding a `pipewiresrc` sample without `always-copy=true` crashed with its memory unmapped.
  * Tested against virtual `videotestsrc` cameras (`meson test camera`). Not run: CameraX (not downloadable in the cloud), a real camera, a Flatpak.
  * Missing: JPEG capture, the Camera portal, frames into an app's own `SurfaceTexture`.
