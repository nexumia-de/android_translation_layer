package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.View;
import android.widget.FrameLayout;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * layout() on a view that is in no window runs the layout change listeners at once, also
 * when the view only moves: React Native's removeClippedSubviews puts a removed child back
 * from there once its new frame is in view.
 */
public class DetachedLayoutTest extends AndroidTestCase {
	public void testListenerOnDetachedLayout() throws Exception {
		final AtomicInteger calls = new AtomicInteger();
		final AtomicInteger top = new AtomicInteger(-1);
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				/* a child taken out of its parent, as removeClippedSubviews does */
				FrameLayout parent = new FrameLayout(getContext());
				FrameLayout view = new FrameLayout(getContext());
				parent.addView(view);
				parent.removeView(view);
				view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
					@Override
					public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
						calls.incrementAndGet();
						top.set(t);
					}
				});
				view.measure(View.MeasureSpec.makeMeasureSpec(50, View.MeasureSpec.EXACTLY),
				             View.MeasureSpec.makeMeasureSpec(50, View.MeasureSpec.EXACTLY));
				view.layout(0, 0, 50, 50);
				calls.set(0);
				/* moved only, same size */
				view.layout(0, 400, 50, 450);
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertTrue("listener calls " + calls.get(), calls.get() >= 1);
		assertEquals(400, top.get());
	}
}
