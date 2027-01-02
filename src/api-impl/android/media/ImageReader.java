package android.media;

import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;

/* In ATL only the camera produces images (docs/camera.md) */
public class ImageReader implements AutoCloseable {
	public interface OnImageAvailableListener {
		void onImageAvailable(ImageReader reader);
	}

	private final int width;
	private final int height;
	private final int format;
	private final int maxImages;
	private final Surface surface;

	/* guarded by this */
	private final ArrayDeque<AtlImage> queued = new ArrayDeque<>();
	private final ArrayDeque<ByteBuffer[]> free = new ArrayDeque<>();
	private int acquired;
	private boolean closed;
	private OnImageAvailableListener listener;
	private Handler handler;

	public static ImageReader newInstance(int width, int height, int format, int maxImages) {
		if (width < 1 || height < 1 || maxImages < 1)
			throw new IllegalArgumentException("invalid size or maxImages");
		if (format == 0x11 /* NV21 */)
			throw new IllegalArgumentException("NV21 format is not supported");
		return new ImageReader(width, height, format, maxImages);
	}

	public static ImageReader newInstance(int width, int height, int format, int maxImages, long usage) {
		return newInstance(width, height, format, maxImages);
	}

	private ImageReader(int width, int height, int format, int maxImages) {
		this.width = width;
		this.height = height;
		this.format = format;
		this.maxImages = maxImages;
		this.surface = new Surface(this);
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	public int getImageFormat() {
		return format;
	}

	public int getMaxImages() {
		return maxImages;
	}

	public Surface getSurface() {
		return surface;
	}

	public synchronized void setOnImageAvailableListener(OnImageAvailableListener listener, Handler handler) {
		if (listener != null && handler == null) {
			if (Looper.myLooper() == null)
				throw new IllegalArgumentException("no handler given and the thread has no Looper");
			handler = new Handler(Looper.myLooper());
		}
		this.listener = listener;
		this.handler = handler;
	}

	public synchronized Image acquireNextImage() {
		if (queued.isEmpty())
			return null;
		if (acquired >= maxImages)
			throw new IllegalStateException("maxImages (" + maxImages + ") has already been acquired, call Image.close before acquiring more");
		acquired++;
		AtlImage image = queued.poll();
		image.acquired = true;
		return image;
	}

	public synchronized Image acquireLatestImage() {
		while (queued.size() > 1)
			recycle(queued.poll());
		return acquireNextImage();
	}

	public synchronized void discardFreeBuffers() {
		free.clear();
	}

	@Override
	public synchronized void close() {
		closed = true;
		listener = null;
		queued.clear();
		free.clear();
	}

	public synchronized boolean atlClosed() {
		return closed;
	}

	/* the producer: an image to fill, or null when the app holds all of them */
	public synchronized AtlImage atlDequeue(int[] sizes, int[] rowStrides, int[] pixelStrides) {
		if (closed)
			return null;
		if (acquired + queued.size() >= maxImages) {
			if (queued.isEmpty())
				return null;
			recycle(queued.poll());
		}
		ByteBuffer[] buffers = free.poll();
		if (buffers == null || buffers.length != sizes.length || (sizes.length > 0 && buffers[0].capacity() != sizes[0])) {
			buffers = new ByteBuffer[sizes.length];
			for (int i = 0; i < sizes.length; i++)
				buffers[i] = ByteBuffer.allocateDirect(sizes[i]).order(ByteOrder.nativeOrder());
		}
		/* the app read the last image through these */
		for (ByteBuffer buffer : buffers)
			buffer.clear();
		return new AtlImage(buffers, rowStrides, pixelStrides);
	}

	/* the producer: the image is filled */
	public void atlQueue(AtlImage image, long timestamp) {
		final OnImageAvailableListener current;
		Handler target;
		synchronized (this) {
			if (closed)
				return;
			image.timestamp = timestamp;
			queued.add(image);
			current = listener;
			target = handler;
		}
		if (current != null) {
			target.post(new Runnable() {
				@Override
				public void run() {
					current.onImageAvailable(ImageReader.this);
				}
			});
		}
	}

	private void recycle(AtlImage image) {
		if (!closed && free.size() < maxImages)
			free.add(image.buffers);
	}

	public final class AtlImage extends Image {
		private final ByteBuffer[] buffers;
		private final int[] rowStrides;
		private final int[] pixelStrides;
		private long timestamp;
		private Rect crop;
		private boolean acquired;
		private boolean isClosed;

		private AtlImage(ByteBuffer[] buffers, int[] rowStrides, int[] pixelStrides) {
			this.buffers = buffers;
			this.rowStrides = rowStrides;
			this.pixelStrides = pixelStrides;
		}

		public ByteBuffer[] atlBuffers() {
			return buffers;
		}

		private void check() {
			if (isClosed)
				throw new IllegalStateException("Image is already closed");
		}

		@Override
		public int getFormat() {
			check();
			return format;
		}

		@Override
		public int getWidth() {
			check();
			return width;
		}

		@Override
		public int getHeight() {
			check();
			return height;
		}

		@Override
		public long getTimestamp() {
			check();
			return timestamp;
		}

		@Override
		public Rect getCropRect() {
			check();
			return crop == null ? new Rect(0, 0, width, height) : new Rect(crop.left, crop.top, crop.right, crop.bottom);
		}

		@Override
		public void setCropRect(Rect cropRect) {
			check();
			crop = cropRect;
		}

		@Override
		public Plane[] getPlanes() {
			check();
			Plane[] planes = new Plane[buffers.length];
			for (int i = 0; i < planes.length; i++) {
				final ByteBuffer buffer = buffers[i];
				final int rowStride = rowStrides[i];
				final int pixelStride = pixelStrides[i];
				planes[i] = new Plane() {
					@Override
					public int getRowStride() {
						return rowStride;
					}

					@Override
					public int getPixelStride() {
						return pixelStride;
					}

					@Override
					public ByteBuffer getBuffer() {
						check();
						return buffer;
					}
				};
			}
			return planes;
		}

		@Override
		public void close() {
			synchronized (ImageReader.this) {
				if (isClosed)
					return;
				isClosed = true;
				if (acquired) {
					ImageReader.this.acquired--;
					recycle(this);
				}
			}
		}
	}
}
