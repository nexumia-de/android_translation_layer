package android.media;

/* ATL never calls this; it exists so that app classes extending it load */
public class ImageReader implements AutoCloseable {
	public interface OnImageAvailableListener {
		void onImageAvailable(ImageReader reader);
	}

	@Override
	public void close() {}
}
