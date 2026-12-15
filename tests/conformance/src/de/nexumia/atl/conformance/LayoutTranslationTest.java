package de.nexumia.atl.conformance;

import android.content.Context;
import android.graphics.Canvas;
import android.test.ActivityInstrumentationTestCase2;
import android.view.View;
import android.widget.FrameLayout;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A translation set while the view is laid out (from a layout change listener, as
 * Duolingo's answer feedback animation does, or from the parent's onLayout) moves the
 * view at once: translation is drawn on Android, it needs no further layout.
 */
public class LayoutTranslationTest extends ActivityInstrumentationTestCase2<DrawActivity> {
	public LayoutTranslationTest() {
		super(DrawActivity.class);
	}

	static class CountingView extends View {
		final AtomicInteger draws = new AtomicInteger();

		CountingView(Context context) {
			super(context);
			setWillNotDraw(false);
		}

		@Override
		public void onDraw(Canvas canvas) {
			draws.incrementAndGet();
		}
	}

	/* moves its first child in onLayout(), after laying it out */
	static class MovingLayout extends FrameLayout {
		MovingLayout(Context context) {
			super(context);
		}

		@Override
		protected void onLayout(boolean changed, int l, int t, int r, int b) {
			super.onLayout(changed, l, t, r, b);
			getChildAt(0).setTranslationY(30);
		}
	}

	private FrameLayout root;
	private FrameLayout moved;
	private MovingLayout parent;
	private View child;
	private CountingView probe;

	@Override
	protected void setUp() throws Exception {
		super.setUp();
		final DrawActivity activity = getActivity();
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				root = new FrameLayout(activity);
				moved = new FrameLayout(activity);
				moved.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
					@Override
					public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
						v.setTranslationY(b - t);
						v.setTranslationX(10);
					}
				});
				root.addView(moved, new FrameLayout.LayoutParams(60, 40));
				parent = new MovingLayout(activity);
				child = new View(activity);
				parent.addView(child, new FrameLayout.LayoutParams(20, 20));
				FrameLayout.LayoutParams parent_params = new FrameLayout.LayoutParams(60, 60);
				parent_params.topMargin = 100;
				root.addView(parent, parent_params);
				probe = new CountingView(activity);
				FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(20, 20);
				params.topMargin = 200;
				root.addView(probe, params);
				activity.setContentView(root);
			}
		});
		for (int i = 0; i < 500 && probe.draws.get() == 0; i++)
			Thread.sleep(10);
		frame();
	}

	/* waits until a frame was drawn after this call */
	private void frame() throws InterruptedException {
		for (int n = 0; n < 2; n++) {
			int before = probe.draws.get();
			probe.postInvalidate();
			for (int i = 0; i < 500 && probe.draws.get() <= before; i++)
				Thread.sleep(10);
			assertTrue("no frame", probe.draws.get() > before);
		}
	}

	/* ATL closes the app with its last activity, which would end the test run before its report */
	@Override
	protected void tearDown() throws Exception {
	}

	public void testTranslationSetDuringLayout() throws Exception {
		final int[] result = new int[6];
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				int[] in_root = new int[2];
				int[] in_moved = new int[2];
				root.getLocationInWindow(in_root);
				moved.getLocationInWindow(in_moved);
				result[0] = in_moved[0] - in_root[0];
				result[1] = in_moved[1] - in_root[1];
				result[2] = moved.getTop();
				result[3] = (int)moved.getTranslationY();
				result[4] = (int)moved.getTranslationX();
				int[] in_parent = new int[2];
				int[] in_child = new int[2];
				parent.getLocationInWindow(in_parent);
				child.getLocationInWindow(in_child);
				result[5] = in_child[1] - in_parent[1];
			}
		});
		assertEquals("top", 0, result[2]);
		assertEquals("translationY", 40, result[3]);
		assertEquals("translationX", 10, result[4]);
		assertEquals("moved in the parent's onLayout", 30, result[5]);
		assertEquals("x in the window", 10, result[0]);
		assertEquals("y in the window", 40, result[1]);
	}
}
