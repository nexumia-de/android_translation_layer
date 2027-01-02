package android.hardware.camera2.params;

import android.graphics.ImageFormat;
import android.graphics.PixelFormat;
import android.util.Range;
import android.util.Size;
import android.view.Surface;

/* ATL scales and crops the camera's frames, so every size is offered for every output */
public final class StreamConfigurationMap {
	private static final int[] FORMATS = {ImageFormat.PRIVATE, ImageFormat.YUV_420_888, ImageFormat.JPEG, PixelFormat.RGBA_8888};
	private static final long FRAME_NS = 33333333L;
	private static final long JPEG_STALL_NS = 100000000L;

	private final Size[] sizes;

	/** ATL: largest first */
	public StreamConfigurationMap(Size[] sizes) {
		this.sizes = sizes;
	}

	public int[] getOutputFormats() {
		return FORMATS.clone();
	}

	public int[] getInputFormats() {
		return new int[0];
	}

	public int[] getValidOutputFormatsForInput(int inputFormat) {
		return new int[0];
	}

	public Size[] getInputSizes(int format) {
		return null;
	}

	public boolean isOutputSupportedFor(int format) {
		for (int supported : FORMATS) {
			if (supported == format)
				return true;
		}
		return false;
	}

	public static <T> boolean isOutputSupportedFor(Class<T> klass) {
		String name = klass.getName();
		return name.equals("android.graphics.SurfaceTexture") || name.equals("android.view.SurfaceHolder")
		       || name.equals("android.media.MediaCodec") || name.equals("android.media.MediaRecorder")
		       || name.equals("android.media.ImageReader") || name.equals("android.renderscript.Allocation");
	}

	public boolean isOutputSupportedFor(Surface surface) {
		return surface != null;
	}

	public Size[] getOutputSizes(int format) {
		return isOutputSupportedFor(format) ? sizes.clone() : null;
	}

	public <T> Size[] getOutputSizes(Class<T> klass) {
		return isOutputSupportedFor(klass) ? sizes.clone() : null;
	}

	public Size[] getHighResolutionOutputSizes(int format) {
		return new Size[0];
	}

	public long getOutputMinFrameDuration(int format, Size size) {
		return FRAME_NS;
	}

	public <T> long getOutputMinFrameDuration(Class<T> klass, Size size) {
		return FRAME_NS;
	}

	public long getOutputStallDuration(int format, Size size) {
		return format == ImageFormat.JPEG ? JPEG_STALL_NS : 0;
	}

	public <T> long getOutputStallDuration(Class<T> klass, Size size) {
		return 0;
	}

	public Size[] getHighSpeedVideoSizes() {
		return new Size[0];
	}

	@SuppressWarnings("unchecked")
	public Range<Integer>[] getHighSpeedVideoFpsRanges() {
		return (Range<Integer>[])new Range<?>[0];
	}
}
