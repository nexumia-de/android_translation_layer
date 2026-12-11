package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Paths that are a rectangle or a rounded rectangle, filled, filled with a gradient and used
 * as a clip: the corners stay out, the rest is covered. */
public class PathShapeTest extends AndroidTestCase {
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
					Bitmap bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888);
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

	private static void assertColor(String what, int expected, int actual) {
		assertEquals(what, Integer.toHexString(expected), Integer.toHexString(actual));
	}

	private static Paint red() {
		Paint paint = new Paint();
		paint.setColor(Color.RED);
		return paint;
	}

	public void testFilledRoundRect() throws Exception {
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Path path = new Path();
				path.addRoundRect(new RectF(4, 4, 36, 36), 12, 12, Path.Direction.CW);
				canvas.drawPath(path, red());
			}
		});
		assertColor("corner", Color.BLUE, bitmap.getPixel(5, 5));
		assertColor("centre", Color.RED, bitmap.getPixel(20, 20));
		assertColor("top side", Color.RED, bitmap.getPixel(20, 5));
		assertColor("outside", Color.BLUE, bitmap.getPixel(2, 20));
	}

	public void testUnequalCorners() throws Exception {
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Path path = new Path();
				path.addRoundRect(new RectF(4, 4, 36, 36), new float[] {12, 12, 0, 0, 0, 0, 0, 0}, Path.Direction.CW);
				canvas.drawPath(path, red());
			}
		});
		assertColor("round corner", Color.BLUE, bitmap.getPixel(5, 5));
		assertColor("square corner top right", Color.RED, bitmap.getPixel(34, 5));
		assertColor("square corner bottom left", Color.RED, bitmap.getPixel(5, 34));
	}

	public void testRectFromLines() throws Exception {
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Path path = new Path();
				path.moveTo(10, 10);
				path.lineTo(30, 10);
				path.lineTo(30, 30);
				path.lineTo(10, 30);
				path.close();
				canvas.drawPath(path, red());
			}
		});
		assertColor("inside", Color.RED, bitmap.getPixel(11, 11));
		assertColor("outside", Color.BLUE, bitmap.getPixel(8, 20));
		assertColor("outside", Color.BLUE, bitmap.getPixel(32, 32));
	}

	/* three lines along the axes that are not a rectangle */
	public void testTriangleIsNoRect() throws Exception {
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Path path = new Path();
				path.moveTo(10, 10);
				path.lineTo(30, 10);
				path.lineTo(30, 30);
				path.close();
				canvas.drawPath(path, red());
			}
		});
		assertColor("inside", Color.RED, bitmap.getPixel(27, 14));
		assertColor("other half", Color.BLUE, bitmap.getPixel(13, 27));
	}

	public void testScaledRoundRect() throws Exception {
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Path path = new Path();
				path.addRoundRect(new RectF(1, 1, 9, 9), 3, 3, Path.Direction.CW);
				Matrix matrix = new Matrix();
				matrix.setScale(4, 4);
				path.transform(matrix);
				canvas.drawPath(path, red());
			}
		});
		assertColor("corner", Color.BLUE, bitmap.getPixel(5, 5));
		assertColor("centre", Color.RED, bitmap.getPixel(20, 20));
		assertColor("bottom right corner", Color.BLUE, bitmap.getPixel(34, 34));
	}

	public void testGradientRoundRect() throws Exception {
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Path path = new Path();
				path.addRoundRect(new RectF(4, 4, 36, 36), 12, 12, Path.Direction.CW);
				Paint paint = new Paint();
				paint.setShader(new LinearGradient(0, 0, 0, 40, Color.RED, Color.RED, Shader.TileMode.CLAMP));
				canvas.drawPath(path, paint);
			}
		});
		assertColor("corner", Color.BLUE, bitmap.getPixel(5, 5));
		assertColor("centre", Color.RED, bitmap.getPixel(20, 20));
	}

	public void testGradientRect() throws Exception {
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Path path = new Path();
				path.addRect(10, 10, 30, 30, Path.Direction.CW);
				Paint paint = new Paint();
				paint.setShader(new LinearGradient(0, 0, 0, 40, Color.RED, Color.RED, Shader.TileMode.CLAMP));
				canvas.drawPath(path, paint);
			}
		});
		assertColor("inside", Color.RED, bitmap.getPixel(12, 12));
		assertColor("outside", Color.BLUE, bitmap.getPixel(5, 20));
	}

	public void testClipRoundRect() throws Exception {
		Bitmap bitmap = draw(new Drawing() {
			public void draw(Canvas canvas) {
				Path path = new Path();
				path.addRoundRect(new RectF(4, 4, 36, 36), 12, 12, Path.Direction.CW);
				canvas.save();
				canvas.clipPath(path);
				canvas.drawRect(0, 0, 40, 40, red());
				canvas.restore();
				canvas.drawRect(0, 38, 2, 40, red());
			}
		});
		assertColor("corner", Color.BLUE, bitmap.getPixel(5, 5));
		assertColor("centre", Color.RED, bitmap.getPixel(20, 20));
		assertColor("outside the clip", Color.BLUE, bitmap.getPixel(2, 20));
		assertColor("after restore", Color.RED, bitmap.getPixel(1, 39));
	}
}
