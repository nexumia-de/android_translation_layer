package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.NinePatchDrawable;
import android.test.AndroidTestCase;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** NinePatchDrawable made from a bitmap and a chunk: its padding is the one given to it. */
public class NinePatchPaddingTest extends AndroidTestCase {

	/* a chunk as apps build it: one stretchable area in the middle, padding 9 on all sides inside
	 * the chunk itself (which the drawable does not use) */
	private static byte[] chunk() {
		ByteBuffer b = ByteBuffer.allocate(32 + 4 * 2 + 4 * 2 + 4 * 9).order(ByteOrder.nativeOrder());
		b.put((byte)1).put((byte)2).put((byte)2).put((byte)9);
		b.putInt(0).putInt(0);
		b.putInt(9).putInt(9).putInt(9).putInt(9);
		b.putInt(0);
		b.putInt(4).putInt(8);
		b.putInt(4).putInt(8);
		for (int i = 0; i < 9; i++)
			b.putInt(1 /* NO_COLOR */);
		return b.array();
	}

	private Bitmap bitmap() {
		Bitmap bitmap = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
		bitmap.setDensity(getContext().getResources().getDisplayMetrics().densityDpi);
		return bitmap;
	}

	public void testGivenPaddingIsThePadding() {
		NinePatchDrawable d = new NinePatchDrawable(getContext().getResources(), bitmap(), chunk(), new Rect(1, 2, 3, 4), null);
		Rect padding = new Rect();
		assertTrue(d.getPadding(padding));
		assertEquals(new Rect(1, 2, 3, 4), padding);
	}

	public void testNoPaddingGiven() {
		NinePatchDrawable d = new NinePatchDrawable(getContext().getResources(), bitmap(), chunk(), null, null);
		Rect padding = new Rect(7, 7, 7, 7);
		assertFalse(d.getPadding(padding));
	}

	public void testPaddingScalesWithBitmapDensity() {
		Bitmap bitmap = bitmap();
		bitmap.setDensity(bitmap.getDensity() / 2);
		NinePatchDrawable d = new NinePatchDrawable(getContext().getResources(), bitmap, chunk(), new Rect(1, 2, 3, 4), null);
		Rect padding = new Rect();
		assertTrue(d.getPadding(padding));
		assertEquals(new Rect(2, 4, 6, 8), padding);
		assertEquals(24, d.getIntrinsicWidth());
	}

	public void testCopyKeepsPadding() {
		NinePatchDrawable d = new NinePatchDrawable(getContext().getResources(), bitmap(), chunk(), new Rect(1, 2, 3, 4), null);
		Drawable copy = d.getConstantState().newDrawable(getContext().getResources());
		Rect padding = new Rect();
		assertTrue(copy.getPadding(padding));
		assertEquals(new Rect(1, 2, 3, 4), padding);
	}
}
