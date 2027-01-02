package android.hardware.camera2;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class TotalCaptureResult extends CaptureResult {
	TotalCaptureResult(CaptureRequest request, String cameraId, int sequenceId, long frameNumber) {
		super(request, cameraId, sequenceId, frameNumber);
	}

	public List<CaptureResult> getPartialResults() {
		return Collections.emptyList();
	}

	public Map<String, CaptureResult> getPhysicalCameraResults() {
		return Collections.emptyMap();
	}

	public Map<String, TotalCaptureResult> getPhysicalCameraTotalResults() {
		return Collections.emptyMap();
	}
}
