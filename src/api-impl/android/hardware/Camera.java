package android.hardware;

public class Camera {

	public interface PreviewCallback {}

	public interface AutoFocusCallback {}

	public interface ErrorCallback {}

	public static int getNumberOfCameras() { return 0; }

	public static Camera open() {
		return null;
	}

	public static Camera open(int cameraId) {
		return null;
	}

	public void setErrorCallback(ErrorCallback callback) {}

	public interface PictureCallback {
		void onPictureTaken(byte[] data, Camera camera);
	}

	public interface ShutterCallback {
		void onShutter();
	}

	public interface OnZoomChangeListener {
		void onZoomChange(int zoomValue, boolean stopped, Camera camera);
	}
}
