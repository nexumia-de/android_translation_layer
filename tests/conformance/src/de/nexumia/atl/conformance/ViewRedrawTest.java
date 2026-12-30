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
 * (a view's drawing is recorded and kept until that view is invalidated). Also checks,
 * in the same activity, that a translation set during layout moves the view at once, and
 * that the location in the window follows a parent's scrollTo at once, and that
 * WindowInspector lists the root views.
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
		translationSetDuringLayout();
		scrollDrawsTheScrolledView();
		locationFollowsScrollAtOnce();
		rootViewsAreListed();
	}

	/* WindowInspector.getGlobalWindowViews() (API 29) lists the root views of the process: the decor
	 * view of the shown activity, and a view from WindowManager.addView() until it is removed
	 * (Compose UI asks for the list). Here and not in an own test: on Android a third activity
	 * that is left open (see tearDown()) kept the next test waiting forever. */
	private void rootViewsAreListed() throws Exception {
		final DrawActivity activity = getActivity();
		final boolean[] decor = new boolean[1];
		final boolean[] added = new boolean[1];
		final boolean[] removed = new boolean[1];
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				decor[0] = android.view.inspector.WindowInspector.getGlobalWindowViews().contains(activity.getWindow().getDecorView());
				View view = new View(activity);
				/* 1000 = TYPE_APPLICATION_PANEL, a sub-window of the activity's window */
				android.view.WindowManager.LayoutParams params = new android.view.WindowManager.LayoutParams(
					10, 10, 1000, android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, android.graphics.PixelFormat.TRANSLUCENT);
				activity.getWindowManager().addView(view, params);
				added[0] = android.view.inspector.WindowInspector.getGlobalWindowViews().contains(view);
				activity.getWindowManager().removeViewImmediate(view);
				removed[0] = !android.view.inspector.WindowInspector.getGlobalWindowViews().contains(view);
			}
		});
		assertTrue("decor view of the shown activity is a root view", decor[0]);
		assertTrue("view from addView() is a root view", added[0]);
		assertTrue("view is no root view after removeViewImmediate()", removed[0]);
	}

	/* the location in the window follows the parent's scrollTo at once, before the next frame
	 * (nested scrolling compares the location before and after the parent scrolled) */
	private void locationFollowsScrollAtOnce() throws Exception {
		final int[] before = new int[2];
		final int[] after = new int[2];
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				int scroll = grandparent.getScrollY();
				child.getLocationInWindow(before);
				grandparent.scrollTo(grandparent.getScrollX(), scroll + 30);
				child.getLocationInWindow(after);
				grandparent.scrollTo(grandparent.getScrollX(), scroll);
			}
		});
		assertEquals("location x", before[0], after[0]);
		assertEquals("location y", before[1] - 30, after[1]);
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

	/* a translation set from a layout change listener (Duolingo's answer feedback animation)
	 * or from the parent's onLayout moves the view at once: translation is drawn on Android,
	 * it needs no further layout */
	private void translationSetDuringLayout() throws Exception {
		final FrameLayout[] moved = new FrameLayout[1];
		final MovingLayout[] moving = new MovingLayout[1];
		final View[] moving_child = new View[1];
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				moved[0] = new FrameLayout(getActivity());
				moved[0].addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
					@Override
					public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
						v.setTranslationY(b - t);
						v.setTranslationX(10);
					}
				});
				FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(60, 40);
				params.topMargin = 160;
				grandparent.addView(moved[0], params);
				moving[0] = new MovingLayout(getActivity());
				moving_child[0] = new View(getActivity());
				moving[0].addView(moving_child[0], new FrameLayout.LayoutParams(20, 20));
				params = new FrameLayout.LayoutParams(60, 60);
				params.topMargin = 220;
				grandparent.addView(moving[0], params);
			}
		});
		for (int i = 0; i < 500 && (moved[0].getHeight() == 0 || moving_child[0].getHeight() == 0); i++)
			Thread.sleep(10);
		frame();
		final int[] result = new int[4];
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				int[] outer = new int[2];
				int[] inner = new int[2];
				grandparent.getLocationInWindow(outer);
				moved[0].getLocationInWindow(inner);
				result[0] = inner[0] - outer[0];
				result[1] = inner[1] - outer[1];
				moving[0].getLocationInWindow(outer);
				moving_child[0].getLocationInWindow(inner);
				result[2] = inner[1] - outer[1];
				result[3] = moved[0].getTop();
			}
		});
		assertEquals("top", 160, result[3]);
		assertEquals("moved in the parent's onLayout", 30, result[2]);
		assertEquals("x in the window", 10, result[0]);
		assertEquals("y in the window", 160 + 40, result[1]);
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
