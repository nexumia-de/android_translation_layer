package de.nexumia.atl.conformance;

import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.widget.ProgressBar;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The theme's ProgressBar: indeterminate, with an animated spinner drawable. */
public class ProgressBarTest extends AndroidTestCase {
	public void testDefaultSpinner() throws Exception {
		final Throwable[] failure = new Throwable[1];
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					ProgressBar bar = new ProgressBar(getContext());
					assertTrue(bar.isIndeterminate());
					Drawable spinner = bar.getIndeterminateDrawable();
					assertNotNull(spinner);
					assertTrue(spinner.getClass().getName(), spinner instanceof Animatable);
					// Material's spinner is 48dp
					float density = getContext().getResources().getDisplayMetrics().density;
					assertEquals(48 * density, spinner.getIntrinsicWidth(), 1f);
					assertEquals(48 * density, spinner.getIntrinsicHeight(), 1f);
				} catch (Throwable t) {
					failure[0] = t;
				}
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		if (failure[0] instanceof Error)
			throw (Error)failure[0];
		if (failure[0] instanceof Exception)
			throw (Exception)failure[0];
	}
}
