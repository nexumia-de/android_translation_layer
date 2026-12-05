package android.media.audiofx;

/* Not available: create() returns null, as AOSP does on a device without the effect. */
public class AcousticEchoCanceler extends AudioEffect {
	private AcousticEchoCanceler() {}

	public static boolean isAvailable() {
		return false;
	}

	public static AcousticEchoCanceler create(int audioSession) {
		return null;
	}
}
