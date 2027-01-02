package android.hardware.camera2.params;

import java.util.Collections;
import java.util.Set;

public final class DynamicRangeProfiles {
	public static final long STANDARD = 1;
	public static final long HLG10 = 2;
	public static final long HDR10 = 4;
	public static final long HDR10_PLUS = 8;
	public static final long DOLBY_VISION_10B_HDR_REF = 16;
	public static final long DOLBY_VISION_10B_HDR_REF_PO = 32;
	public static final long DOLBY_VISION_10B_HDR_OEM = 64;
	public static final long DOLBY_VISION_10B_HDR_OEM_PO = 128;
	public static final long DOLBY_VISION_8B_HDR_REF = 256;
	public static final long DOLBY_VISION_8B_HDR_REF_PO = 512;
	public static final long DOLBY_VISION_8B_HDR_OEM = 1024;
	public static final long DOLBY_VISION_8B_HDR_OEM_PO = 2048;

	public DynamicRangeProfiles(long[] elements) {}

	public Set<Long> getSupportedProfiles() {
		return Collections.singleton(STANDARD);
	}

	public Set<Long> getProfileCaptureRequestConstraints(long profile) {
		return Collections.emptySet();
	}

	public boolean isExtraLatencyPresent(long profile) {
		return false;
	}
}
