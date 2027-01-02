package de.nexumia.atl.conformance;

import android.test.AndroidTestCase;
import android.util.Size;

/** android.util.Size as a value: camera code compares sizes and keys maps with them. */
public class SizeTest extends AndroidTestCase {
	public void testValue() {
		Size size = new Size(640, 480);
		assertEquals(new Size(640, 480), size);
		assertFalse(size.equals(new Size(480, 640)));
		assertFalse(size.equals(null));
		assertEquals(new Size(640, 480).hashCode(), size.hashCode());
		assertEquals("640x480", size.toString());
		assertEquals(size, Size.parseSize("640x480"));
		assertEquals(size, Size.parseSize("640*480"));
	}

	public void testNotASize() {
		for (String text : new String[] {"", "640", "x480", "640x", "axb"}) {
			try {
				Size.parseSize(text);
				fail(text);
			} catch (NumberFormatException expected) {
			}
		}
	}
}
