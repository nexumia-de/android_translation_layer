package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.test.AndroidTestCase;

/**
 * Layers are composited at restore(). React Native rounds images with a DST_IN layer that
 * holds a black shape: the shape must cut the content, not cover it.
 */
public class SaveLayerTest extends AndroidTestCase {
	public void testDstInLayerMasksContent() {
		Bitmap bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888);
		Canvas canvas = new Canvas(bitmap);
		canvas.drawColor(Color.RED);
		int outer = canvas.saveLayer(0, 0, 40, 40, null);
		Paint green = new Paint();
		green.setColor(Color.GREEN);
		canvas.drawRect(0, 0, 40, 40, green);
		Paint mask = new Paint();
		mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
		int inner = canvas.saveLayer(0, 0, 40, 40, mask);
		Paint black = new Paint();
		black.setColor(Color.BLACK);
		canvas.drawRect(10, 10, 30, 30, black);
		canvas.restoreToCount(inner);
		canvas.restoreToCount(outer);
		assertEquals(Color.GREEN, bitmap.getPixel(20, 20));
		assertEquals(Color.RED, bitmap.getPixel(3, 3));
		assertEquals(Color.RED, bitmap.getPixel(36, 20));
	}

	public void testLayerAlpha() {
		Bitmap bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888);
		Canvas canvas = new Canvas(bitmap);
		canvas.drawColor(Color.BLACK);
		int count = canvas.saveLayerAlpha(0, 0, 10, 10, 128);
		Paint white = new Paint();
		white.setColor(Color.WHITE);
		canvas.drawRect(0, 0, 10, 10, white);
		canvas.restoreToCount(count);
		int red = Color.red(bitmap.getPixel(5, 5));
		assertTrue("red " + red, red > 110 && red < 145);
	}
}
