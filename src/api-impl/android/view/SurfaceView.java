package android.view;

import android.util.Size;

import android.graphics.PixelFormat;

import android.atl.GskCanvas;
import android.atl.annotation.Export;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.util.AttributeSet;
import java.util.ArrayList;

public class SurfaceView extends View {

	final ArrayList<SurfaceHolder.Callback> mCallbacks = new ArrayList<SurfaceHolder.Callback>();

	public SurfaceView(Context context) {
		super(context);

		mSurface.widget = this.widget;
	}

	public SurfaceView(Context context, AttributeSet attrs) {
		super(context, attrs);

		mSurface.widget = this.widget;
	}

	public SurfaceView(Context context, AttributeSet attrs, int defStyleAttr) {
		super(context, attrs, defStyleAttr);

		mSurface.widget = this.widget;
	}

	public SurfaceView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		super(context, attrs, defStyleAttr, defStyleRes);

		mSurface.widget = this.widget;
	}

	/* size from the last surfaceChanged, for SurfaceHolder.getSurfaceFrame */
	private int surfaceWidth = -1;
	private int surfaceHeight = -1;

	/* SurfaceHolder.setFixedSize(): the buffers' size instead of the view's, 0 x 0: none */
	private int fixedWidth;
	private int fixedHeight;
	private int surfaceFormat = PixelFormat.RGB_565;

	private void setFixedSurfaceSize(int width, int height) {
		if (width < 0 || height < 0 || width == fixedWidth && height == fixedHeight)
			return;
		fixedWidth = width;
		fixedHeight = height;
		mSurface.atlSetFixedSize(width > 0 && height > 0 ? new Size(width, height) : null);
		native_setFixedSize(widget, width, height);
		if (surfaceExists && surfaceWidth >= 0) {
			/* like Android, which reports the new size after the call returns */
			post(new Runnable() {
				@Override
				public void run() {
					if (surfaceExists)
						surfaceChanged(surfaceFormat, getWidth(), getHeight());
				}
			});
		}
	}

	@Export
	private void surfaceChanged(int format, int width, int height) {
		surfaceFormat = format;
		if (fixedWidth > 0 && fixedHeight > 0) {
			width = fixedWidth;
			height = fixedHeight;
		}
		surfaceWidth = width;
		surfaceHeight = height;
		for (SurfaceHolder.Callback c : getCallbacks()) {
			c.surfaceChanged(mSurfaceHolder, format, width, height);
		}
	}

	/* between surfaceCreated and surfaceDestroyed */
	private boolean surfaceExists = false;

	private SurfaceHolder.Callback[] getCallbacks() {
		synchronized (mCallbacks) {
			return mCallbacks.toArray(new SurfaceHolder.Callback[0]);
		}
	}

	@Export
	private void surfaceCreated() {
		surfaceExists = true;
		for (SurfaceHolder.Callback c : getCallbacks()) {
			c.surfaceCreated(mSurfaceHolder);
		}
	}

	/* the widget left the window */
	@Export
	private void surfaceDestroyed() {
		if (!surfaceExists)
			return;
		surfaceExists = false;
		for (SurfaceHolder.Callback c : getCallbacks()) {
			c.surfaceDestroyed(mSurfaceHolder);
		}
	}

	/* A new frame arrived. On Android the surface is composited by the system and the view need not
	 * be drawn again; here the frame is drawn with the view, and Compose records the view into its
	 * own layer and redraws that only when the view is invalidated. */
	@Export
	private void frameUpdated() {
		invalidate();
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);

	protected native long native_createSnapshot();
	protected native void native_postSnapshot(long surfaceView, long snapshot);
	private static native void native_setFixedSize(long widget, int width, int height);
	private static native void native_setTranslucent(long widget, boolean translucent);
	private static native void native_setZOrderOnTop(long widget, boolean onTop);

	public SurfaceHolder getHolder() {
		return mSurfaceHolder;
	}

	final Surface mSurface = new Surface();

	private final SurfaceHolder mSurfaceHolder = new SurfaceHolder() {
		private static final String LOG_TAG = "SurfaceHolder";

		@Override
		public boolean isCreating() {
			//		return mIsCreating;
			return false;
		}

		@Override
		public void addCallback(Callback callback) {
			synchronized (mCallbacks) {
				if (mCallbacks.contains(callback) == false) {
					mCallbacks.add(callback);
				}
			}
		}

		@Override
		public void removeCallback(Callback callback) {
			synchronized (mCallbacks) {
				mCallbacks.remove(callback);
			}
		}

		@Override
		public void setFixedSize(int width, int height) {
			setFixedSurfaceSize(width, height);
		}

		@Override
		public void setSizeFromLayout() {
			setFixedSurfaceSize(0, 0);
		}

		/* the surface is opaque (Android's default, PixelFormat.OPAQUE) unless the format has alpha */
		@Override
		public void setFormat(int format) {
			native_setTranslucent(widget, PixelFormat.formatHasAlpha(format));
		}

		/**
		 * @deprecated setType is now ignored.
		 */
		@Override
		@Deprecated
		public void setType(int type) {}

		@Override
		public void setKeepScreenOn(boolean screenOn) {
			//		Message msg = mHandler.obtainMessage(KEEP_SCREEN_ON_MSG);
			//		msg.arg1 = screenOn ? 1 : 0;
			//		mHandler.sendMessage(msg);
		}

		/**
		 * Gets a {@link Canvas} for drawing into the SurfaceView's Surface
		 *
		 * After drawing into the provided {@link Canvas}, the caller must
		 * invoke {@link #unlockCanvasAndPost} to post the new contents to the surface.
		 *
		 * The caller must redraw the entire surface.
		 * @return A canvas for drawing into the surface.
		 */
		@Override
		public Canvas lockCanvas() {
			return internalLockCanvas(null);
		}

		/**
		 * Gets a {@link Canvas} for drawing into the SurfaceView's Surface
		 *
		 * After drawing into the provided {@link Canvas}, the caller must
		 * invoke {@link #unlockCanvasAndPost} to post the new contents to the surface.
		 *
		 * @param inOutDirty A rectangle that represents the dirty region that the caller wants
		 * to redraw.  This function may choose to expand the dirty rectangle if for example
		 * the surface has been resized or if the previous contents of the surface were
		 * not available.  The caller must redraw the entire dirty region as represented
		 * by the contents of the inOutDirty rectangle upon return from this function.
		 * The caller may also pass <code>null</code> instead, in the case where the
		 * entire surface should be redrawn.
		 * @return A canvas for drawing into the surface.
		 */
		@Override
		public Canvas lockCanvas(Rect inOutDirty) {
			return internalLockCanvas(inOutDirty);
		}

		private final Canvas internalLockCanvas(Rect dirty) {
			/*		mSurfaceLock.lock();

					if (DEBUG) Log.i(TAG, "Locking canvas... stopped="
						+ mDrawingStopped + ", win=" + mWindow);

					Canvas c = null;
					if (!mDrawingStopped && mWindow != null) {
					try {
						c = mSurface.lockCanvas(dirty);
					} catch (Exception e) {
						Log.e(LOG_TAG, "Exception locking surface", e);
					}
					}

					if (DEBUG) Log.i(TAG, "Returned canvas: " + c);
					if (c != null) {
					mLastLockTime = SystemClock.uptimeMillis();
					return c;
					}

					// If the Surface is not ready to be drawn, then return null,
					// but throttle calls to this function so it isn't called more
					// than every 100ms.
					long now = SystemClock.uptimeMillis();
					long nextTime = mLastLockTime + 100;
					if (nextTime > now) {
					try {
						Thread.sleep(nextTime-now);
					} catch (InterruptedException e) {
					}
					now = SystemClock.uptimeMillis();
					}
					mLastLockTime = now;
					mSurfaceLock.unlock();
			*/
			if (getWidth() == 0 || getHeight() == 0)
				return null;

			return new GskCanvas(native_createSnapshot());
		}

		/**
		 * Posts the new contents of the {@link Canvas} to the surface and
		 * releases the {@link Canvas}.
		 *
		 * @param canvas The canvas previously obtained from {@link #lockCanvas}.
		 */
		@Override
		public void unlockCanvasAndPost(Canvas canvas) {
			native_postSnapshot(widget, ((GskCanvas)canvas).snapshot);
			//		mSurface.unlockCanvasAndPost(canvas);
			//		mSurfaceLock.unlock();
		}

		@Override
		public Surface getSurface() {
			return mSurface;
		}

		@Override
		public Rect getSurfaceFrame() {
			if (surfaceWidth < 0)
				return new Rect(0, 0, getWidth(), getHeight());
			return new Rect(0, 0, surfaceWidth, surfaceHeight);
		}
	};

	/* a translucent surface on top blends with the window instead of showing black where it is
	 * transparent; that it also covers the views drawn after it is not implemented */
	public void setZOrderOnTop(boolean onTop) {
		native_setZOrderOnTop(widget, onTop);
	}

	/* above the window's surface, still below a surface set with setZOrderOnTop(): the same here */
	public void setZOrderMediaOverlay(boolean mediaOverlay) {
		native_setZOrderOnTop(widget, mediaOverlay);
	}
}
