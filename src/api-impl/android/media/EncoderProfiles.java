package android.media;

import java.util.Collections;
import java.util.List;

/* never handed out, see CamcorderProfile */
public final class EncoderProfiles {
	private EncoderProfiles() {}

	public int getDefaultDurationSeconds() {
		return 0;
	}

	public int getRecommendedFileFormat() {
		return 0;
	}

	public List<VideoProfile> getVideoProfiles() {
		return Collections.emptyList();
	}

	public List<AudioProfile> getAudioProfiles() {
		return Collections.emptyList();
	}

	public static final class VideoProfile {
		private VideoProfile() {}
	}

	public static final class AudioProfile {
		private AudioProfile() {}
	}
}
