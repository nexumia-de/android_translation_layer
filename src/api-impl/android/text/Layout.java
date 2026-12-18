package android.text;

import android.atl.GskCanvas;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.text.style.CharacterStyle;
import android.text.style.ReplacementSpan;

public class Layout {

	public enum Alignment {
		ALIGN_NORMAL,
		ALIGN_OPPOSITE,
		ALIGN_CENTER,
		ALIGN_LEFT,
		ALIGN_RIGHT,
	}

	public class Directions {}

	long layout; // native PangoLayout
	private CharSequence text;
	private TextPaint paint;
	private float spacing_mult;
	private float spacing_add;
	private Alignment align;

	protected Layout(CharSequence text, TextPaint paint, int width, Layout.Alignment align, float spacingMult, float spacingAdd) {
		if (text instanceof Spanned) {
			Spanned spanned = (Spanned)text;
			// call every ReplacementSpan.getSize method to prevent "PlaceholderSpan is not laid out yet." errors in ComposeUI
			for (ReplacementSpan span : spanned.getSpans(0, spanned.length(), ReplacementSpan.class))
				span.getSize(paint, text, spanned.getSpanStart(span), spanned.getSpanEnd(span), paint.getFontMetricsInt());
		}
		String str = text != null ? text.toString() : "";
		if (text instanceof Spanned) {
			/* Pango gets an object replacement character for each UTF-16 unit of a
			 * ReplacementSpan (the offsets stay the same): a line may break before and
			 * after the span, as before an image, also when its text starts with a space */
			Spanned spanned = (Spanned)text;
			char[] chars = null;
			for (ReplacementSpan span : spanned.getSpans(0, spanned.length(), ReplacementSpan.class)) {
				int start = spanned.getSpanStart(span);
				int end = spanned.getSpanEnd(span);
				if (start < 0 || end <= start || end > str.length())
					continue;
				if (chars == null)
					chars = str.toCharArray();
				java.util.Arrays.fill(chars, start, end, '\uFFFC');
			}
			if (chars != null)
				str = new String(chars);
		}
		/* getText() returns the text as given, with its spans (AOSP; React Native casts it to Spanned) */
		this.text = text != null ? text : "";
		this.paint = paint;
		this.spacing_mult = spacingMult;
		this.spacing_add = spacingAdd;
		layout = native_constructor(str, paint.paint, width);
		if (text instanceof Spanned)
			applyCharacterStyles((Spanned)text, paint);
		if (text instanceof Spanned) {
			/* the text of a ReplacementSpan takes the room the span asks for, e.g. the
			 * placeholder of an icon that Compose draws inside a text */
			Spanned spanned = (Spanned)text;
			for (ReplacementSpan span : spanned.getSpans(0, spanned.length(), ReplacementSpan.class)) {
				int start = spanned.getSpanStart(span);
				int end = spanned.getSpanEnd(span);
				if (start < 0 || end <= start)
					continue;
				Paint.FontMetricsInt metrics = paint.getFontMetricsInt();
				int size = span.getSize(paint, text, start, end, metrics);
				native_set_replacement(layout, start, end, size, metrics.ascent, metrics.descent);
			}
		}
		setAlignment(align);
	}

	/* Colors, underlines, bold, italic, other fonts and sizes of the text's spans, taken
	 * from what each span does to a copy of the paint (as Android draws them), so spans
	 * of apps and of Compose (TypefaceSpan, TextDecorationSpan, ...) work alike. Without
	 * this, links and markdown in Compose texts were plain text. */
	/* one per thread: Paint has no finalizer that frees its native part */
	private static final ThreadLocal<TextPaint> SPAN_PAINT = new ThreadLocal<TextPaint>() {
		@Override
		protected TextPaint initialValue() {
			return new TextPaint();
		}
	};

