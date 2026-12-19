package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.test.AndroidTestCase;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * A message posted to the main thread from another thread runs at once, also while a delayed
 * message is waiting there (CoMaps: download progress from worker threads, taps and Back hung).
 */
public class LooperWakeTest extends AndroidTestCase {
	public void testPostFromOtherThreadWhileDelayedPending() throws Exception {
		Handler main = new Handler(Looper.getMainLooper());
		Runnable later = new Runnable() {
			@Override
			public void run() {}
		};
		main.postDelayed(later, 60000);
		try {
			long worst = 0;
			for (int i = 0; i < 3000; i++) {
				final CountDownLatch ran = new CountDownLatch(1);
				long start = SystemClock.uptimeMillis();
				main.post(new Runnable() {
					@Override
					public void run() {
						ran.countDown();
					}
				});
				assertTrue("post " + i + " did not run within 5 s", ran.await(5, TimeUnit.SECONDS));
				worst = Math.max(worst, SystemClock.uptimeMillis() - start);
			}
			assertTrue("slowest post took " + worst + " ms", worst < 1000);
		} finally {
			main.removeCallbacks(later);
		}
	}
}
