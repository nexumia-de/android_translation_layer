package android.media.projection;

/* ATL never calls this; it exists so that app classes extending it load */
public final class MediaProjection {
	public static abstract class Callback {
		public void onStop() {}
	}
}
