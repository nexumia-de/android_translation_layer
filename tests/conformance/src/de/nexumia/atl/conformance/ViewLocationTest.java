package de.nexumia.atl.conformance;

import android.test.ActivityInstrumentationTestCase2;
import android.view.View;
import android.widget.FrameLayout;

/** A view's location in the window follows its parent's scrollTo at once, before the next
 * frame (nested scrolling compares the location before and after the parent scrolled). */
public class ViewLocationTest extends ActivityInstrumentationTestCase2<DrawActivity> {
	public ViewLocationTest() {
		super(DrawActivity.class);
	}

	private FrameLayout parent;
	private View child;

	@Override
	protected void setUp() throws Exception {
		super.setUp();
		final DrawActivity activity = getActivity();
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				parent = new FrameLayout(activity);
				child = new View(activity);
				parent.addView(child, new FrameLayout.LayoutParams(100, 1000));
				activity.setContentView(parent);
			}
		});
		for (int i = 0; i < 100 && child.getHeight() == 0; i++) {
			getInstrumentation().waitForIdleSync();
			Thread.sleep(50);
		}
		assertEquals(1000, child.getHeight());
	}

	/* ATL closes the app with its last activity, which would end the test run before its report
	 * (as in ViewRedrawTest) */
	@Override
	protected void tearDown() throws Exception {
	}

	public void testLocationFollowsParentScrollAtOnce() throws Exception {
		final int[] before = new int[2];
		final int[] after = new int[2];
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				child.getLocationInWindow(before);
				parent.scrollTo(0, 50);
				child.getLocationInWindow(after);
			}
		});
		assertEquals(before[0], after[0]);
		assertEquals(before[1] - 50, after[1]);
	}
}
