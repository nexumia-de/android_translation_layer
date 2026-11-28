package android.text.style;

import android.text.ParcelableSpan;
import android.text.TextPaint;

public class ScaleXSpan extends MetricAffectingSpan implements ParcelableSpan {
	private final float proportion;

	public ScaleXSpan(float proportion) {
		this.proportion = proportion;
	}

	public float getScaleX() {
		return proportion;
	}

	public void updateDrawState(TextPaint ds) {
		ds.setTextScaleX(ds.getTextScaleX() * proportion);
	}

	@Override
	public void updateMeasureState(TextPaint ds) {
		ds.setTextScaleX(ds.getTextScaleX() * proportion);
	}
}
