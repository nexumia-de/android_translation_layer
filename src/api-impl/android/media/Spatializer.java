package android.media;

/* API 32: no spatial audio in ATL */
public class Spatializer {
	public interface OnSpatializerStateChangedListener {
		void onSpatializerEnabledChanged(Spatializer spat, boolean enabled);
		void onSpatializerAvailableChanged(Spatializer spat, boolean available);
	}

	public static final int SPATIALIZER_IMMERSIVE_LEVEL_OTHER = -1;
	public static final int SPATIALIZER_IMMERSIVE_LEVEL_NONE = 0;
	public static final int SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL = 1;

	public boolean isAvailable() { return false; }

	public boolean isEnabled() { return false; }

	public int getImmersiveAudioLevel() { return SPATIALIZER_IMMERSIVE_LEVEL_NONE; }

	public boolean canBeSpatialized(AudioAttributes attributes, AudioFormat format) { return false; }

	public void addOnSpatializerStateChangedListener(java.util.concurrent.Executor executor, OnSpatializerStateChangedListener listener) {}

	public void removeOnSpatializerStateChangedListener(OnSpatializerStateChangedListener listener) {}
}
