package android.text;

import android.graphics.Paint;

/* ATL lays out all text with Pango; isBoring() reports "not boring", so callers take the
 * StaticLayout path, and a BoringLayout is an ordinary single-paragraph layout */
public class BoringLayout extends Layout {

	public BoringLayout(CharSequence source, TextPaint paint, int outerwidth, Layout.Alignment align, float spacingMult, float spacingAdd, BoringLayout.Metrics metrics, boolean includePad) {
		super(source, paint, outerwidth, align, spacingMult, spacingAdd);
	}

	public BoringLayout(CharSequence source, TextPaint paint, int outerWidth, Layout.Alignment align, float spacingMult, float spacingAdd, BoringLayout.Metrics metrics, boolean includePad, TextUtils.TruncateAt ellipsize, int ellipsizedWidth) {
		this(source, paint, outerWidth, align, spacingMult, spacingAdd, metrics, includePad);
	}

	public BoringLayout(CharSequence source, TextPaint paint, int outerWidth, Layout.Alignment align, float spacingMult, float spacingAdd, BoringLayout.Metrics metrics, boolean includePad, TextUtils.TruncateAt ellipsize, int ellipsizedWidth, boolean useFallbackLineSpacing) {
		this(source, paint, outerWidth, align, spacingMult, spacingAdd, metrics, includePad);
	}

	public static BoringLayout make(CharSequence source, TextPaint paint, int outerWidth, Layout.Alignment align, float spacingMult, float spacingAdd, BoringLayout.Metrics metrics, boolean includePad) {
		return new BoringLayout(source, paint, outerWidth, align, spacingMult, spacingAdd, metrics, includePad);
	}

	public static BoringLayout make(CharSequence source, TextPaint paint, int outerWidth, Layout.Alignment align, float spacingMult, float spacingAdd, BoringLayout.Metrics metrics, boolean includePad, TextUtils.TruncateAt ellipsize, int ellipsizedWidth) {
		return new BoringLayout(source, paint, outerWidth, align, spacingMult, spacingAdd, metrics, includePad);
	}

	public boolean isFallbackLineSpacingEnabled() { return false; }

	public static class Metrics extends Paint.FontMetricsInt {
		public int width;
	}

	public static Metrics isBoring(CharSequence source, TextPaint paint, Metrics metrics) {
		return null;
	}

	public static Metrics isBoring(CharSequence source, TextPaint paint) {
		return null;
	}

	public static Metrics isBoring(CharSequence text, TextPaint paint, TextDirectionHeuristic textDir, boolean useFallbackLineSpacing, Metrics metrics) {
		return null;
	}
}
