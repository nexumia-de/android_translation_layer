package de.nexumia.atl.conformance;

import android.graphics.Matrix;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.View;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** View.getMatrix: gesture libraries map touches into translated views with it. */
public class ViewMatrixTest extends AndroidTestCase {
	public void testTranslation() throws Exception {
		final AtomicReference<float[]> result = new AtomicReference<>();
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				View view = new View(getContext());
				boolean identity = view.getMatrix().isIdentity();
				view.setTranslationY(300);
				view.setTranslationX(-20);
				Matrix matrix = view.getMatrix();
				float[] point = {10, 10};
				matrix.mapPoints(point);
				Matrix inverse = new Matrix();
				matrix.invert(inverse);
				float[] back = {point[0], point[1]};
				inverse.mapPoints(back);
				result.set(new float[] {identity ? 1 : 0, matrix.isIdentity() ? 1 : 0, point[0], point[1], back[0], back[1]});
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		float[] r = result.get();
		assertEquals(1f, r[0]);
		assertEquals(0f, r[1]);
		assertEquals(-10f, r[2]);
		assertEquals(310f, r[3]);
		assertEquals(10f, r[4], 0.001f);
		assertEquals(10f, r[5], 0.001f);
	}
}
