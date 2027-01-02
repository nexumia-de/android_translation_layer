package de.nexumia.atl.conformance;

import android.content.Intent;
import android.graphics.Rect;
import android.test.InstrumentationTestCase;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** SurfaceHolder.setFixedSize(): the surface keeps that size whatever the view's is. */
public class SurfaceFixedSizeTest extends InstrumentationTestCase {
	private final LinkedBlockingQueue<String> sizes = new LinkedBlockingQueue<>();

	private SurfaceView view;

	private void awaitSize(int width, int height) throws InterruptedException {
		String wanted = width + "x" + height;
		String size;
		do {
			size = sizes.poll(10, TimeUnit.SECONDS);
			assertNotNull("no surfaceChanged with " + wanted, size);
		} while (!size.equals(wanted));
		Rect frame = view.getHolder().getSurfaceFrame();
		assertEquals(wanted, frame.width() + "x" + frame.height());
	}

	public void testFixedSize() throws Exception {
		Intent intent = new Intent(getInstrumentation().getTargetContext(), DrawActivity.class);
		intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		final DrawActivity activity = (DrawActivity)getInstrumentation().startActivitySync(intent);
		final CountDownLatch added = new CountDownLatch(1);
		activity.runOnUiThread(new Runnable() {
			@Override
			public void run() {
				view = new SurfaceView(activity);
				view.getHolder().setFixedSize(320, 240);
				view.getHolder().addCallback(new SurfaceHolder.Callback() {
					@Override
					public void surfaceCreated(SurfaceHolder holder) {}

					@Override
					public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
						sizes.add(width + "x" + height);
					}

					@Override
					public void surfaceDestroyed(SurfaceHolder holder) {}
				});
				activity.setContentView(view);
				added.countDown();
			}
		});
		assertTrue(added.await(10, TimeUnit.SECONDS));
		awaitSize(320, 240);
		activity.runOnUiThread(new Runnable() {
			@Override
			public void run() {
				view.getHolder().setFixedSize(160, 120);
			}
		});
		awaitSize(160, 120);
		activity.runOnUiThread(new Runnable() {
			@Override
			public void run() {
				activity.finish();
			}
		});
	}
}
