package android.media;

/* ATL records no video from the camera: no profile exists (androidx.camera asks hasProfile) */
public class CamcorderProfile {
	public static final int QUALITY_LOW = 0;
	public static final int QUALITY_HIGH = 1;
	public static final int QUALITY_QCIF = 2;
	public static final int QUALITY_CIF = 3;
	public static final int QUALITY_480P = 4;
	public static final int QUALITY_720P = 5;
	public static final int QUALITY_1080P = 6;
	public static final int QUALITY_QVGA = 7;
	public static final int QUALITY_2160P = 8;

	public int duration;
	public int quality;
	public int fileFormat;
	public int videoCodec;
	public int videoBitRate;
	public int videoFrameRate;
	public int videoFrameWidth;
	public int videoFrameHeight;
	public int audioCodec;
	public int audioBitRate;
	public int audioSampleRate;
	public int audioChannels;

	private CamcorderProfile() {}

	public static boolean hasProfile(int quality) {
		return false;
	}

	public static boolean hasProfile(int cameraId, int quality) {
		return false;
	}

	public static CamcorderProfile get(int quality) {
		return null;
	}

	public static CamcorderProfile get(int cameraId, int quality) {
		return null;
	}

	public static EncoderProfiles getAll(String cameraId, int quality) {
		return null;
	}
}
