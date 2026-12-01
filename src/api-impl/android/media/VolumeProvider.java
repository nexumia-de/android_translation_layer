package android.media;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class VolumeProvider {
	public static final int VOLUME_CONTROL_FIXED = 0;
	public static final int VOLUME_CONTROL_RELATIVE = 1;
	public static final int VOLUME_CONTROL_ABSOLUTE = 2;
	private final int controlType;
	private final int maxVolume;
	private int currentVolume;

	public VolumeProvider(int volumeControl, int maxVolume, int currentVolume) {
		this.controlType = volumeControl;
		this.maxVolume = maxVolume;
		this.currentVolume = currentVolume;
	}

	public final int getVolumeControl() {
		return controlType;
	}

	public final int getMaxVolume() {
		return maxVolume;
	}

	public final int getCurrentVolume() {
		return currentVolume;
	}

	public final void setCurrentVolume(int currentVolume) {
		this.currentVolume = currentVolume;
	}

	public void onSetVolumeTo(int volume) {}

	public void onAdjustVolume(int direction) {}
}
