package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.View;
import android.widget.FrameLayout;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** A view that is in no window, drawn into a bitmap (share cards, map markers). */
public class ViewDrawTest extends AndroidTestCase {
	public void testDetachedViewIntoBitmap() throws Exception {
		final AtomicInteger outer = new AtomicInteger();
		final AtomicInteger inner = new AtomicInteger();
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				FrameLayout parent = new FrameLayout(getContext());
				parent.setBackgroundColor(Color.RED);
				View child = new View(getContext());
				child.setBackgroundColor(Color.BLUE);
				parent.addView(child, new FrameLayout.LayoutParams(10, 10));
				parent.measure(View.MeasureSpec.makeMeasureSpec(40, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(40, View.MeasureSpec.EXACTLY));
				parent.layout(0, 0, 40, 40);
				Bitmap bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888);
				parent.draw(new Canvas(bitmap));
				outer.set(bitmap.getPixel(30, 30));
				inner.set(bitmap.getPixel(5, 5));
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertEquals(Color.RED, outer.get());
		assertEquals(Color.BLUE, inner.get());
	}
}
