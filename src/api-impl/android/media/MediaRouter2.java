package android.media;

/* ATL never calls this; it exists so that app classes extending it load */
public final class MediaRouter2 {
	public static abstract class RouteCallback {
		public void onRoutesUpdated(java.util.List routes) {}
	}

	public static abstract class TransferCallback {
	}

	public static abstract class ControllerCallback {
	}
}
