package de.nexumia.atl.conformance;

import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.AbsoluteSizeSpan;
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
	 * comes last. Compose's inline code is such a pair. */
	public void testSpansCombine() {
		String code = "iiiiiiiiii";
		SpannableString text = new SpannableString(code);
		text.setSpan(new TypefaceSpan("monospace"), 0, code.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		text.setSpan(new AbsoluteSizeSpan(16), 0, code.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		TextPaint paint = new TextPaint();
		paint.setTextSize(30);
		Layout l = StaticLayout.Builder.obtain(text, 0, text.length(), paint, 1000).build();
		TextPaint mono = new TextPaint();
		mono.setTypeface(Typeface.MONOSPACE);
		mono.setTextSize(16);
		assertEquals(mono.measureText(code), l.getLineWidth(0), 1.5f);
	}
}
