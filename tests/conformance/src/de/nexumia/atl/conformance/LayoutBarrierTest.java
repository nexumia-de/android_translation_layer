package de.nexumia.atl.conformance;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.test.ActivityInstrumentationTestCase2;
import android.view.View;
import android.widget.FrameLayout;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A message posted on the main thread after a layout was requested runs after that layout
 * (ViewRootImpl's sync barrier): apps read the size of the views they just added from a
 * View.post() (Duolingo's daily quest screen animates a RecyclerView's items from one).
 */
public class LayoutBarrierTest extends ActivityInstrumentationTestCase2<DrawActivity> {
	private FrameLayout content;

	public LayoutBarrierTest() {
		super(DrawActivity.class);
	}

	@Override
	protected void setUp() throws Exception {
		super.setUp();
		final Activity activity = getActivity();
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				content = new FrameLayout(activity);
				activity.setContentView(content);
			}
		});
		for (int i = 0; i < 500 && content.getWidth() == 0; i++)
			Thread.sleep(10);
		assertTrue("the window was not laid out", content.getWidth() > 0);
		/* no layout of the window itself left to run */
		Thread.sleep(500);
	}

	/*
	 * The activity is not finished (no super.tearDown()): ATL ends the process when the last
	 * activity finishes, also under instrumentation, and the result would never be reported.
	 */
	@Override
	protected void tearDown() {}

	public void testViewPostAfterAddViewSeesTheLaidOutChild() throws Exception {
		final CountDownLatch ran = new CountDownLatch(1);
		final AtomicInteger width = new AtomicInteger(-1);
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				final View child = new View(content.getContext());
				content.addView(child, new FrameLayout.LayoutParams(40, 40));
				assertEquals("laid out already in addView", 0, child.getWidth());
				content.post(new Runnable() {
					@Override
					public void run() {
						width.set(child.getWidth());
						ran.countDown();
					}
				});
			}
		});
		assertTrue("the posted runnable did not run", ran.await(5, TimeUnit.SECONDS));
		assertEquals("width of the child in the posted runnable", 40, width.get());
	}

	public void testHandlerPostAfterNewLayoutParamsSeesTheNewSize() throws Exception {
		final View[] child = new View[1];
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				child[0] = new View(content.getContext());
				content.addView(child[0], new FrameLayout.LayoutParams(40, 40));
			}
		});
		for (int i = 0; i < 500 && child[0].getWidth() != 40; i++)
			Thread.sleep(10);
		assertEquals("width before", 40, child[0].getWidth());
		Thread.sleep(200);

		final CountDownLatch ran = new CountDownLatch(1);
		final AtomicInteger width = new AtomicInteger(-1);
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				child[0].setLayoutParams(new FrameLayout.LayoutParams(60, 60));
				new Handler(Looper.getMainLooper()).post(new Runnable() {
					@Override
					public void run() {
						width.set(child[0].getWidth());
						ran.countDown();
					}
				});
			}
		});
		assertTrue("the posted runnable did not run", ran.await(5, TimeUnit.SECONDS));
		assertEquals("width of the child in the posted runnable", 60, width.get());
	}
}
