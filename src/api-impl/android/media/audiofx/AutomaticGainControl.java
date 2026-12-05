package android.media.audiofx;

/* Not available: create() returns null, as AOSP does on a device without the effect. */
public class AutomaticGainControl extends AudioEffect {
	private AutomaticGainControl() {}

	public static boolean isAvailable() {
		return false;
	}

	public static AutomaticGainControl create(int audioSession) {
		return null;
	}
}