	/* Like Android's TextLine, all spans over a stretch of text change one paint, in their
	 * order: a stretch with a TypefaceSpan (monospace) and a size span is monospace in that
	 * size. Applied one by one from the text's paint, the last span's whole font won, and
	 * the Claude app's inline code was drawn in the body font next to its monospace box. */
	private void applyCharacterStyles(Spanned spanned, TextPaint paint) {
		CharacterStyle[] spans = spanned.getSpans(0, spanned.length(), CharacterStyle.class);
		if (spans == null || spans.length == 0)
			return;
		java.util.TreeSet<Integer> bounds = new java.util.TreeSet<>();
		for (CharacterStyle span : spans) {
			if (span instanceof ReplacementSpan)
				continue;
			int start = spanned.getSpanStart(span);
			int end = spanned.getSpanEnd(span);
			if (start < 0 || end <= start)
				continue;
			bounds.add(start);
			bounds.add(end);
		}
		if (bounds.isEmpty())
			return;
		TextPaint span_paint = SPAN_PAINT.get();
		int from = bounds.first();
		for (Integer to : bounds.tailSet(from, false)) {
			boolean any = false;
			span_paint.set((android.graphics.Paint)paint);
			span_paint.bgColor = 0;
			span_paint.linkColor = paint.linkColor;
			span_paint.density = paint.density;
			for (CharacterStyle span : spans) {
				if (span instanceof ReplacementSpan)
					continue;
				if (spanned.getSpanStart(span) > from || spanned.getSpanEnd(span) < to)
					continue;
				try {
					span.updateDrawState(span_paint);
					any = true;
				} catch (RuntimeException e) {
				}
			}
			if (any)
				native_apply_style(layout, from, to, paint.paint, span_paint.paint, span_paint.bgColor,
				                   span_paint.isUnderlineText() && !paint.isUnderlineText(),
				                   span_paint.isStrikeThruText() && !paint.isStrikeThruText());
			from = to;
		}
	}

	void setAlignment(Alignment align) {
		this.align = align;
		if (align != null)
			native_set_alignment(layout, align.ordinal());
	}

	public int getLineCount() {
		return native_get_line_count(layout);
	}

	public float getLineWidth(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return native_get_line_width(layout, line);
	}

	public float getLineMax(int line) {
		return getLineWidth(line);
	}

	public TextPaint getPaint() {
		return paint;
	}

	public int getEllipsisCount(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return native_get_ellipsis_count(layout, line);
	}

	public CharSequence getText() { return text; }

	public int getWidth() {
		return native_get_width(layout);
	}

	public int getHeight() {
		return native_get_height(layout);
	}

	public void draw(Canvas canvas) {
		if (canvas instanceof GskCanvas) {
			Shader shader = paint.getShader();
			float[] geometry = new float[4];
			int gradient = shader != null ? shader.getGradient(geometry) : Shader.GRADIENT_NONE;
			if (gradient != Shader.GRADIENT_NONE)
				native_draw_gradient(layout, ((GskCanvas)canvas).snapshot, paint.paint, gradient, geometry,
				                     shader.getGradientColors(), shader.getGradientOffsets(), shader.isGradientRepeating());
			else
				native_draw(layout, ((GskCanvas)canvas).snapshot, paint.paint);
		} else
			native_draw_custom_canvas(layout, canvas, paint);
	}

	/* A run of text for a Canvas other than GskCanvas (e.g. of a Bitmap), in the paint of
	 * the spans over it: their colors, fonts and sizes, as Pango laid it out. */
	private void drawRun(Canvas canvas, String run, int offset, float x, float baseline, float top, float bottom, float width) {
		TextPaint run_paint = paint;
		if (text instanceof Spanned) {
			Spanned spanned = (Spanned)text;
			run_paint = SPAN_PAINT.get();
			run_paint.set((android.graphics.Paint)paint);
			run_paint.bgColor = 0;
			run_paint.linkColor = paint.linkColor;
			run_paint.density = paint.density;
			for (CharacterStyle span : spanned.getSpans(offset, offset + 1, CharacterStyle.class)) {
				if (span instanceof ReplacementSpan || spanned.getSpanStart(span) > offset || spanned.getSpanEnd(span) <= offset)
					continue;
				try {
					span.updateDrawState(run_paint);
				} catch (RuntimeException e) {
				}
			}
			if ((run_paint.bgColor >>> 24) != 0) {
				Paint bg = new Paint();
				bg.setColor(run_paint.bgColor);
				canvas.drawRect(x, top, x + width, bottom, bg);
			}
		}
		canvas.drawText(run, 0, run.length(), x, baseline, run_paint);
	}

	public void draw(Canvas canvas, Path selectionHighlight, Paint paint, int selectionOffset) {
		draw(canvas);
	}

