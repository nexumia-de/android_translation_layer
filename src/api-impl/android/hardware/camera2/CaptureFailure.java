package android.hardware.camera2;

public class CaptureFailure {
	public static final int REASON_ERROR = 0;
	public static final int REASON_FLUSHED = 1;

	private final CaptureRequest request;
	private final int reason;
	private final int sequenceId;
	private final long frameNumber;

	CaptureFailure(CaptureRequest request, int reason, int sequenceId, long frameNumber) {
		this.request = request;
		this.reason = reason;
		this.sequenceId = sequenceId;
		this.frameNumber = frameNumber;
	}

	public CaptureRequest getRequest() {
		return request;
	}

	public long getFrameNumber() {
		return frameNumber;
	}

	public int getReason() {
		return reason;
	}

	public boolean wasImageCaptured() {
		return false;
	}

	public int getSequenceId() {
		return sequenceId;
	}

	public String getPhysicalCameraId() {
		return null;
	}
}
