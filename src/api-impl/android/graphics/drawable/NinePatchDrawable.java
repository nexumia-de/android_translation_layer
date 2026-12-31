package android.graphics.drawable;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Rect;

public class NinePatchDrawable extends Drawable {

	/* the native nine-patch paintable, shared by drawables from the same constant state */
	private long ninePatch;
	/* a drawable made from a bitmap and a chunk has the padding its maker gave it (none without
	 * one), as on Android: the chunk's own padding is not looked at there */
	private boolean paddingGiven;
	private Rect givenPadding;

	public NinePatchDrawable(Resources res, Bitmap bitmap, byte[] data, Rect padding, String name) {
		if (bitmap != null && data != null) {
			setNinePatch(nativeCreate(data, bitmap.getTexture()));
			/* as on Android: a bitmap of another density than the screen's (a resource that exists
			 * for a lower density only; ATL does not scale its pixels at decode time) is scaled */
			float scale = 1;
			int density = bitmap.getDensity();
			if (ninePatch != 0 && res != null && density != Bitmap.DENSITY_NONE) {
				scale = res.getDisplayMetrics().densityDpi / (float)density;
				if (scale > 0 && scale != 1)
					native_setScale(ninePatch, scale);
				else
					scale = 1;
			}
			paddingGiven = true;
			if (padding != null) {
				givenPadding = new Rect((int)(padding.left * scale + 0.5f), (int)(padding.top * scale + 0.5f),
				                        (int)(padding.right * scale + 0.5f), (int)(padding.bottom * scale + 0.5f));
			}
		}
	}

	NinePatchDrawable(String path) {
		this(path, 1);
	}

	/* scale: the screen's density over the image's, as for bitmaps */
	NinePatchDrawable(String path, float scale) {
		setNinePatch(nativeCreate(path));
		if (ninePatch != 0 && scale > 0 && scale != 1)
			native_setScale(ninePatch, scale);
	}

	@Override
	public int getIntrinsicWidth() {
		return ninePatch != 0 ? native_getIntrinsicWidth(ninePatch) : -1;
	}

	@Override
	public int getIntrinsicHeight() {
		return ninePatch != 0 ? native_getIntrinsicHeight(ninePatch) : -1;
	}

	@Override
	public int getMinimumWidth() {
		return Math.max(getIntrinsicWidth(), 0);
	}

	@Override
	public int getMinimumHeight() {
		return Math.max(getIntrinsicHeight(), 0);
	}

	@Override
	public boolean getPadding(Rect padding) {
		if (paddingGiven) {
			if (givenPadding == null) {
				padding.set(0, 0, 0, 0);
				return false;
			}
			padding.set(givenPadding);
			return (padding.left | padding.top | padding.right | padding.bottom) != 0;
		}
		if (ninePatch == 0)
			return super.getPadding(padding);
		int[] p = new int[4];
		boolean any = native_getPadding(ninePatch, p);
		padding.set(p[0], p[1], p[2], p[3]);
		return any;
	}

	private NinePatchDrawable(long ninePatch, boolean paddingGiven, Rect givenPadding) {
		native_ref(ninePatch);
		this.ninePatch = ninePatch;
		this.paddingGiven = paddingGiven;
		this.givenPadding = givenPadding;
		setFilteredPaintable(ninePatch);
	}

	private void setNinePatch(long ninePatch) {
		this.ninePatch = ninePatch;
		setFilteredPaintable(ninePatch);
	}

	/* a new drawable for the same nine-patch, with its own color filter and tint */
	@Override
	public ConstantState getConstantState() {
		if (ninePatch == 0)
			return super.getConstantState();
		return new ConstantState() {
			@Override
			public Drawable newDrawable() {
				return new NinePatchDrawable(ninePatch, paddingGiven, givenPadding);
			}

			@Override
			public Drawable newDrawable(Resources res) {
				return new NinePatchDrawable(ninePatch, paddingGiven, givenPadding);
			}

			@Override
			public int getChangingConfigurations() {
				return 0;
			}
		};
	}

	@SuppressWarnings("removal")
	@Override
	protected void finalize() throws Throwable {
		try {
			if (ninePatch != 0)
				native_unref(ninePatch);
			ninePatch = 0;
		} finally {
			super.finalize();
		}
	}

	private native long nativeCreate(byte[] data, long texture);
	private native long nativeCreate(String path);
	private static native void native_setScale(long ninePatch, float scale);
	private static native int native_getIntrinsicWidth(long ninePatch);
	private static native int native_getIntrinsicHeight(long ninePatch);
	private static native boolean native_getPadding(long ninePatch, int[] out);
}
