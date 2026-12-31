package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** A Layout drawn into the Canvas of a Bitmap keeps the colors of its spans (Compose draws
 * text this way, e.g. links and inline code). */
public class SpannedTextDrawTest extends AndroidTestCase {
	private static final int W = 240, H = 80;

	private Bitmap draw(final Layout layout) throws Exception {
		final Bitmap[] result = new Bitmap[1];
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					Bitmap bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
					Canvas canvas = new Canvas(bitmap);
					canvas.drawColor(Color.BLACK);
					layout.draw(canvas);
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

	/** pixels that are mostly red, and pixels that are mostly white */
	private static int[] count(Bitmap bitmap) {
		int[] n = {0, 0};
		for (int y = 0; y < H; y++)
			for (int x = 0; x < W; x++) {
				int p = bitmap.getPixel(x, y);
				if (Color.red(p) > 180 && Color.green(p) < 80 && Color.blue(p) < 80)
					n[0]++;
				else if (Color.red(p) > 180 && Color.green(p) > 180 && Color.blue(p) > 180)
					n[1]++;
			}
		return n;
	}

	public void testSpanColor() throws Exception {
		SpannableString text = new SpannableString("HHHH");
		text.setSpan(new ForegroundColorSpan(Color.RED), 2, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
		paint.setColor(Color.WHITE);
		paint.setTextSize(50);
		Layout layout = StaticLayout.Builder.obtain(text, 0, text.length(), paint, W).build();
		int[] n = count(draw(layout));
		assertTrue("red pixels: " + n[0], n[0] > 50);
		assertTrue("white pixels: " + n[1], n[1] > 50);
	}
}
