package android.hardware.camera2;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class CameraExtensionSession implements AutoCloseable {
	public static abstract class ExtensionCaptureCallback {
	}

	public static abstract class StateCallback {
	}
}
