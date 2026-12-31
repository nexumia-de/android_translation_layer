package android.view;

import android.atl.AppDefaults;
import android.atl.annotation.Export;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.util.AttributeSet;

/*
 * Uses the widget of SurfaceView: what the app renders with EGL ends up as a
 * texture in the GTK scene, which is what a TextureView is on Android too.
 */
public class TextureView extends View {

	private SurfaceTextureListener surfaceTextureListener;
	private SurfaceTexture surfaceTexture;
	/* Android: "The content is assumed to be opaque by default" */
	private boolean opaque = true;

	/* ATL_TEXTURE_VIEW_MAX_PIXELS: larger views get smaller buffers, scaled up when drawn; 0: no limit */
	private static final int MAX_PIXELS = maxPixels();

	private static int maxPixels() {
		String value = AppDefaults.get("ATL_TEXTURE_VIEW_MAX_PIXELS");
		if (value == null)
			return 0;
		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			System.err.println("ATL: ATL_TEXTURE_VIEW_MAX_PIXELS is not a number: " + value);
			return 0;
		}
	}

	{
		if (MAX_PIXELS > 0)
			native_setMaxPixels(widget, MAX_PIXELS);
	}

	public TextureView(Context context) {
		super(context);
	}

	public TextureView(Context context, AttributeSet attributeSet) {
		super(context, attributeSet);
	}

	public TextureView(Context context, AttributeSet attributeSet, int defStyleAttr) {
		super(context, attributeSet, defStyleAttr);
	}

	public TextureView(Context context, AttributeSet attributeSet, int defStyleAttr, int defStyleRes) {
		super(context, attributeSet, defStyleAttr, defStyleRes);
	}

	public interface SurfaceTextureListener {
		void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height);
		void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height);
		boolean onSurfaceTextureDestroyed(SurfaceTexture surface);
		void onSurfaceTextureUpdated(SurfaceTexture surface);
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);
	private static native void native_setMaxPixels(long widget, int maxPixels);
	private static native void native_setOpaque(long widget, boolean opaque);
	private static native boolean native_getPixels(long widget, int[] pixels, int width, int height);
	private static native void native_setTransform(long widget, float[] values);
	private final Matrix transform = new Matrix();

	/* the widget got a size */
	@Export
	private void surfaceChanged(int width, int height) {
		if (width <= 0 || height <= 0)
			return;
		if (surfaceTexture == null) {
			surfaceTexture = new SurfaceTexture(false);
			surfaceTexture.widget = widget;
			if (surfaceTextureListener != null)
				surfaceTextureListener.onSurfaceTextureAvailable(surfaceTexture, width, height);
		} else if (surfaceTextureListener != null) {
			surfaceTextureListener.onSurfaceTextureSizeChanged(surfaceTexture, width, height);
		}
	}

	/* the widget left the window */
	@Export
	private void surfaceDestroyed() {
		if (surfaceTexture == null)
			return;
		SurfaceTexture destroyed = surfaceTexture;
		surfaceTexture = null;
		if (surfaceTextureListener == null || surfaceTextureListener.onSurfaceTextureDestroyed(destroyed))
			destroyed.release();
	}

	/* a new frame arrived: redraw like Android (Compose records this view into its own layer and
	 * redraws it only when invalidated) and tell the listener */
	@Export
	private void frameUpdated() {
		invalidate();
		if (surfaceTexture != null && surfaceTextureListener != null)
			surfaceTextureListener.onSurfaceTextureUpdated(surfaceTexture);
	}

	public void setSurfaceTextureListener(SurfaceTextureListener surfaceTextureListener) {
		this.surfaceTextureListener = surfaceTextureListener;
	}

	public SurfaceTextureListener getSurfaceTextureListener() {
		return surfaceTextureListener;
	}

	public SurfaceTexture getSurfaceTexture() {
		return surfaceTexture;
	}

	public boolean isAvailable() {
		return surfaceTexture != null;
	}

	/* an opaque TextureView ignores the alpha of its content (and is shown without blending) */
	public void setOpaque(boolean opaque) {
		if (opaque == this.opaque)
			return;
		this.opaque = opaque;
		native_setOpaque(widget, opaque);
		invalidate();
	}

	@Override
	public boolean isOpaque() {
		return opaque;
	}

	/* the content is drawn through the matrix (in the view's pixels) and clipped to the view;
	 * getBitmap() keeps returning the untransformed frame, as on Android */
	public void setTransform(Matrix transform) {
		if (transform == null || transform.isIdentity()) {
			this.transform.reset();
			native_setTransform(widget, null);
		} else {
			this.transform.set(transform);
			float[] values = new float[9];
			transform.getValues(values);
			native_setTransform(widget, values);
		}
		invalidate();
	}

	public Matrix getTransform(Matrix transform) {
		if (transform == null)
			transform = new Matrix();
		transform.set(this.transform);
		return transform;
	}

	public Bitmap getBitmap() {
		return getBitmap(getWidth(), getHeight());
	}

	/* the frame shown, scaled to width x height; an empty bitmap before the first frame */
	public Bitmap getBitmap(int width, int height) {
		if (!isAvailable() || width <= 0 || height <= 0)
			return null;
		int[] pixels = new int[width * height];
		if (!native_getPixels(widget, pixels, width, height))
			return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
		return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
	}

	public Bitmap getBitmap(Bitmap bitmap) {
		if (bitmap == null || !isAvailable())
			return bitmap;
		int width = bitmap.getWidth();
		int height = bitmap.getHeight();
		int[] pixels = new int[width * height];
		if (native_getPixels(widget, pixels, width, height))
			bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
		return bitmap;
	}
}
