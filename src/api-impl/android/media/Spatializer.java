package android.media;

/* ATL never calls this; it exists so that app classes extending it load */
public class Spatializer {
	public interface OnSpatializerStateChangedListener {
		void onSpatializerEnabledChanged(Spatializer spat, boolean enabled);
		void onSpatializerAvailableChanged(Spatializer spat, boolean available);
	}
}
