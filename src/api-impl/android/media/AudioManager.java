package android.media;

import android.os.Handler;

public class AudioManager {
	public static final String PROPERTY_OUTPUT_FRAMES_PER_BUFFER = "android.media.property.OUTPUT_FRAMES_PER_BUFFER";
	public static final String PROPERTY_OUTPUT_SAMPLE_RATE = "android.media.property.OUTPUT_SAMPLE_RATE";

	public static final int STREAM_MUSIC = 0x3;

	private native void nativeSetStreamVolume(int volume);

	public boolean isBluetoothA2dpOn() {
		return false;
	}

	public String getProperty(String name) {
		switch (name) {
			case PROPERTY_OUTPUT_FRAMES_PER_BUFFER:
				return "256"; // FIXME arbitrary
			case PROPERTY_OUTPUT_SAMPLE_RATE:
				return "44100"; // FIXME arbitrary
			default:
				System.out.println("AudioManager.getProperty: >" + name + "< not handled");
				return "";
		}
	}

	public interface OnAudioFocusChangeListener {
		void onAudioFocusChange(int focusChange);
	}

	public static final int AUDIOFOCUS_NONE = 0;
	public static final int AUDIOFOCUS_GAIN = 1;
	public static final int AUDIOFOCUS_GAIN_TRANSIENT = 2;
	public static final int AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK = 3;
	public static final int AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE = 4;

	public static final int AUDIOFOCUS_LOSS = -1 * AUDIOFOCUS_GAIN;
	public static final int AUDIOFOCUS_LOSS_TRANSIENT = -1 * AUDIOFOCUS_GAIN_TRANSIENT;
	public static final int AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK = -1 * AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK;

	public static final int AUDIOFOCUS_FLAG_DELAY_OK = 1 << 0;
	public static final int AUDIOFOCUS_FLAG_PAUSES_ON_DUCKABLE_LOSS = 1 << 1;
	public static final int AUDIOFOCUS_FLAG_LOCK = 1 << 2;

	public static final int AUDIOFOCUS_REQUEST_FAILED = 0;
	public static final int AUDIOFOCUS_REQUEST_GRANTED = 1;
	public static final int AUDIOFOCUS_REQUEST_DELAYED = 2;

	public static final int GET_DEVICES_INPUTS = 0x0001;
	public static final int GET_DEVICES_OUTPUTS = 0x0002;
	public static final int GET_DEVICES_ALL = GET_DEVICES_OUTPUTS | GET_DEVICES_INPUTS;

	public int getRingerMode() {
		return 0;
	}

	public int getStreamVolume(int streamType) {
		return 0; // arbitrary, shouldn't matter too much?
	}

	public int getStreamMaxVolume(int streamType) {
		return 100;
	}

	public int requestAudioFocus(OnAudioFocusChangeListener listener, int streamType, int durationHint) {
		return /*AUDIOFOCUS_REQUEST_GRANTED*/ 1;
	}

	public int abandonAudioFocus(OnAudioFocusChangeListener listener) {
		return /*AUDIOFOCUS_REQUEST_GRANTED*/ 1;
	}

	public int requestAudioFocus(AudioFocusRequest focusRequest) {
		if (focusRequest == null) {
			throw new NullPointerException("Illegal null AudioFocusRequest");
		}
		return AUDIOFOCUS_REQUEST_GRANTED;
	}

	public int abandonAudioFocusRequest(AudioFocusRequest focusRequest) {
		if (focusRequest == null) {
			throw new IllegalArgumentException("Illegal null AudioFocusRequest");
		}
		return AUDIOFOCUS_REQUEST_GRANTED;
	}

	public static boolean isHapticPlaybackSupported() {
		return false;
	}

	public static boolean isOffloadedPlaybackSupported(AudioFormat format, AudioAttributes attributes) {
		return false;
	}

	public static int getPlaybackOffloadSupport(AudioFormat format, AudioAttributes attributes) {
		return 0; // PLAYBACK_OFFLOAD_NOT_SUPPORTED
	}

