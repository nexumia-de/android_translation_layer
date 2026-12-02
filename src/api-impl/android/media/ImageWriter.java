package android.media;

/* ATL never calls this; it exists so that app classes extending it load */
public class ImageWriter implements AutoCloseable {
	public interface OnImageReleasedListener {
		void onImageReleased(ImageWriter writer);
	}

	@Override
	public void close() {}
}
