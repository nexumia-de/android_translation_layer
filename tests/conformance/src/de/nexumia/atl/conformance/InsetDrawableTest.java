package de.nexumia.atl.conformance;

import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.test.AndroidTestCase;

/** InsetDrawable: the insets shrink the child's bounds and add to padding and intrinsic size. */
public class InsetDrawableTest extends AndroidTestCase {

	public void testChildBoundsAreInset() {
		ColorDrawable child = new ColorDrawable(Color.RED);
		InsetDrawable inset = new InsetDrawable(child, 1, 2, 3, 4);
		inset.setBounds(10, 10, 110, 60);
		assertEquals(new Rect(11, 12, 107, 56), child.getBounds());
	}

	public void testPaddingIsInsetPlusChildPadding() {
		ShapeDrawable child = new ShapeDrawable();
		child.setPadding(5, 5, 5, 5);
		InsetDrawable inset = new InsetDrawable(child, 1, 2, 3, 4);
		Rect padding = new Rect();
		assertTrue(inset.getPadding(padding));
		assertEquals(new Rect(6, 7, 8, 9), padding);
	}

	public void testPaddingOfInsetsAlone() {
		InsetDrawable inset = new InsetDrawable(new ColorDrawable(Color.RED), 8);
		Rect padding = new Rect();
		assertTrue(inset.getPadding(padding));
		assertEquals(new Rect(8, 8, 8, 8), padding);
	}

	public void testIntrinsicSizeIncludesInsets() {
		ShapeDrawable child = new ShapeDrawable();
		child.setIntrinsicWidth(20);
		child.setIntrinsicHeight(10);
		InsetDrawable inset = new InsetDrawable(child, 1, 2, 3, 4);
		assertEquals(24, inset.getIntrinsicWidth());
		assertEquals(16, inset.getIntrinsicHeight());
	}
}
