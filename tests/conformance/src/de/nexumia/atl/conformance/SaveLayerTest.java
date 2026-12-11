package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Canvas.saveLayer(): what a layer erases or masks stays inside the layer (Lottie's mattes
 * and masks, ShapeableImageView's corners). */
public class SaveLayerTest extends AndroidTestCase {
	private int[] pixels;

	private void draw(final int which) throws Exception {
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					Bitmap bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888);
					Canvas canvas = new Canvas(bitmap);
					canvas.drawColor(Color.BLUE);
					Paint red = new Paint();
					red.setColor(Color.RED);
					Paint black = new Paint();
					black.setColor(Color.BLACK);
					if (which == 0) { // a path erases a hole into the layer
						canvas.saveLayer(null, null);
						canvas.drawRect(0, 0, 20, 20, red);
						black.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
						Path hole = new Path();
						hole.addRect(5, 5, 15, 15, Path.Direction.CW);
						canvas.drawPath(hole, black);
						canvas.restore();
					} else if (which == 1) { // a matte: the layer stays where the second layer has content
						canvas.saveLayer(null, null);
						canvas.drawRect(0, 0, 20, 20, red);
						Paint matte = new Paint();
						matte.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
						canvas.saveLayer(null, matte);
						canvas.drawRect(0, 0, 10, 20, black);
						canvas.restore();
						canvas.restore();
					} else { // half transparent as a whole
						canvas.saveLayerAlpha(null, 128);
						canvas.drawRect(0, 0, 20, 20, red);
						canvas.restore();
					}
					pixels = new int[] {bitmap.getPixel(2, 10), bitmap.getPixel(10, 10), bitmap.getPixel(17, 10)};
				} finally {
					done.countDown();
				}
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertNotNull(pixels);
	}

	public void testEraseInLayer() throws Exception {
		draw(0);
		assertEquals(Integer.toHexString(Color.RED), Integer.toHexString(pixels[0]));
		assertEquals(Integer.toHexString(Color.BLUE), Integer.toHexString(pixels[1]));
		assertEquals(Integer.toHexString(Color.RED), Integer.toHexString(pixels[2]));
	}

	public void testMatteLayer() throws Exception {
		draw(1);
		assertEquals(Integer.toHexString(Color.RED), Integer.toHexString(pixels[0]));
		assertEquals(Integer.toHexString(Color.BLUE), Integer.toHexString(pixels[2]));
	}

	public void testLayerAlpha() throws Exception {
		draw(2);
		assertEquals(128, Color.red(pixels[1]), 3);
		assertEquals(127, Color.blue(pixels[1]), 3);
		assertEquals(255, Color.alpha(pixels[1]));
	}
}
