package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Path.op() on rectangles and rounded rectangles (Compose's borders and clips): the curves stay curves. */
public class PathOpTest extends AndroidTestCase {
	private Bitmap draw(final Path path) throws Exception {
		final Bitmap[] result = new Bitmap[1];
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					Bitmap bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888);
					Canvas canvas = new Canvas(bitmap);
					canvas.drawColor(Color.BLUE);
					Paint paint = new Paint();
					paint.setColor(Color.RED);
					canvas.drawPath(path, paint);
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

	private static Path roundRect(float l, float t, float r, float b, float radius) {
		Path path = new Path();
		path.addRoundRect(new RectF(l, t, r, b), radius, radius, Path.Direction.CW);
		return path;
	}

	private static void assertColor(String what, int expected, int actual) {
		assertEquals(what, Integer.toHexString(expected), Integer.toHexString(actual));
	}

	public void testBorderIsRingWithRoundCorners() throws Exception {
		Path border = roundRect(0, 0, 40, 40, 16);
		assertTrue(border.op(roundRect(4, 4, 36, 36, 12), Path.Op.DIFFERENCE));
		Bitmap bitmap = draw(border);
		assertColor("outside the outer corner", Color.BLUE, bitmap.getPixel(1, 1));
		assertColor("on the border", Color.RED, bitmap.getPixel(20, 1));
		assertColor("on the border, left", Color.RED, bitmap.getPixel(1, 20));
		assertColor("inside", Color.BLUE, bitmap.getPixel(20, 20));
		assertColor("border at the corner", Color.RED, bitmap.getPixel(5, 5));
		assertColor("inside near the inner corner", Color.BLUE, bitmap.getPixel(10, 10));
	}

	public void testIntersectRects() throws Exception {
		Path path = new Path();
		path.addRect(0, 0, 30, 30, Path.Direction.CW);
		Path clip = new Path();
		clip.addRect(10, 10, 40, 40, Path.Direction.CW);
		assertTrue(path.op(clip, Path.Op.INTERSECT));
		Bitmap bitmap = draw(path);
		assertColor("left of the intersection", Color.BLUE, bitmap.getPixel(5, 20));
		assertColor("in the intersection", Color.RED, bitmap.getPixel(20, 20));
		assertColor("right of the intersection", Color.BLUE, bitmap.getPixel(35, 20));
	}

	public void testIntersectKeepsShapeInsideRect() throws Exception {
		Path path = roundRect(10, 10, 30, 30, 10);
		Path clip = new Path();
		clip.addRect(0, 0, 40, 40, Path.Direction.CW);
		assertTrue(path.op(clip, Path.Op.INTERSECT));
		Bitmap bitmap = draw(path);
		assertColor("circle corner", Color.BLUE, bitmap.getPixel(11, 11));
		assertColor("circle centre", Color.RED, bitmap.getPixel(20, 20));
	}

	public void testDifferenceDisjoint() throws Exception {
		Path path = new Path();
		path.addRect(0, 0, 10, 10, Path.Direction.CW);
		Path other = new Path();
		other.addRect(20, 20, 30, 30, Path.Direction.CW);
		assertTrue(path.op(other, Path.Op.DIFFERENCE));
		Bitmap bitmap = draw(path);
		assertColor("kept", Color.RED, bitmap.getPixel(5, 5));
	}
}
