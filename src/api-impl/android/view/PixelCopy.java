package android.view;

/* ATL never calls this; it exists so that app classes extending it load */
public final class PixelCopy {
	public static final int SUCCESS = 0;
	public static final int ERROR_UNKNOWN = 1;

	public interface OnPixelCopyFinishedListener {
		void onPixelCopyFinished(int copyResult);
	}
}
