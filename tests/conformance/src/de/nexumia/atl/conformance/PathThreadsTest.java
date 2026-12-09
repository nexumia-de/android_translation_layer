package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Paths are drawn on the main thread while other threads copy and drop them and the
 * finalizer thread releases them (a vector animation with a busy garbage collector).
 */
public class PathThreadsTest extends AndroidTestCase {
	private static final int SLOTS = 64;

	public void testDrawWhileCopiedAndFinalized() throws Exception {
		final AtomicReferenceArray<Path> shared = new AtomicReferenceArray<Path>(SLOTS);
		final AtomicBoolean stop = new AtomicBoolean();
		final AtomicInteger pixel = new AtomicInteger();
		final CountDownLatch done = new CountDownLatch(1);
		Thread[] workers = new Thread[3];
		for (int t = 0; t < workers.length; t++) {
			workers[t] = new Thread() {
				@Override
				public void run() {
					int n = 0;
					while (!stop.get()) {
						for (int i = 0; i < SLOTS; i++) {
							Path path = shared.get(i);
							if (path != null)
								new Path(path);
						}
						if (++n % 20 == 0) {
							System.gc();
							System.runFinalization();
						}
					}
				}
			};
			workers[t].start();
		}
		final Handler handler = new Handler(Looper.getMainLooper());
		handler.post(new Runnable() {
			int round;

			@Override
			public void run() {
				Bitmap bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
				Canvas canvas = new Canvas(bitmap);
				Paint paint = new Paint();
				paint.setColor(Color.GREEN);
				for (int i = 0; i < SLOTS; i++) {
					Path path = new Path();
					path.addRect(0, 0, 32, 32, Path.Direction.CW);
					shared.set(i, path);
					/* twice: a path drawn again takes the way of paths that do not change */
					canvas.drawPath(path, paint);
					canvas.drawPath(path, paint);
					canvas.save();
					canvas.clipPath(path);
					canvas.drawPath(new Path(path), paint);
					canvas.restore();
				}
				pixel.set(bitmap.getPixel(16, 16));
				if (++round < 150) {
					handler.post(this);
				} else {
					done.countDown();
				}
			}
		});
		assertTrue(done.await(60, TimeUnit.SECONDS));
		stop.set(true);
		for (Thread worker : workers)
			worker.join();
		assertEquals(Color.GREEN, pixel.get());
	}
}
