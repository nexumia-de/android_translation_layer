package android.graphics;

import android.atl.annotation.Export;
import java.util.Locale;

public class Paint {
	public static final int ANTI_ALIAS_FLAG = (1 << 0);
	public static final int FILTER_BITMAP_FLAG = (1 << 1);
	public static final int DITHER_FLAG = (1 << 2);
	public static final int UNDERLINE_TEXT_FLAG = (1 << 3);
	public static final int STRIKE_THRU_TEXT_FLAG = (1 << 4);
	public static final int FAKE_BOLD_TEXT_FLAG = (1 << 5);
	public static final int LINEAR_TEXT_FLAG = (1 << 6);
	public static final int SUBPIXEL_TEXT_FLAG = (1 << 7);
	public static final int DEV_KERN_TEXT_FLAG = (1 << 8);
	public static final int LCD_RENDER_TEXT_FLAG = (1 << 9);
	public static final int EMBEDDED_BITMAP_TEXT_FLAG = (1 << 10);
	public static final int AUTO_HINTING_TEXT_FLAG = (1 << 11);
	public static final int VERTICAL_TEXT_FLAG = (1 << 12);

	public long paint; // native paint
	private Xfermode xfermode;
	private Shader shader;
	private Align align = Align.CENTER;
	private ColorFilter color_filter;
	private Typeface typeface;
	/* Android's stroke width 0 (a hairline, and the default) is stored natively as 1, which GSK
	 * accepts; getStrokeWidth must still return 0, or MaterialShapeDrawable draws a black outline */
	private boolean hairline = true;
	/* drawn by Layout from the paints of a text's spans (Compose's TextDecorationSpan) */
	private boolean underline_text;
	private boolean strike_thru_text;

	public Paint() {
		paint = native_create();
	}

	public Paint(int flags) {
		this();
		setFlags(flags);
	}

	public Paint(Paint paint) {
		this.paint = native_clone(paint.paint);
		typeface = paint.typeface;
		color_filter = paint.color_filter;
		hairline = paint.hairline;
		underline_text = paint.underline_text;
		strike_thru_text = paint.strike_thru_text;
	}

	public void setColor(int color) {
		native_set_color(paint, color);
	}

	public void setColor(long color) {
		setColor(Color.toArgb(color));
	}

	public long getColorLong() {
		return Color.pack(getColor());
	}

	public void setARGB(int a, int r, int g, int b) {
		setColor(Color.argb(a, r, g, b));
	}

	@Export
	public int getColor() {
		return native_get_color(paint);
	}

	public void setAlpha(int a) {
		native_set_alpha(paint, a);
	}

	public int getAlpha() {
		return native_get_alpha(paint);
	}

	public void setAntiAlias(boolean aa) {
	}

	public boolean isAntiAlias() {
		return true;
	}

	public boolean setFontVariationSettings(String fvs) {
		return true;
	}

	public void setStrokeWidth(float width) {
		hairline = width == 0;
		native_set_stroke_width(paint, width);
	}
	public void setTextSize(float size) {
		native_set_text_size(paint, size);
	}

	public Typeface setTypeface(Typeface typeface) {
		this.typeface = typeface;
		Typeface font = typeface != null ? typeface : Typeface.DEFAULT;
		System.out.println("FONTDBG paint@" + System.identityHashCode(font) + " " + font.family + " " + font.weight + " " + new Throwable().getStackTrace()[1]);
		native_set_typeface(paint, font.family, font.weight, font.italic);
		return typeface;
	}
	public void getTextBounds(String text, int start, int end, Rect bounds) {
		if (end > text.length())
			end = text.length();
		native_get_text_bounds(paint, text.substring(start, end), bounds);
	}
	public void getTextBounds(char[] text, int index, int count, Rect bounds) {
		native_get_text_bounds(paint, new String(text, index, count), bounds);
	}
	/* the advance of each char, as on Android: the return value is the number of chars,
	 * not a width (a surrogate pair gets its width on the first char, 0 on the second) */
	public int getTextWidths(String text, int start, int end, float[] widths) {
		for (int i = start; i < end; i++) {
			int n = (Character.isHighSurrogate(text.charAt(i)) && i + 1 < end) ? 2 : 1;
			widths[i - start] = measureText(text, i, i + n);
			if (n == 2)
				widths[++i - start] = 0;
		}
		return end - start;
	}

	public int getTextWidths(CharSequence text, int start, int end, float[] widths) {
		return getTextWidths(text.toString(), start, end, widths);
	}

