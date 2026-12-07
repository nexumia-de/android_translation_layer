package de.nexumia.atl.conformance;

import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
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
}
