package de.nexumia.atl.conformance;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.test.ActivityInstrumentationTestCase2;
import android.view.View;
import android.widget.FrameLayout;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Which views draw again after an invalidation: the invalidated one, and no other
 * (a view's drawing is recorded and kept until that view is invalidated).
 */
public class ViewRedrawTest extends ActivityInstrumentationTestCase2<DrawActivity> {
	public ViewRedrawTest() {
		super(DrawActivity.class);
	}

	static class CountingView extends View {
		final AtomicInteger draws = new AtomicInteger();

		CountingView(Context context, int color) {
			super(context);
			setBackgroundColor(color);
		}

		@Override
		public void onDraw(Canvas canvas) {
			draws.incrementAndGet();
		}
	}

	static class CountingLayout extends FrameLayout {
		final AtomicInteger draws = new AtomicInteger();

		CountingLayout(Context context) {
			super(context);
			setWillNotDraw(false);
		}

		@Override
		public void onDraw(Canvas canvas) {
			draws.incrementAndGet();
		}
	}

	private CountingLayout grandparent;
	private CountingLayout parent;
	private CountingView child;
	private CountingView sibling;
	private CountingView probe;

	@Override
	protected void setUp() throws Exception {
		super.setUp();
		final DrawActivity activity = getActivity();
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				grandparent = new CountingLayout(activity);
				parent = new CountingLayout(activity);
				child = new CountingView(activity, Color.RED);
				sibling = new CountingView(activity, Color.GREEN);
				probe = new CountingView(activity, Color.BLUE);
				parent.addView(child, new FrameLayout.LayoutParams(40, 40));
				FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(40, 40);
				params.leftMargin = 50;
				parent.addView(sibling, params);
				grandparent.addView(parent, new FrameLayout.LayoutParams(100, 100));
				params = new FrameLayout.LayoutParams(20, 20);
				params.topMargin = 120;
				grandparent.addView(probe, params);
				activity.setContentView(grandparent);
			}
		});
		waitForDraw(child, 0);
		waitForDraw(sibling, 0);
		waitForDraw(probe, 0);
		frame();
	}

	private static void waitForDraw(CountingView view, int before) throws InterruptedException {
		for (int i = 0; i < 500 && view.draws.get() <= before; i++)
			Thread.sleep(10);
		assertTrue("the view was not drawn", view.draws.get() > before);
	}

	/* waits until a frame was drawn after this call: the probe is outside of the views under test */
	private void frame() throws InterruptedException {
		for (int n = 0; n < 2; n++) {
			int before = probe.draws.get();
			probe.postInvalidate();
			waitForDraw(probe, before);
		}
	}

	/* ATL closes the app with its last activity, which would end the test run before its report */
	@Override
	protected void tearDown() throws Exception {
	}

	/* one test, so that one activity is started: see tearDown() */
	public void testRedraws() throws Exception {
		invalidateChild();
		invalidateParent();
		alphaAndTranslationDoNotDraw();
		addedChildIsDrawn();
		scrollDrawsTheScrolledView();
	}

	private void invalidateChild() throws Exception {
		int child_draws = child.draws.get();
		int sibling_draws = sibling.draws.get();
		int parent_draws = parent.draws.get();
		int grandparent_draws = grandparent.draws.get();
		child.postInvalidate();
		waitForDraw(child, child_draws);
		frame();
		assertEquals("sibling", sibling_draws, sibling.draws.get());
		assertEquals("parent", parent_draws, parent.draws.get());
		assertEquals("grandparent", grandparent_draws, grandparent.draws.get());
		/* and again: the recording of the parent must show the child's new drawing every time */
		child_draws = child.draws.get();
		child.postInvalidate();
		waitForDraw(child, child_draws);
	}

	private void invalidateParent() throws Exception {
		int child_draws = child.draws.get();
		int parent_draws = parent.draws.get();
		int grandparent_draws = grandparent.draws.get();
		parent.postInvalidate();
		for (int i = 0; i < 500 && parent.draws.get() == parent_draws; i++)
			Thread.sleep(10);
		frame();
		assertEquals("parent", parent_draws + 1, parent.draws.get());
		assertEquals("child", child_draws, child.draws.get());
		assertEquals("grandparent", grandparent_draws, grandparent.draws.get());
	}

	private void alphaAndTranslationDoNotDraw() throws Exception {
		int child_draws = child.draws.get();
		int parent_draws = parent.draws.get();
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				child.setAlpha(0.5f);
				child.setTranslationX(5);
			}
		});
		frame();
		assertEquals("child", child_draws, child.draws.get());
		assertEquals("parent", parent_draws, parent.draws.get());
	}

	private void scrollDrawsTheScrolledView() throws Exception {
		int child_draws = child.draws.get();
		int parent_draws = parent.draws.get();
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				parent.scrollTo(0, 10);
			}
		});
		for (int i = 0; i < 500 && parent.draws.get() == parent_draws; i++)
			Thread.sleep(10);
		frame();
		assertEquals("parent", parent_draws + 1, parent.draws.get());
		assertEquals("child", child_draws, child.draws.get());
		/* its parent draws again on Android too (scrollTo() invalidates the parent's recording) */
	}

	private void addedChildIsDrawn() throws Exception {
		final CountingView[] added = new CountingView[1];
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				added[0] = new CountingView(getActivity(), Color.YELLOW);
				FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(10, 10);
				params.topMargin = 50;
				parent.addView(added[0], params);
			}
		});
		waitForDraw(added[0], 0);
	}
}