	public int getParagraphDirection(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return /*DIR_LEFT_TO_RIGHT*/ 1;
	}

	public static float getDesiredWidth(CharSequence source, int start, int end, TextPaint paint) {
		return getDesiredWidth(source.subSequence(start, end), paint);
	}

	public static float getDesiredWidth(CharSequence source, TextPaint paint) {
		/* through the constructor, for the widths of replacement spans */
		Layout layout = new Layout(source, paint, -1, null, 1, 0);
		float width = native_get_desired_width(layout.layout);
		native_free(layout.layout);
		layout.layout = 0;
		return width;
	}

	public int getLineBaseline(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return native_get_line_baseline(layout, line);
	}

	public int getLineAscent(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return native_get_line_ascent(layout, line);
	}

	public int getLineDescent(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return native_get_line_descent(layout, line);
	}

	public int getTopPadding() { return -5; }

	public int getBottomPadding() { return 5; }

	public boolean isRtlCharAt(int offset) { return false; }

	public float getSecondaryHorizontal(int offset) {
		if (getLineDirections(0) == null)
			throw new NullPointerException();
		return native_get_secondary_horizontal(layout, offset);
	}

	public int getLineForVertical(int y) {
		return native_get_line_for_vertical(layout, y);
	}

	public int getOffsetForHorizontal(int line, float x) {
		if (getLineDirections(0) == null)
			throw new NullPointerException();
		return native_get_offset_for_horizontal(layout, line, x);
	}

	public float getPrimaryHorizontal(int offset) {
		if (getLineDirections(0) == null)
			throw new NullPointerException();
		return native_get_primary_horizontal(layout, offset);
	}

	public int getLineForOffset(int offset) {
		return native_get_line_for_offset(layout, offset);
	}

	/* Android keeps one more line top than lines: getLineTop(getLineCount()) is the
	 * bottom of the last line, and getLineBottom(line) is getLineTop(line + 1), so
	 * getLineBottom(-1) is the top of the first line. Compose asks for that when the
	 * only line of a text field is empty (TextLayout.getLineBottom). */
	public int getLineTop(int line) {
		int count = getLineCount();
		if (line < 0 || line > count)
			throw new ArrayIndexOutOfBoundsException();
		if (line == count)
			return count == 0 ? 0 : native_get_line_bottom(layout, line - 1);
		return native_get_line_top(layout, line);
	}

	public int getLineBottom(int line) {
		int count = getLineCount();
		if (line < -1 || line >= count)
			throw new ArrayIndexOutOfBoundsException();
		if (line == -1)
			return count == 0 ? 0 : native_get_line_top(layout, 0);
		return native_get_line_bottom(layout, line);
	}

	public float getLineLeft(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return native_get_line_left(layout, line);
	}

	public float getLineRight(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return native_get_line_right(layout, line);
	}

	public int getLineStart(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return native_get_line_start(layout, line);
	}

	public int getLineEnd(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return native_get_line_end(layout, line);
	}

	public boolean isSpanned() {
		return text instanceof Spanned;
	}

	public void increaseWidthTo(int width) {
		if (width < getWidth())
			throw new RuntimeException("cannot decrease width");
		native_set_width(layout, width);
	}

	public float getSpacingMultiplier() {
		return spacing_mult;
	}

	public float getSpacingAdd() {
		return spacing_add;
	}

	public float getSpacing_add() {
		return spacing_add;
	}

	/* One rectangle per line the range covers. Compose takes a link's touch area
	 * (TextLinkScope) and the selection highlight from this path; while it stayed
	 * empty, links in Compose texts could not be tapped. */
	public void getSelectionPath(int start, int end, Path path) {
		path.reset();
		if (start == end)
			return;
		if (start > end) {
			int tmp = start;
			start = end;
			end = tmp;
		}
		int length = text.length();
		start = Math.max(0, Math.min(start, length));
		end = Math.max(0, Math.min(end, length));
		if (start == end)
			return;
		int lineCount = getLineCount();
		int firstLine = getLineForOffset(start);
		int lastLine = getLineForOffset(end);
		for (int line = firstLine; line <= lastLine && line < lineCount; line++) {
			int lineStart = getLineStart(line);
			int lineEnd = getLineEnd(line);
			int s = Math.max(start, lineStart);
			int e = Math.min(end, lineEnd);
			if (s >= e)
				continue;
			float left = getPrimaryHorizontal(s);
			/* an offset at the line's end is the next line's start, so take the line's right edge */
			float right = (e == lineEnd && line < lineCount - 1) ? getLineRight(line) : getPrimaryHorizontal(e);
			if (right < left) {
				float tmp = left;
				left = right;
				right = tmp;
			}
			if (right == left)
				continue;
			path.addRect(left, getLineTop(line), right, getLineBottom(line), Path.Direction.CW);
		}
	}

