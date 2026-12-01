package android.text.style;

import android.graphics.Typeface;

import android.text.TextPaint;

import android.text.ParcelableSpan;

public class StyleSpan extends MetricAffectingSpan implements ParcelableSpan {

	private int style;

	public StyleSpan(int style) {
		this.style = style;
	}

	public int getStyle() {
		return style;
	}

	@Override
	public void updateDrawState(TextPaint tp) {
		apply(tp);
	}

	@Override
	public void updateMeasureState(TextPaint tp) {
		apply(tp);
	}

	private void apply(TextPaint tp) {
		Typeface old = tp.getTypeface();
		int want = (old != null ? old.getStyle() : 0) | style;
		tp.setTypeface(Typeface.create(old, want));
	}
}