	public int getTextWidths(char[] text, int index, int count, float[] widths) {
		return getTextWidths(new String(text, index, count), 0, count, widths);
	}

	public int getTextWidths(String text, float[] widths) {
		return getTextWidths(text, 0, text.length(), widths);
	}
	public void setFilterBitmap(boolean filter) {}

	public void setFlags(int flags) {
		if ((flags & ANTI_ALIAS_FLAG) != 0)
			setAntiAlias(true);
		underline_text = (flags & UNDERLINE_TEXT_FLAG) != 0;
		strike_thru_text = (flags & STRIKE_THRU_TEXT_FLAG) != 0;
	}

	public void setStyle(Style style) {
		native_set_style(paint, style.ordinal());
	}

	public float ascent() {
		return -getTextSize();
	}

	public float measureText(char[] text, int index, int count) { return 10; }
	public float measureText(String text, int start, int end) {
		return (end - start) * getTextSize() * .6f;
	}
	public float measureText(String text) {
		return measureText(text, 0, text.length());
	}
	public float measureText(CharSequence text, int start, int end) {
		return measureText(text.toString(), start, end);
	}

	public ColorFilter setColorFilter(ColorFilter colorFilter) {
		native_set_color_filter(paint, colorFilter != null ? colorFilter.toColorMatrix() : null);
		color_filter = colorFilter;
		return colorFilter;
	}

	public ColorFilter getColorFilter() {
		return color_filter;
	}

	public Shader setShader(Shader shader) {
		this.shader = shader;
		return shader;
	}

	public enum Style {
		/**
		 * Geometry and text drawn with this style will be filled, ignoring all
		 * stroke-related settings in the paint.
		 */
		FILL,
		/**
		 * Geometry and text drawn with this style will be stroked, respecting
		 * the stroke-related fields on the paint.
		 */
		STROKE,
		/**
		 * Geometry and text drawn with this style will be both filled and
		 * stroked at the same time, respecting the stroke-related fields on
		 * the paint. This mode can give unexpected results if the geometry
		 * is oriented counter-clockwise. This restriction does not apply to
		 * either FILL or STROKE.
		 */
		FILL_AND_STROKE;

		public static final Style values[] = Style.values();
	}

	public static class FontMetrics {
		/**
		 * The maximum distance above the baseline for the tallest glyph in
		 * the font at a given text size.
		 */
		public float top;
		/**
		 * The recommended distance above the baseline for singled spaced text.
		 */
		public float ascent;
		/**
		 * The recommended distance below the baseline for singled spaced text.
		 */
		public float descent;
		/**
		 * The maximum distance below the baseline for the lowest glyph in
		 * the font at a given text size.
		 */
		public float bottom;
		/**
		 * The recommended additional space to add between lines of text.
		 */
		public float leading;
	}

	public static class FontMetricsInt {
		public int top;
		public int ascent;
		public int descent;
		public int bottom;
		public int leading;

		@Override
		public String toString() {
			return "FontMetricsInt: top=" + top + " ascent=" + ascent + " descent=" + descent + " bottom=" + bottom + " leading=" + leading;
		}
	}

	public int getFlags() {
		return (underline_text ? UNDERLINE_TEXT_FLAG : 0) | (strike_thru_text ? STRIKE_THRU_TEXT_FLAG : 0);
	}

	public boolean isUnderlineText() {
		return underline_text;
	}

	public boolean isStrikeThruText() {
		return strike_thru_text;
	}

	public /*native*/ int getHinting() { return 0; }
	public /*native*/ void setHinting(int mode) {}

	public /*native*/ void setDither(boolean dither) {}
	public boolean isDither() {
		return false;
	}

	public /*native*/ void setLinearText(boolean linearText) {}
	public /*native*/ void setSubpixelText(boolean subpixelText) {}
	public void setUnderlineText(boolean underlineText) {
		underline_text = underlineText;
	}
	public void setStrikeThruText(boolean strikeThruText) {
		strike_thru_text = strikeThruText;
	}
	public /*native*/ void setFakeBoldText(boolean fakeBoldText) {}

	public float getStrokeWidth() {
		return hairline ? 0 : native_get_stroke_width(paint);
	}

	public /*native*/ float getStrokeMiter() { return 0; }
	public /*native*/ void setStrokeMiter(float miter) {}
	public /*native*/ float getTextSize() {
		return native_get_text_size(paint);
	}

	public /*native*/ float getTextScaleX() { return 0; }
	public /*native*/ void setTextScaleX(float scaleX) {}
	public /*native*/ float getTextSkewX() { return 0; }
	public /*native*/ void setTextSkewX(float skewX) {}