	public static int getDirectPlaybackSupport(AudioFormat format, AudioAttributes attributes) {
		return 0; // DIRECT_PLAYBACK_NOT_SUPPORTED
	}

	public int getStreamMinVolume(int streamType) {
		return 0;
	}

	public String getParameters(String keys) {
		return "";
	}

	public boolean isWiredHeadsetOn() {
		return false;
	}

	public void setStreamVolume(int streamType, int index, int flags) {
		nativeSetStreamVolume(index);
	}

	public boolean isStreamMute(int streamType) {
		return false;
	}

	public boolean isMusicActive() {
		return false;
	}

	public void setSpeakerphoneOn(boolean on) {}

	public boolean isSpeakerphoneOn() {
		return false;
	}

	public void setBluetoothScoOn(boolean on) {}

	public boolean isBluetoothScoAvailableOffCall() {
		return false;
	}

	public boolean isBluetoothScoOn() {
		return false;
	}

	public void stopBluetoothSco() {}

	public void setMode(int mode) {}

	public int getMode() {
		return /*MODE_NORMAL*/ 0;
	}

	public boolean isMicrophoneMute() {
		return false;
	}

	public void setMicrophoneMute(boolean on) {
		System.out.println("AudioManager.setMicrophoneMute(" + on + ")");
	}
	public void unloadSoundEffects() {}

	public int generateAudioSessionId() {
		return 0;
	}

	public AudioDeviceInfo[] getDevices(int mode) {
		return new AudioDeviceInfo[0];
	}

	public void registerAudioDeviceCallback(AudioDeviceCallback callback, Handler handler) {}

	public void unregisterAudioDeviceCallback(AudioDeviceCallback callback) {}

	public void playSoundEffect(int effectType) {}

	public void playSoundEffect(int effectType, float volume) {}

	public static abstract class AudioPlaybackCallback {
		public void onPlaybackConfigChanged(java.util.List configs) {}
	}

	public static abstract class AudioRecordingCallback {
		public void onRecordingConfigChanged(java.util.List configs) {}
	}

	public interface OnCommunicationDeviceChangedListener {
		void onCommunicationDeviceChanged(AudioDeviceInfo device);
	}

	public interface OnModeChangedListener {
		void onModeChanged(int mode);
	}

	/* no playback, recording or communication devices are reported to apps (Instagram registers these at start) */
	public void registerAudioPlaybackCallback(AudioPlaybackCallback cb, Handler handler) {}
	public void unregisterAudioPlaybackCallback(AudioPlaybackCallback cb) {}
	public void registerAudioRecordingCallback(AudioRecordingCallback cb, Handler handler) {}
	public void unregisterAudioRecordingCallback(AudioRecordingCallback cb) {}
	public java.util.List getActivePlaybackConfigurations() { return new java.util.ArrayList(); }
	public java.util.List getActiveRecordingConfigurations() { return new java.util.ArrayList(); }
	public java.util.List<AudioDeviceInfo> getAudioDevicesForAttributes(AudioAttributes attributes) { return new java.util.ArrayList<>(); }
	public java.util.List<AudioDeviceInfo> getAvailableCommunicationDevices() { return new java.util.ArrayList<>(); }
	public java.util.List getDirectProfilesForAttributes(AudioAttributes attributes) { return new java.util.ArrayList(); }
	public AudioDeviceInfo getCommunicationDevice() { return null; }
	public boolean setCommunicationDevice(AudioDeviceInfo device) { return false; }
	public void clearCommunicationDevice() {}
	public void addOnCommunicationDeviceChangedListener(java.util.concurrent.Executor executor, OnCommunicationDeviceChangedListener listener) {}
	public void removeOnCommunicationDeviceChangedListener(OnCommunicationDeviceChangedListener listener) {}
	public void addOnModeChangedListener(java.util.concurrent.Executor executor, OnModeChangedListener listener) {}
	public void removeOnModeChangedListener(OnModeChangedListener listener) {}
	public void adjustStreamVolume(int streamType, int direction, int flags) {}
	public boolean isVolumeFixed() { return false; }
	public void startBluetoothSco() {}

	public Spatializer getSpatializer() {
		return new Spatializer();
	}
}
