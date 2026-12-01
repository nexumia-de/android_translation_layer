package android.text.style;

import android.graphics.Typeface;

import android.text.TextPaint;

public class AbsoluteSizeSpan extends MetricAffectingSpan {
	private int size;
	private boolean dip;

	public AbsoluteSizeSpan() {}
	public AbsoluteSizeSpan(int size) {
		this(size, false);
	}
	public AbsoluteSizeSpan(int size, boolean dip) {
		this.size = size;
		this.dip = dip;
	}

	public int getSize() {
		return size;
	}

	public boolean getDip() {
		return dip;
	}

	@Override
	public void updateDrawState(TextPaint tp) {
		updateMeasureState(tp);
	}

	@Override
	public void updateMeasureState(TextPaint tp) {
		tp.setTextSize(dip ? size * tp.density : size);
	}
}
