package android.hardware.camera2;

import java.nio.ByteBuffer;

/* src/api-impl-jni/camera: PipeWire cameras through GStreamer (docs/camera.md) */
final class AtlCameraNative {
	static {
		System.loadLibrary("translation_layer_camera");
	}

	private AtlCameraNative() {}

	/* per camera: serial, node name, description, location, rotation, largest width, height ("0": any) */
	static final int FIELDS = 7;

	static native String[] nativeEnumerate(boolean portal);

	/* 0 when the stream cannot be started */
	static native long nativeOpen(String serial, String name, int width, int height, boolean portal);

	/* the Camera portal: whether there is a camera, whether the user granted it, and asking */
	static native boolean nativePortalPresent();

	static native boolean nativePortalGranted();

	static native void nativePortalRequest();

	/* the next frame, 0 when none came in time; release with nativeReleaseFrame */
	static native long nativeFrame(long stream, long timeoutMs);

	static native boolean nativeFailed(long stream);

	static native void nativeClose(long stream);

	static native void nativeReleaseFrame(long frame);

	/* a reference to a SurfaceView's or TextureView's widget, and back */
	static native long nativeRefWidget(long widget);

	static native void nativeUnrefWidget(long ref);

	/* width x height 0: the frame's own size; rotation: clockwise degrees */
	static native boolean nativeRender(long frame, long ref, int width, int height, int rotation, boolean mirror);

	static native boolean nativeYuv(long frame, int width, int height, ByteBuffer y, ByteBuffer u, ByteBuffer v);

	static native boolean nativeRgba(long frame, int width, int height, ByteBuffer rgba);

	/* with orientation (clockwise degrees) in Exif; null on failure */
	static native byte[] nativeJpeg(long frame, int width, int height, int quality, int orientation);
}
