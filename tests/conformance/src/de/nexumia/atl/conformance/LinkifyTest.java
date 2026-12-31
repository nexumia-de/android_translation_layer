package de.nexumia.atl.conformance;

import android.text.SpannableString;
import android.text.style.URLSpan;
import android.text.util.Linkify;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import junit.framework.TestCase;

/** Linkify's public filters and addLinks() with a pattern. */
public class LinkifyTest extends TestCase {
	public void testPhoneNumberMatchFilter() {
		assertNotNull(Linkify.sPhoneNumberMatchFilter);
		String s = "a 12 34 b 030 12345";
		assertFalse(Linkify.sPhoneNumberMatchFilter.acceptMatch(s, 2, 7));
		assertTrue(Linkify.sPhoneNumberMatchFilter.acceptMatch(s, 10, s.length()));
	}

	public void testUrlMatchFilter() {
		assertNotNull(Linkify.sUrlMatchFilter);
		String s = "me@example.org example.org";
		assertFalse(Linkify.sUrlMatchFilter.acceptMatch(s, 3, 14));
		assertTrue(Linkify.sUrlMatchFilter.acceptMatch(s, 15, s.length()));
		assertTrue(Linkify.sUrlMatchFilter.acceptMatch(s, 0, 2));
	}

	public void testPhoneNumberTransformFilter() {
		assertNotNull(Linkify.sPhoneNumberTransformFilter);
		Matcher m = Pattern.compile("\\+[0-9 ()-]+[0-9]").matcher("Tel. +49 (30) 123-45.");
		assertTrue(m.find());
		assertEquals("+493012345", Linkify.sPhoneNumberTransformFilter.transformUrl(m, m.group(0)));
	}

	public void testAddLinksPattern() {
		SpannableString s = new SpannableString("Call 030 12345 or 110, not 12.");
		Pattern p = Pattern.compile("[0-9]+( [0-9]+)*");
		assertTrue(Linkify.addLinks(s, p, "tel:", Linkify.sPhoneNumberMatchFilter, Linkify.sPhoneNumberTransformFilter));
		URLSpan[] spans = s.getSpans(0, s.length(), URLSpan.class);
		assertEquals(1, spans.length);
		assertEquals("tel:03012345", spans[0].getURL());
		assertEquals(5, s.getSpanStart(spans[0]));
		assertEquals(14, s.getSpanEnd(spans[0]));
	}

	public void testAddLinksScheme() {
		SpannableString s = new SpannableString("see HTTP://a.example and b.example");
		Pattern p = Pattern.compile("(HTTP://)?[a-z]\\.example");
		assertTrue(Linkify.addLinks(s, p, "http://"));
		URLSpan[] spans = s.getSpans(0, s.length(), URLSpan.class);
		assertEquals(2, spans.length);
		assertEquals("http://a.example", spans[0].getURL());
		assertEquals("http://b.example", spans[1].getURL());

		assertFalse(Linkify.addLinks(new SpannableString("nothing"), p, "http://"));
	}
}
