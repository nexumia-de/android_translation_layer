package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.TextureView;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** TextureView's opacity and what getBitmap() returns before there is a surface. */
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
}
