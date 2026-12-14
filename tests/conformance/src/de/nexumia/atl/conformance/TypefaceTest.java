package de.nexumia.atl.conformance;

import android.graphics.Typeface;
import android.test.AndroidTestCase;

/** The weight and slant a Typeface asks for; a font file's own weight needs a font asset. */
public class TypefaceTest extends AndroidTestCase {
	public void testWeightOfStyles() {
		assertEquals(400, Typeface.DEFAULT.getWeight());
		assertEquals(700, Typeface.DEFAULT_BOLD.getWeight());
		assertEquals(700, Typeface.create(Typeface.DEFAULT, Typeface.BOLD).getWeight());
		assertTrue(Typeface.create(Typeface.DEFAULT, Typeface.BOLD).isBold());
	}

	public void testCreateWithWeight() {
		Typeface medium = Typeface.create(Typeface.DEFAULT, 500, false);
		assertEquals(500, medium.getWeight());
		assertFalse(medium.isBold());
		assertFalse(medium.isItalic());
		Typeface heavy = Typeface.create(Typeface.DEFAULT, 800, true);
		assertEquals(800, heavy.getWeight());
		assertTrue(heavy.isBold());
		assertTrue(heavy.isItalic());
	}
}