	public int getParagraphRight(int line) {
		return getWidth();
	}

	public int getParagraphLeft(int line) {
		return 0;
	}

	public Alignment getParagraphAlignment(int line) {
		return align;
	}

	public Alignment getAlignment() {
		return align;
	}

	public int getOffsetToRightOf(int offset) {
		if (getLineDirections(0) == null)
			throw new NullPointerException();
		return offset;
	}

	public int getOffsetToLeftOf(int offset) {
		if (getLineDirections(0) == null)
			throw new NullPointerException();
		return offset;
	}

	public Directions getLineDirections(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return new Directions();
	}

	/* without the line's trailing spaces and its '\n', as on Android */
	public int getLineVisibleEnd(int line) {
		int start = getLineStart(line);
		int end = getLineEnd(line);
		while (end > start) {
			char c = text.charAt(end - 1);
			if (c != ' ' && c != '\t' && c != '\n')
				break;
			end--;
		}
		return end;
	}

	public boolean getLineContainsTab(int line) { return text.toString().split("\n")[line].contains("\t"); }

	public int getEllipsizedWidth() {
		return getWidth();
	}

	public int getEllipsisStart(int line) {
		if (line < 0 || line >= getLineCount())
			throw new ArrayIndexOutOfBoundsException();
		return 0;
	}

	protected static native long native_constructor(String text, long paint, int width);
	protected native void native_set_width(long layout, int width);
	protected native void native_set_alignment(long layout, int align);
	protected native int native_get_width(long layout);
	protected native int native_get_height(long layout);
	protected native int native_get_line_count(long layout);
	protected native int native_get_line_start(long layout, int line);
	protected native int native_get_line_end(long layout, int line);
	protected native int native_get_line_top(long layout, int line);
	protected native int native_get_line_bottom(long layout, int line);
	protected native int native_get_line_left(long layout, int line);
	protected native int native_get_line_right(long layout, int line);
	protected native float native_get_line_width(long layout, int line);
	protected native void native_apply_style(long layout, int start, int end, long base_paint, long span_paint, int bg_color, boolean underline, boolean strike_thru);
	protected native void native_set_replacement(long layout, int start, int end, int width, int ascent, int descent);
	protected native int native_get_line_baseline(long layout, int line);
	protected native int native_get_line_ascent(long layout, int line);
	protected native int native_get_line_descent(long layout, int line);
	protected native int native_get_line_for_vertical(long layout, int y);
	protected native void native_set_ellipsize(long layout, int ellipsize_mode, float ellipsize_width);
	protected native int native_get_ellipsis_count(long layout, int line);
	protected native void native_draw(long layout, long snapshot, long paint);
	protected native void native_draw_gradient(long layout, long snapshot, long paint, int gradient, float[] geometry, int[] colors, float[] offsets, boolean repeating);
	protected native void native_draw_custom_canvas(long layout, Canvas canvas, Paint paint);
	protected native int native_get_line_for_offset(long layout, int offset);
	protected native float native_get_primary_horizontal(long layout, int offset);
	protected native float native_get_secondary_horizontal(long layout, int offset);
	protected native int native_get_offset_for_horizontal(long layout, int line, float x);
	protected static native float native_get_desired_width(long layout);
	protected static native void native_free(long layout);

	public interface TextInclusionStrategy {
		boolean isSegmentInside(android.graphics.RectF segmentBounds, android.graphics.RectF area);
	}

	public final int getLineBottom(int line, boolean includeLineSpacing) {
		return getLineBottom(line);
	}

	public int getLineBounds(int line, android.graphics.Rect bounds) {
		if (bounds != null)
			bounds.set(0, getLineTop(line), getWidth(), getLineBottom(line));
		return getLineBottom(line);
	}
}
