package de.nexumia.atl.conformance;

import android.content.IntentFilter;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.Base64;
import android.util.SparseArray;
import java.util.Arrays;
import junit.framework.TestCase;
import org.json.JSONObject;

public class UtilTest extends TestCase {
	/* Qt's NFC module registers a filter with a MIME type; a type needs a '/' */
	public void testIntentFilterDataType() throws Exception {
		IntentFilter filter = new IntentFilter("android.nfc.action.NDEF_DISCOVERED");
		filter.addDataType("text/plain");
		filter.addDataType("*/*");
		assertEquals(2, filter.countDataTypes());
		assertEquals("text/plain", filter.getDataType(0));
		assertTrue(filter.hasDataType("text/plain"));
		try {
			filter.addDataType("plain");
			fail("no MalformedMimeTypeException");
		} catch (IntentFilter.MalformedMimeTypeException expected) {
		}
	}

	public void testTextUtils() {
		assertTrue(TextUtils.isEmpty(null));
		assertTrue(TextUtils.isEmpty(""));
		assertFalse(TextUtils.isEmpty(" "));
		assertEquals("a, b, c", TextUtils.join(", ", Arrays.asList("a", "b", "c")));
		assertEquals(2, TextUtils.split("a,b", ",").length);
		assertEquals(0, TextUtils.split("", ",").length);
		assertTrue(TextUtils.equals(null, null));
		assertFalse(TextUtils.equals("a", null));
		assertEquals("&lt;a&amp;b&gt;", TextUtils.htmlEncode("<a&b>"));
		assertTrue(TextUtils.isDigitsOnly("0123"));
	}

	public void testBase64() {
		assertEquals("aGVsbG8=", Base64.encodeToString("hello".getBytes(), Base64.NO_WRAP));
		assertEquals("aGVsbG8=\n", Base64.encodeToString("hello".getBytes(), Base64.DEFAULT));
		assertEquals("-_8", Base64.encodeToString(new byte[] {(byte)0xfb, (byte)0xff}, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP));
		assertEquals("hello", new String(Base64.decode("aGVsbG8=", Base64.DEFAULT)));
	}

	public void testColor() {
		assertEquals(0xffff0000, Color.parseColor("#ff0000"));
		assertEquals(0x80112233, Color.parseColor("#80112233"));
		assertEquals(Color.RED, Color.parseColor("red"));
		assertEquals(0x11, Color.red(0x80112233));
		assertEquals(0x80, Color.alpha(0x80112233));
		assertEquals(0xff010203, Color.rgb(1, 2, 3));
		try {
			Color.parseColor("nonsense");
			fail("no IllegalArgumentException");
		} catch (IllegalArgumentException expected) {
		}
	}

	public void testSparseArray() {
		SparseArray<String> array = new SparseArray<>();
		array.put(5, "five");
		array.put(1, "one");
		array.put(3, "three");
		assertEquals(3, array.size());
		assertEquals(1, array.keyAt(0));
		assertEquals("five", array.valueAt(2));
		assertEquals("none", array.get(4, "none"));
		assertEquals(1, array.indexOfKey(3));
		array.delete(3);
		assertEquals(2, array.size());
		assertTrue(array.indexOfKey(3) < 0);
	}

	public void testJson() throws Exception {
		JSONObject o = new JSONObject("{\"a\":1,\"b\":[true,null,\"x\"],\"c\":{\"d\":1.5}}");
		assertEquals(1, o.getInt("a"));
		assertEquals(3, o.getJSONArray("b").length());
		assertTrue(o.getJSONArray("b").isNull(1));
		assertEquals(1.5, o.getJSONObject("c").getDouble("d"), 0);
		assertEquals("fallback", o.optString("missing", "fallback"));
	}

	/* Discord's network info module asks for the Wi-Fi signal level */
	public void testWifiSignalLevel() {
		assertEquals(0, android.net.wifi.WifiManager.calculateSignalLevel(-100, 5));
		assertEquals(4, android.net.wifi.WifiManager.calculateSignalLevel(-55, 5));
		assertEquals(2, android.net.wifi.WifiManager.calculateSignalLevel(-70, 5));
		assertTrue(android.net.wifi.WifiManager.compareSignalLevel(-60, -70) > 0);
	}
}
