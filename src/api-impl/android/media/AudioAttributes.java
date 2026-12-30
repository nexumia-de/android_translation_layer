package android.media;

public class AudioAttributes {

	public static final int USAGE_UNKNOWN = 0;
	public static final int USAGE_MEDIA = 1;
	public static final int USAGE_VOICE_COMMUNICATION = 2;
	public static final int USAGE_VOICE_COMMUNICATION_SIGNALLING = 3;
	public static final int USAGE_ALARM = 4;
	public static final int USAGE_NOTIFICATION = 5;
	public static final int USAGE_NOTIFICATION_RINGTONE = 6;
	public static final int USAGE_NOTIFICATION_COMMUNICATION_REQUEST = 7;
	public static final int USAGE_NOTIFICATION_COMMUNICATION_INSTANT = 8;
	public static final int USAGE_NOTIFICATION_COMMUNICATION_DELAYED = 9;
	public static final int USAGE_NOTIFICATION_EVENT = 10;
	public static final int USAGE_ASSISTANCE_ACCESSIBILITY = 11;
	public static final int USAGE_ASSISTANCE_NAVIGATION_GUIDANCE = 12;
	public static final int USAGE_ASSISTANCE_SONIFICATION = 13;
	public static final int USAGE_GAME = 14;
	public static final int USAGE_ASSISTANT = 16;
	public static final int CONTENT_TYPE_UNKNOWN = 0;
	public static final int CONTENT_TYPE_SPEECH = 1;
	public static final int CONTENT_TYPE_MUSIC = 2;
	public static final int CONTENT_TYPE_MOVIE = 3;
	public static final int CONTENT_TYPE_SONIFICATION = 4;

	int streamType;

	public int getFlags() { return 0; }

	public int getUsage() { return 0; }

	public static final int SPATIALIZATION_BEHAVIOR_AUTO = 0;
	public static final int SPATIALIZATION_BEHAVIOR_NEVER = 1;

	public int getSpatializationBehavior() { return SPATIALIZATION_BEHAVIOR_AUTO; }

	public boolean isContentSpatialized() { return false; }

	public boolean areHapticChannelsMuted() { return true; }

	public static class Builder {

		public Builder setContentType(int content_type) {
			return this;
		}

		public Builder setUsage(int usage) {
			return this;
		}

		public Builder setFlags(int flags) {
			return this;
		}

		public Builder setLegacyStreamType(int legacy_stream_type) {
			return this;
		}

		public Builder setHapticChannelsMuted(boolean muted) {
			return this;
		}

		public Builder setAllowedCapturePolicy(int capturePolicy) {
			return this;
		}

		public Builder setSpatializationBehavior(int behavior) {
			return this;
		}

		public Builder setIsContentSpatialized(boolean isSpatialized) {
			return this;
		}

		public AudioAttributes build() {
			return new AudioAttributes();
		}
	}

	public int getContentType() { return 0; }
	public int getAllowedCapturePolicy() { return 1; } // ALLOW_CAPTURE_BY_ALL
}
