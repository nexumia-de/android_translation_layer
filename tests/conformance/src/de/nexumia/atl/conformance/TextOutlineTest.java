package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Text drawn with Paint.Style.STROKE and with a shadow layer, as Media3's SubtitlePainter does for
 * the outline and drop shadow of subtitles: a stroke pass in the edge colour, then a fill pass. */
public class TextOutlineTest extends AndroidTestCase {
	private static final int SIZE = 160;
	private static final String TEXT = "HIm";

	private interface Drawing {
		void draw(Canvas canvas);
	}

	private Bitmap draw(final Drawing drawing) throws Exception {
		final Bitmap[] result = new Bitmap[1];
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					Bitmap bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
					Canvas canvas = new Canvas(bitmap);
					canvas.drawColor(Color.BLUE);
					drawing.draw(canvas);
					bitmap.getPixel(0, 0);
					result[0] = bitmap;
				} finally {
					done.countDown();
				}
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertNotNull(result[0]);
		return result[0];
	}

	private static Paint textPaint(int color) {
		Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		paint.setTextAlign(Paint.Align.LEFT);
		paint.setTextSize(70);
		paint.setColor(color);
		return paint;
	}

	/** left, top, right, bottom (inclusive) of the pixels that are not the blue background; null if none */
	private static int[] bounds(Bitmap bitmap) {
		int[] b = {SIZE, SIZE, -1, -1};
		for (int y = 0; y < SIZE; y++)
			for (int x = 0; x < SIZE; x++)
				if (bitmap.getPixel(x, y) != Color.BLUE) {
					b[0] = Math.min(b[0], x);
					b[1] = Math.min(b[1], y);
					b[2] = Math.max(b[2], x);
					b[3] = Math.max(b[3], y);
				}
		return b[2] < 0 ? null : b;
	}

	private static int count(Bitmap bitmap, int color, int tolerance) {
		int n = 0;
		for (int y = 0; y < SIZE; y++)
			for (int x = 0; x < SIZE; x++) {
				int p = bitmap.getPixel(x, y);
				if (Math.abs(Color.red(p) - Color.red(color)) <= tolerance && Math.abs(Color.green(p) - Color.green(color)) <= tolerance
				    && Math.abs(Color.blue(p) - Color.blue(color)) <= tolerance)
					n++;
			}
		return n;
	}

	private Bitmap fillOnly() throws Exception {
		return draw(new Drawing() {
			public void draw(Canvas canvas) {
				canvas.drawText(TEXT, 20, 100, textPaint(Color.WHITE));
			}
		});
	}

	public void testStrokeOnlyDrawsOutlineInStrokeColour() throws Exception {
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Paint paint = textPaint(Color.RED);
				paint.setStyle(Paint.Style.STROKE);
				paint.setStrokeWidth(8);
				canvas.drawText(TEXT, 20, 100, paint);
			}
		});
		assertNotNull("a stroked text draws something", bounds(bitmap));
		assertTrue("the stroke is in the paint colour", count(bitmap, Color.RED, 10) > 50);
		assertEquals("a stroked text is not filled with another colour", 0, count(bitmap, Color.WHITE, 10));
	}

	public void testOutlineIsWiderThanFill() throws Exception {
		int[] fill = bounds(fillOnly());
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Paint paint = textPaint(Color.BLACK);
				paint.setStyle(Paint.Style.STROKE);
				paint.setStrokeJoin(Paint.Join.ROUND);
				paint.setStrokeWidth(10);
				canvas.drawText(TEXT, 20, 100, paint);
				paint = textPaint(Color.WHITE);
				canvas.drawText(TEXT, 20, 100, paint);
			}
		});
		int[] outline = bounds(bitmap);
		assertNotNull(fill);
		assertNotNull(outline);
		/* half the stroke width (5 px) grows the text on every side */
		assertTrue("left", outline[0] <= fill[0] - 3);
		assertTrue("top", outline[1] <= fill[1] - 3);
		assertTrue("right", outline[2] >= fill[2] + 3);
		assertTrue("bottom", outline[3] >= fill[3] + 3);
		assertTrue("black outline", count(bitmap, Color.BLACK, 10) > 100);
		assertTrue("white text on top", count(bitmap, Color.WHITE, 10) > 100);
	}

	public void testFillAndStrokeDrawsBoth() throws Exception {
		int[] fill = bounds(fillOnly());
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Paint paint = textPaint(Color.WHITE);
				paint.setStyle(Paint.Style.FILL_AND_STROKE);
				paint.setStrokeWidth(10);
				canvas.drawText(TEXT, 20, 100, paint);
			}
		});
		int[] both = bounds(bitmap);
		assertNotNull(both);
		assertTrue("grown by the stroke", both[0] <= fill[0] - 3 && both[2] >= fill[2] + 3);
		assertTrue("filled", count(bitmap, Color.WHITE, 10) > count(fillOnly(), Color.WHITE, 10));
	}

	public void testShadowLayerDrawsOffsetShadow() throws Exception {
		int[] fill = bounds(fillOnly());
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Paint paint = textPaint(Color.WHITE);
				paint.setShadowLayer(2, 12, 12, Color.BLACK);
				canvas.drawText(TEXT, 20, 100, paint);
			}
		});
		int[] shadow = bounds(bitmap);
		assertNotNull(shadow);
		assertTrue("shadow right of the text", shadow[2] >= fill[2] + 8);
		assertTrue("shadow below the text", shadow[3] >= fill[3] + 8);
		assertTrue("shadow is dark", count(bitmap, Color.BLACK, 40) > 50);
		assertTrue("text is still white", count(bitmap, Color.WHITE, 10) > 100);
	}

	public void testClearShadowLayerDrawsNoShadow() throws Exception {
		int[] fill = bounds(fillOnly());
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Paint paint = textPaint(Color.WHITE);
				paint.setShadowLayer(2, 12, 12, Color.BLACK);
				paint.clearShadowLayer();
				canvas.drawText(TEXT, 20, 100, paint);
			}
		});
		int[] after = bounds(bitmap);
		assertNotNull(after);
		assertEquals(fill[2], after[2]);
		assertEquals(fill[3], after[3]);
	}
}
