* **Camera: design and prior art** ([camera](../camera.md)).
  * Prior art: upstream has no camera2 backend (issue #47 closed without text; merge request !439 has NDK stubs only); no fork or branch looked at has camera work. GTK apps (libaperture) use the Camera portal with GStreamer's PipeWire elements; ATL does the same.
  * Container: PipeWire 1.0.5 with a `spa-node-factory` `videotestsrc` node is a usable virtual camera. WirePlumber 0.4 does not link the video stream there (the consumer waits in `paused` for a format); linking with `pw-link` works. `pipewiresink mode=provide` behaved the same.
  * Blocked hosts: `dl.google.com` (CameraX, Google Maven), `f-droid.org`, `gitlab.freedesktop.org`, `gitlab.gnome.org`.
