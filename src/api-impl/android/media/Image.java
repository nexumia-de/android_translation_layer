package android.media;

import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import java.nio.ByteBuffer;

/* Images come from an ImageReader (the camera); Flutter's engine also looks the class up
 * when it starts. */
public abstract class Image implements AutoCloseable {

	protected Image() {}

	public abstract int getFormat();

	public abstract int getWidth();

	public abstract int getHeight();

	public abstract long getTimestamp();

	public abstract Plane[] getPlanes();

	public abstract Rect getCropRect();

	public abstract void setCropRect(Rect cropRect);

	public HardwareBuffer getHardwareBuffer() {
		return null;
	}

	@Override
	public abstract void close();

	public static abstract class Plane {
		protected Plane() {}

		public abstract int getRowStride();

		public abstract int getPixelStride();

		public abstract ByteBuffer getBuffer();
	}
}
