package android.view;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;

/*
 * Copies what a SurfaceView, a Surface (of a SurfaceView or TextureView) or a window shows
 * into a bitmap. The copy runs on the main thread (GTK), the listener on the given handler.
 * A surface is read from the frame's texture, a window is rendered again by GTK.
 */
public final class PixelCopy {
	public static final int SUCCESS = 0;
	public static final int ERROR_UNKNOWN = 1;
	public static final int ERROR_TIMEOUT = 2;
	public static final int ERROR_SOURCE_NO_DATA = 3;
	public static final int ERROR_SOURCE_INVALID = 4;
	public static final int ERROR_DESTINATION_INVALID = 5;

	public interface OnPixelCopyFinishedListener {
		void onPixelCopyFinished(int copyResult);
	}

	private PixelCopy() {}

	private static native boolean native_copySurface(long widget, int left, int top, int right, int bottom, int[] pixels, int width, int height);
	private static native boolean native_copyWindow(long nativeWindow, int left, int top, int right, int bottom, int[] pixels, int width, int height);

	public static void request(SurfaceView source, Bitmap dest, OnPixelCopyFinishedListener listener, Handler listenerThread) {
		request(source.getHolder().getSurface(), null, dest, listener, listenerThread);
	}

	public static void request(SurfaceView source, Rect srcRect, Bitmap dest, OnPixelCopyFinishedListener listener, Handler listenerThread) {
		request(source.getHolder().getSurface(), srcRect, dest, listener, listenerThread);
	}

	public static void request(Surface source, Bitmap dest, OnPixelCopyFinishedListener listener, Handler listenerThread) {
		request(source, null, dest, listener, listenerThread);
	}

	public static void request(final Surface source, Rect srcRect, final Bitmap dest, OnPixelCopyFinishedListener listener, Handler listenerThread) {
		check(dest, listener, listenerThread);
		if (source == null || !source.isValid())
			throw new IllegalArgumentException("Surface isn't valid, source.isValid() == false");
		final long widget = source.widget;
		copy(new Copier() {
			public boolean copy(Rect r, int[] pixels, int width, int height) {
				return native_copySurface(widget, r.left, r.top, r.right, r.bottom, pixels, width, height);
			}
		}, srcRect, dest, listener, listenerThread);
	}

	public static void request(Window source, Bitmap dest, OnPixelCopyFinishedListener listener, Handler listenerThread) {
		request(source, null, dest, listener, listenerThread);
	}

	public static void request(Window source, Rect srcRect, Bitmap dest, OnPixelCopyFinishedListener listener, Handler listenerThread) {
		check(dest, listener, listenerThread);
		if (source == null || source.native_window == 0)
			throw new IllegalArgumentException("Window doesn't have a backing surface!");
		final long nativeWindow = source.native_window;
		copy(new Copier() {
			public boolean copy(Rect r, int[] pixels, int width, int height) {
				return native_copyWindow(nativeWindow, r.left, r.top, r.right, r.bottom, pixels, width, height);
			}
		}, srcRect, dest, listener, listenerThread);
	}

	private interface Copier {
		boolean copy(Rect srcRect, int[] pixels, int width, int height);
	}

	private static void check(Bitmap dest, OnPixelCopyFinishedListener listener, Handler listenerThread) {
		if (dest == null || dest.isRecycled())
			throw new IllegalArgumentException("Cannot copy to a recycled bitmap");
		if (!dest.isMutable())
			throw new IllegalArgumentException("Bitmap must be mutable");
		if (listener == null || listenerThread == null)
			throw new NullPointerException();
	}

	private static void copy(final Copier copier, Rect srcRect, final Bitmap dest, final OnPixelCopyFinishedListener listener, final Handler listenerThread) {
		/* an empty rectangle: the whole source, as on Android */
		final Rect rect = (srcRect == null || srcRect.isEmpty()) ? new Rect() : new Rect(srcRect);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				int result;
				if (dest.isRecycled()) {
					result = ERROR_DESTINATION_INVALID;
				} else {
					int width = dest.getWidth();
					int height = dest.getHeight();
					int[] pixels = new int[width * height];
					if (copier.copy(rect, pixels, width, height)) {
						dest.setPixels(pixels, 0, width, 0, 0, width, height);
						result = SUCCESS;
					} else {
						result = ERROR_SOURCE_NO_DATA;
					}
				}
				final int copyResult = result;
				listenerThread.post(new Runnable() {
					@Override
					public void run() {
						listener.onPixelCopyFinished(copyResult);
					}
				});
			}
		});
	}
}
