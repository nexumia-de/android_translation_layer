package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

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

	private float[] onMainThread(final TextViewAction action) throws Exception {
		final AtomicReference<float[]> result = new AtomicReference<>();
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				result.set(action.run(new TextView(getContext())));
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		return result.get();
	}

	private interface TextViewAction {
		float[] run(TextView view);
	}

	/* setTextSize(float) takes scaled pixels, setTextSize(unit, size) the unit given; ATL took
	 * pixels for both, a third of the size at density 3 */
	public void testTextSizeUnits() throws Exception {
		float[] sizes = onMainThread(new TextViewAction() {
			@Override
			public float[] run(TextView view) {
				view.setTextSize(14f);
				float sp = view.getTextSize();
				view.setTextSize(TypedValue.COMPLEX_UNIT_PX, 30f);
				float px = view.getTextSize();
				view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f);
				return new float[] {sp, px, view.getTextSize()};
			}
		});
		float scaledDensity = getContext().getResources().getDisplayMetrics().scaledDensity;
		float density = getContext().getResources().getDisplayMetrics().density;
		assertEquals(14f * scaledDensity, sizes[0], 0.01f);
		assertEquals(30f, sizes[1], 0.01f);
		assertEquals(10f * density, sizes[2], 0.01f);
	}
}
