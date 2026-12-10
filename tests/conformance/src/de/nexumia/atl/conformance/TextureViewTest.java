package de.nexumia.atl.conformance;

import android.graphics.Matrix;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.TextureView;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** TextureView's opacity, its transform and what getBitmap() returns before there is a surface. */
public class TextureViewTest extends AndroidTestCase {
	private void onMain(final Runnable test) throws Exception {
		final CountDownLatch done = new CountDownLatch(1);
		final Throwable[] error = new Throwable[1];
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					test.run();
				} catch (Throwable t) {
					error[0] = t;
				}
				done.countDown();
			}
		});
		assertTrue("main thread did not run the test", done.await(10, TimeUnit.SECONDS));
		if (error[0] instanceof Error)
			throw (Error)error[0];
		if (error[0] != null)
			throw new RuntimeException(error[0]);
	}

	/* "The content is assumed to be opaque by default." */
	public void testOpaqueByDefault() throws Exception {
		onMain(new Runnable() {
			@Override
			public void run() {
				TextureView view = new TextureView(getContext());
				assertTrue(view.isOpaque());
				view.setOpaque(false);
				assertFalse(view.isOpaque());
				view.setOpaque(true);
				assertTrue(view.isOpaque());
			}
		});
	}

	/* not attached to a window: no SurfaceTexture, so nothing to read */
	public void testGetBitmapWithoutSurface() throws Exception {
		onMain(new Runnable() {
			@Override
			public void run() {
				TextureView view = new TextureView(getContext());
				assertFalse(view.isAvailable());
				assertNull(view.getBitmap());
				assertNull(view.getBitmap(10, 10));
			}
		});
	}

	/* getTransform returns a copy of the matrix set (identity by default) */
	public void testTransform() throws Exception {
		onMain(new Runnable() {
			@Override
			public void run() {
				TextureView view = new TextureView(getContext());
				assertTrue(view.getTransform(null).isIdentity());
				Matrix matrix = new Matrix();
				matrix.setScale(2, 3);
				matrix.postTranslate(10, 20);
				view.setTransform(matrix);
				Matrix out = new Matrix();
				assertSame(out, view.getTransform(out));
				float[] values = new float[9];
				out.getValues(values);
				assertEquals(2f, values[Matrix.MSCALE_X]);
				assertEquals(3f, values[Matrix.MSCALE_Y]);
				assertEquals(10f, values[Matrix.MTRANS_X]);
				assertEquals(20f, values[Matrix.MTRANS_Y]);
				matrix.reset();
				out.getValues(values);
				assertEquals("a copy, not the caller's matrix", 2f, values[Matrix.MSCALE_X]);
				view.setTransform(null);
				assertTrue(view.getTransform(null).isIdentity());
			}
		});
	}
}
