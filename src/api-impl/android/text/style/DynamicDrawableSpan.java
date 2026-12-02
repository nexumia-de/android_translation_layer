package android.text.style;

import android.graphics.drawable.Drawable;

public abstract class DynamicDrawableSpan extends ReplacementSpan {
	public static final int ALIGN_BOTTOM = 0;
	public static final int ALIGN_BASELINE = 1;
	public static final int ALIGN_CENTER = 2;

	protected final int mVerticalAlignment;

	public DynamicDrawableSpan() {
		mVerticalAlignment = ALIGN_BOTTOM;
	}

	protected DynamicDrawableSpan(int verticalAlignment) {
		mVerticalAlignment = verticalAlignment;
	}

	public int getVerticalAlignment() {
		return mVerticalAlignment;
	}

	public abstract Drawable getDrawable();
}
