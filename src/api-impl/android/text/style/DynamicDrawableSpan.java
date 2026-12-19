package android.text.style;

import android.graphics.Paint;
import android.graphics.Rect;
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

	/* AOSP: the drawable's bounds, standing on the baseline */
	@Override
	public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
		Drawable drawable = getDrawable();
		if (drawable == null)
			return 0;
		Rect rect = drawable.getBounds();
		if (fm != null) {
			fm.ascent = -rect.bottom;
			fm.descent = 0;
			fm.top = fm.ascent;
			fm.bottom = 0;
		}
		return rect.right;
	}
}
