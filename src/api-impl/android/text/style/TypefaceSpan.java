package android.text.style;

import android.graphics.Typeface;

import android.text.TextPaint;

public class TypefaceSpan extends MetricAffectingSpan {
	private String family;

	private Typeface typeface;

	public TypefaceSpan(String family) {
		this.family = family;
	}

	public TypefaceSpan(Typeface typeface) {
		this.typeface = typeface;
	}

	public Typeface getTypeface() {
		return typeface;
	}

	public String getFamily() {
		return family;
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
		if (typeface != null) {
			tp.setTypeface(typeface);
			return;
		}
		if (family == null)
			return;
		Typeface old = tp.getTypeface();
		tp.setTypeface(Typeface.create(family, old != null ? old.getStyle() : 0));
	}
}
