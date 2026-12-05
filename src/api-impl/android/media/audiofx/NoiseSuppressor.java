package android.media.audiofx;

/* Not available: create() returns null, as AOSP does on a device without the effect. */
public class NoiseSuppressor extends AudioEffect {
	private NoiseSuppressor() {}

	public static boolean isAvailable() {
		return false;
	}

	public static NoiseSuppressor create(int audioSession) {
		return null;
	}
}
