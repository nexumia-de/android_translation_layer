package android.hardware.camera2.params;

import android.view.Surface;
import java.util.ArrayList;
import java.util.List;

public final class OutputConfiguration {
	public static final int SURFACE_GROUP_ID_NONE = -1;
	public static final int TIMESTAMP_BASE_DEFAULT = 0;
	public static final int MIRROR_MODE_AUTO = 0;

	private final List<Surface> surfaces = new ArrayList<>();
	private final int surfaceGroupId;
	private long dynamicRangeProfile = DynamicRangeProfiles.STANDARD;
	private long streamUseCase;

	public OutputConfiguration(Surface surface) {
		this(SURFACE_GROUP_ID_NONE, surface);
	}

	public OutputConfiguration(int surfaceGroupId, Surface surface) {
		this.surfaceGroupId = surfaceGroupId;
		surfaces.add(surface);
	}

	public Surface getSurface() {
		return surfaces.isEmpty() ? null : surfaces.get(0);
	}

	public List<Surface> getSurfaces() {
		return surfaces;
	}

	public void addSurface(Surface surface) {
		surfaces.add(surface);
	}

	public void removeSurface(Surface surface) {
		surfaces.remove(surface);
	}

	public int getSurfaceGroupId() {
		return surfaceGroupId;
	}

	public void enableSurfaceSharing() {}

	public int getMaxSharedSurfaceCount() {
		return 4;
	}

	public void setPhysicalCameraId(String physicalCameraId) {}

	public void setDynamicRangeProfile(long profile) {
		dynamicRangeProfile = profile;
	}

	public long getDynamicRangeProfile() {
		return dynamicRangeProfile;
	}

	public void setStreamUseCase(long useCase) {
		streamUseCase = useCase;
	}

	public long getStreamUseCase() {
		return streamUseCase;
	}

	public void setTimestampBase(int timestampBase) {}

	public void setMirrorMode(int mirrorMode) {}

	public void setReadoutTimestampEnabled(boolean on) {}
}
