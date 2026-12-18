package de.nexumia.atl.conformance;

import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ReplacementSpan;
import android.text.style.TypefaceSpan;
import junit.framework.TestCase;

public class TextLayoutTest extends TestCase {
	private static Layout layout(CharSequence text) {
		TextPaint paint = new TextPaint();
		paint.setTextSize(20);
		return StaticLayout.Builder.obtain(text, 0, text.length(), paint, 500).build();
	}

	/* Android keeps getLineCount() + 1 line tops: getLineBottom(line) is
	 * getLineTop(line + 1). Compose's TextLayout calls getLineBottom(-1) when
	 * the only line of a text field is empty. */
	public void testLineEdges() {
		for (CharSequence text : new CharSequence[] {"", "abc", "a\nb"}) {
			Layout l = layout(text);
			int count = l.getLineCount();
			assertTrue(count >= 1);
			assertEquals(l.getLineTop(0), l.getLineBottom(-1));
			assertEquals(l.getLineBottom(count - 1), l.getLineTop(count));
			for (int line = 0; line < count; line++)
				assertEquals(l.getLineTop(line + 1), l.getLineBottom(line));
		}
	}

	/* All spans over a piece of text change one paint: a monospace span and a
	 * size span on the same text give monospace in that size, whichever span
	 * comes last. Compose's inline code is such a pair, over text in an app font. */
	public void testSpansCombine() {
		String code = "iiiiiiiiii";
		SpannableString text = new SpannableString(code);
		text.setSpan(new TypefaceSpan("monospace"), 0, code.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		text.setSpan(new AbsoluteSizeSpan(16), 0, code.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		TextPaint paint = new TextPaint();
		paint.setTypeface(Typeface.SERIF);
		paint.setTextSize(30);
		Layout l = StaticLayout.Builder.obtain(text, 0, text.length(), paint, 1000).build();
		TextPaint mono = new TextPaint();
		mono.setTypeface(Typeface.MONOSPACE);
		mono.setTextSize(16);
		/* the body font's "i" is far narrower; the 10 % leave room for rounding */
		float width = mono.measureText(code);
		assertEquals(width, l.getLineWidth(0), width * 0.1f);
	}

	/* A word wider than the layout is broken, it does not run out of it. */
	public void testLongWordBreaks() {
		String word = "session_01N2a94jJSegy7A1SAcURyZ0123456789abcdefghij";
		TextPaint paint = new TextPaint();
		paint.setTextSize(20);
		Layout l = StaticLayout.Builder.obtain(word, 0, word.length(), paint, 100).build();
		assertTrue(l.getLineCount() > 1);
		for (int line = 0; line < l.getLineCount(); line++)
			assertTrue(l.getLineWidth(line) <= 100.5f);
	}

	/* A ReplacementSpan is one piece: no line ends inside its text. Compose's
	 * placeholders for inline content are such spans over a text with spaces,
	 * which may start with one. */
	public void testReplacementSpanStaysOnOneLine() {
		String before = "aa bb cc ";
		String replaced = " x y z w v";
		SpannableString text = new SpannableString(before + replaced + ". dd ee");
		text.setSpan(new ReplacementSpan() {
			@Override
			public int getSize(Paint paint, CharSequence t, int start, int end, Paint.FontMetricsInt fm) {
				return 150;
			}

			// no @Override: ATL's ReplacementSpan has no draw()
			public void draw(android.graphics.Canvas canvas, CharSequence t, int start, int end, float x, int top, int y, int bottom, Paint paint) {}
		}, before.length(), before.length() + replaced.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		TextPaint paint = new TextPaint();
		paint.setTextSize(20);
		Layout l = StaticLayout.Builder.obtain(text, 0, text.length(), paint, 200).build();
		int start = before.length(), end = start + replaced.length();
		int line = l.getLineForOffset(start);
		assertEquals(line, l.getLineForOffset(end - 1));
		assertTrue(l.getLineEnd(line) >= end);
	}
}
