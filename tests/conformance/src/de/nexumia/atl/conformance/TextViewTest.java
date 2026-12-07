package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.Gravity;
import android.widget.TextView;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** What a TextView reports before an app changes it. */
public class TextViewTest extends AndroidTestCase {
	/* React Native's ReactTextView applies a centred textAlign only when the gravity it
	 * reads differs from it */
	public void testDefaultGravity() throws Exception {
		final AtomicInteger gravity = new AtomicInteger(-1);
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				gravity.set(new TextView(getContext()).getGravity());
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertEquals(Gravity.TOP | Gravity.START, gravity.get());
	}
}
