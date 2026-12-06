package de.nexumia.atl.conformance;

import android.net.Uri;
import java.util.Arrays;
import junit.framework.TestCase;

public class UriTest extends TestCase {
	public void testParse() {
		Uri uri = Uri.parse("https://user@example.org:8080/a/b%20c?x=1&y=two%20words#frag");
		assertEquals("https", uri.getScheme());
		assertEquals("example.org", uri.getHost());
		assertEquals(8080, uri.getPort());
		assertEquals("user@example.org:8080", uri.getAuthority());
		assertEquals("/a/b c", uri.getPath());
		assertEquals("/a/b%20c", uri.getEncodedPath());
		assertEquals(Arrays.asList("a", "b c"), uri.getPathSegments());
		assertEquals("b c", uri.getLastPathSegment());
		assertEquals("two words", uri.getQueryParameter("y"));
		assertNull(uri.getQueryParameter("z"));
		assertEquals("frag", uri.getFragment());
	}

	public void testBuilder() {
		Uri uri = new Uri.Builder().scheme("content").authority("a.b").appendPath("x y").appendQueryParameter("k", "v&w").build();
		assertEquals("content://a.b/x%20y?k=v%26w", uri.toString());
	}

	public void testOpaqueAndEquality() {
		Uri mail = Uri.parse("mailto:someone@example.org");
		assertTrue(mail.isOpaque());
		assertEquals("someone@example.org", mail.getSchemeSpecificPart());
		assertEquals(Uri.parse("a://b/c"), Uri.parse("a://b/c"));
		assertEquals("content://a/b/7", Uri.withAppendedPath(Uri.parse("content://a/b"), "7").toString());
	}
}