	public /*native*/ float descent() { return 0; }
	public float getFontMetrics(FontMetrics metrics) {
		return native_get_font_metrics(paint, metrics);
	}
	public int getFontMetricsInt(FontMetricsInt fmi) {
		return native_get_font_metrics_int(paint, fmi);
	}

	private int shadowLayerColor;

	public void setShadowLayer(float radius, float dx, float dy, int color) {
		shadowLayerColor = radius > 0 ? color : 0;
		shadow_layer = radius > 0;
		native_set_shadow_layer(paint, radius, dx, dy, color);
	}

	private boolean shadow_layer;
	private static native void native_set_shadow_layer(long paint, float radius, float dx, float dy, int color);

	public int getShadowLayerColor() { return shadowLayerColor; }

	public Xfermode setXfermode(Xfermode xfermode) {
		this.xfermode = xfermode;
		return xfermode;
	}

	public Xfermode getXfermode() {
		return xfermode;
	}

	/* for GskCanvas, which has no transfer modes: whether drawing with this paint removes what is
	 * below instead of painting over it, so that drawing it plainly would be wrong */
	/* the PorterDuff.Mode's number of the transfer mode, or -1 without one */
	public int atlPorterDuffMode() {
		if (!(xfermode instanceof PorterDuffXfermode))
			return -1;
		return ((PorterDuffXfermode)xfermode).porterDuffMode;
	}

	public boolean atlXfermodeErases() {
		if (!(xfermode instanceof PorterDuffXfermode))
			return false;
		int mode = ((PorterDuffXfermode)xfermode).porterDuffMode;
		return mode == PorterDuff.Mode.CLEAR.nativeInt || mode == PorterDuff.Mode.DST_OUT.nativeInt;
	}

	public void setBlendMode(BlendMode blendmode) {
		setXfermode(blendmode == null ? null : blendmode.getXfermode());
	}

	public BlendMode getBlendMode() {
		if (this.xfermode instanceof PorterDuffXfermode) {
			return BlendMode.fromValue(((PorterDuffXfermode)this.xfermode).porterDuffMode);
		}
		return null;
	}

	public void setLetterSpacing(float spacing) {}

	public enum Cap {
		/**
		 * The stroke ends with the path, and does not project beyond it.
		 */
		BUTT,
		/**
		 * The stroke projects out as a semicircle, with the center at the
		 * end of the path.
		 */
		ROUND,
		/**
		 * The stroke projects out as a square, with the center at the end
		 * of the path.
		 */
		SQUARE;

		public static final Cap values[] = Cap.values();
	}

	public enum Join {
		/**
		 * The outer edges of a join meet at a sharp angle
		 */
		MITER,
		/**
		 * The outer edges of a join meet in a circular arc.
		 */
		ROUND,
		/**
		 * The outer edges of a join meet with a straight line
		 */
		BEVEL;

		public static final Join values[] = Join.values();
	}

	public enum Align {
		LEFT,
		CENTER,
		RIGHT,
	}

	public void setStrokeCap(Cap cap) {
		native_set_stroke_cap(paint, cap.ordinal());
	}

	public void setStrokeJoin(Join join) {
		native_set_stroke_join(paint, join.ordinal());
	}

	public Typeface getTypeface() {
		return typeface != null ? typeface : Typeface.DEFAULT;
	}

	public void setTextAlign(Align align) {
		this.align = align;
		native_set_text_align(paint, align.ordinal());
	}

	public Shader getShader() {
		return shader;
	}

	public PathEffect getPathEffect() {
		return new PathEffect();
	}

	public PathEffect setPathEffect(PathEffect effect) {
		return effect;
	}

	public int breakText(char[] text, int index, int count, float maxWidth, float[] measuredWidth) { return 10; }
	public int breakText(String text, boolean measureForwards, float maxWidth, float[] measuredWidth) { return 10; }
	public int breakText(CharSequence text, int start, int end, boolean measureForwards, float maxWidth, float[] measuredWidth) { return 10; }

	public void clearShadowLayer() {
		setShadowLayer(0, 0, 0, 0);
	}

	public boolean hasShadowLayer() {
		return shadow_layer;
	}

	public FontMetrics getFontMetrics() {
		FontMetrics metrics = new FontMetrics();
		native_get_font_metrics(paint, metrics);
		return metrics;
	}

	public void setFontMetricsInt(FontMetricsInt fmi) {}

