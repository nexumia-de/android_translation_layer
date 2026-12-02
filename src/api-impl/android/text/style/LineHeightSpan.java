package android.text.style;

public interface LineHeightSpan {

	public interface WithDensity extends LineHeightSpan {
		void chooseHeight(CharSequence text, int start, int end, int spanstartv, int lineHeight, android.graphics.Paint.FontMetricsInt fm, android.text.TextPaint paint);
	}
}