	public FontMetricsInt getFontMetricsInt() {
		FontMetricsInt fmi = new FontMetricsInt();
		native_get_font_metrics_int(paint, fmi);
		return fmi;
	}

	public void set(Paint paint) {
		native_recycle(this.paint);
		this.paint = native_clone(paint.paint);
		typeface = paint.typeface;
		color_filter = paint.color_filter;
		hairline = paint.hairline;
		underline_text = paint.underline_text;
		strike_thru_text = paint.strike_thru_text;
	}

	public boolean isFilterBitmap() { return false; }

	public Cap getStrokeCap() {
		return Cap.values[native_get_stroke_cap(paint)];
	}

	public Join getStrokeJoin() {
		return Join.values[native_get_stroke_join(paint)];
	}

	public Locale getTextLocale() { return Locale.getDefault(); }

	public float getLetterSpacing() { return 1.0f; }

	public Style getStyle() {
		return Style.values[native_get_style(paint)];
	}

	public Align getTextAlign() {
		return align;
	}

	public boolean hasGlyph(String text) { return false; }

	private MaskFilter maskFilter;

	public MaskFilter setMaskFilter(MaskFilter filter) {
		maskFilter = filter;
		return filter;
	}

	public MaskFilter getMaskFilter() { return maskFilter; }

	public boolean isFakeBoldText() {
		return false;
	}

	public void setFontFeatureSettings(String settings) {}

	public boolean getFillPath(Path src, Path dst) {
		return false;
	}

	public void reset() {
		native_recycle(paint);
		paint = native_create();
		xfermode = null;
		shader = null;
		align = Align.CENTER;
		color_filter = null;
		hairline = true;
	}

	private static native long native_create();
	private static native long native_clone(long paint);
	private static native void native_set_typeface(long paint, String family, int weight, boolean italic);
	private static native void native_recycle(long paint);
	private static native void native_set_color(long paint, int color);
	private static native int native_get_color(long paint);
	private static native void native_set_alpha(long paint, int alpha);
	private static native int native_get_alpha(long paint);
	private static native void native_set_style(long paint, int style);
	private static native int native_get_style(long paint);
	private static native void native_set_stroke_width(long paint, float width);
	private static native float native_get_stroke_width(long paint);
	private static native void native_set_stroke_cap(long paint, int cap);
	private static native int native_get_stroke_cap(long paint);
	private static native void native_set_stroke_join(long paint, int join);
	private static native int native_get_stroke_join(long paint);
	private static native void native_set_text_size(long paint, float size);
	private static native float native_get_text_size(long paint);
	private static native void native_set_color_filter(long paint, float[] matrix);
	private static native void native_get_text_bounds(long paint, String text, Rect bounds);
	private static native void native_set_text_align(long paint, int align);
	private static native float native_get_font_metrics(long paint, FontMetrics metrics);
	private static native int native_get_font_metrics_int(long paint, FontMetricsInt metrics);
	public String getFontFeatureSettings() {
		return null;
	}

	public String getFontVariationSettings() {
		return null;
	}

	public boolean isElegantTextHeight() {
		return false;
	}

	public void setTextLocale(java.util.Locale locale) {}

	public void setTextLocales(android.os.LocaleList locales) {}

	public android.os.LocaleList getTextLocales() {
		return android.os.LocaleList.getDefault();
	}

	/* the recommended line spacing: descent - ascent + leading */
	public float getFontSpacing() {
		FontMetricsInt fm = new FontMetricsInt();
		getFontMetricsInt(fm);
		return fm.descent - fm.ascent + fm.leading;
	}

	/* positions relative to the baseline and thicknesses like Skia's defaults for fonts without them */
	public float getUnderlinePosition() { return getTextSize() / 9f; }
	public float getUnderlineThickness() { return getTextSize() / 18f; }
	public float getStrikeThruPosition() { return -getTextSize() * 0.28f; }
	public float getStrikeThruThickness() { return getTextSize() / 18f; }

	public void getTextBounds(CharSequence text, int start, int end, Rect bounds) {
		getTextBounds(text.toString(), start, end, bounds);
	}

	public int getOffsetForAdvance(CharSequence text, int start, int end, int contextStart, int contextEnd, boolean isRtl, float advance) {
		int offset = start;
		while (offset < end) {
			int next = offset + (Character.isHighSurrogate(text.charAt(offset)) && offset + 1 < end ? 2 : 1);
			if (measureText(text, start, next) > advance)
				break;
			offset = next;
		}
		return offset;
	}
}
