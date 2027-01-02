package de.nexumia.atl.conformance;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.test.AndroidTestCase;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** ScrollView's position and when it takes a touch from its children. */
public class ScrollViewTest extends AndroidTestCase {
	static class RecordingScrollView extends ScrollView {
		final List<String> changes = new ArrayList<>();

		RecordingScrollView(Context context) {
			super(context);
		}

		@Override
		protected void onScrollChanged(int l, int t, int oldl, int oldt) {
			super.onScrollChanged(l, t, oldl, oldt);
			changes.add(oldt + "->" + t);
		}
	}

	private interface Body {
		void run() throws Exception;
	}

	private void onMainThread(final Body body) throws Exception {
		final Exception[] failure = new Exception[1];
		final AssertionError[] assertion = new AssertionError[1];
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					body.run();
				} catch (Exception e) {
					failure[0] = e;
				} catch (AssertionError e) {
					assertion[0] = e;
				}
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		if (failure[0] != null)
			throw failure[0];
		if (assertion[0] != null)
			throw assertion[0];
	}

	private RecordingScrollView laidOut() {
		RecordingScrollView scroll = new RecordingScrollView(getContext());
		View child = new View(getContext());
		/* a ScrollView measures its child unbounded, so the height comes from the child */
		child.setMinimumHeight(1000);
		scroll.addView(child, new FrameLayout.LayoutParams(100, FrameLayout.LayoutParams.WRAP_CONTENT));
		scroll.measure(View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY));
		scroll.layout(0, 0, 100, 200);
		return scroll;
	}

	private static MotionEvent event(long down, int action, float x, float y) {
		return MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
	}

	/* the child gets the width the padding and its margins leave (ING's log-in form) */
	public void testChildWidthWithoutPaddingAndMargins() throws Exception {
		onMainThread(new Body() {
			public void run() {
				ScrollView scroll = new ScrollView(getContext());
				scroll.setPadding(10, 3, 10, 4);
				View child = new View(getContext());
				child.setMinimumHeight(50);
				FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
				lp.leftMargin = 5;
				lp.rightMargin = 7;
				lp.topMargin = 2;
				scroll.addView(child, lp);
				scroll.measure(View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.AT_MOST));
				assertEquals(168, child.getMeasuredWidth()); // 200 - 20 padding - 12 margins
				assertEquals(59, scroll.getMeasuredHeight()); // 50 + 7 padding + 2 margin
			}
		});
	}

	/* View.NO_ID finds nothing, although views without an id carry it (ING's overview) */
	public void testFindViewByIdNoId() throws Exception {
		onMainThread(new Body() {
			public void run() {
				FrameLayout parent = new FrameLayout(getContext());
				View child = new View(getContext());
				child.setId(42);
				parent.addView(child);
				parent.suppressLayout(true);
				assertTrue(parent.isLayoutSuppressed());
				parent.suppressLayout(false);
				assertFalse(parent.isLayoutSuppressed());
				assertNull(parent.findViewById(View.NO_ID));
				assertNull(child.findViewById(View.NO_ID));
				assertSame(child, parent.findViewById(42));
			}
		});
	}

	/* a pre-draw listener runs before a frame, not inside addOnPreDrawListener: one that
	 * adds itself again until its view is laid out overflowed the stack (ING's tabs) */
	public void testPreDrawListenerIsNotCalledWhenAdded() throws Exception {
		onMainThread(new Body() {
			public void run() {
				final View view = new View(getContext());
				final int[] calls = {0};
				view.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
					@Override
					public boolean onPreDraw() {
						calls[0]++;
						view.getViewTreeObserver().removeOnPreDrawListener(this);
						if (view.getWidth() == 0)
							view.getViewTreeObserver().addOnPreDrawListener(this);
						return true;
					}
				});
				assertEquals(0, calls[0]);
			}
		});
	}

	public void testScrollToClampsAndReports() throws Exception {
		onMainThread(new Body() {
			public void run() {
				RecordingScrollView scroll = laidOut();
				scroll.scrollTo(0, 300);
				assertEquals(300, scroll.getScrollY());
				scroll.scrollTo(0, 5000);
				assertEquals(800, scroll.getScrollY()); // child 1000 - view 200
				scroll.scrollTo(0, -10);
				assertEquals(0, scroll.getScrollY());
				assertEquals("[0->300, 300->800, 800->0]", scroll.changes.toString());
			}
		});
	}

	/* React Native's ReactScrollView cancels the JS touch when this says true,
	 * so a tap on a button in a scroll view must not be intercepted */
	public void testTapIsNotIntercepted() throws Exception {
		onMainThread(new Body() {
			public void run() {
				RecordingScrollView scroll = laidOut();
				long down = SystemClock.uptimeMillis();
				assertFalse(scroll.onInterceptTouchEvent(event(down, MotionEvent.ACTION_DOWN, 50, 100)));
				assertFalse(scroll.onInterceptTouchEvent(event(down, MotionEvent.ACTION_MOVE, 50, 101)));
				assertFalse(scroll.onInterceptTouchEvent(event(down, MotionEvent.ACTION_UP, 50, 101)));
			}
		});
	}

	public void testDragIsInterceptedAndScrolls() throws Exception {
		onMainThread(new Body() {
			public void run() {
				RecordingScrollView scroll = laidOut();
				int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
				long down = SystemClock.uptimeMillis();
				assertFalse(scroll.onInterceptTouchEvent(event(down, MotionEvent.ACTION_DOWN, 50, 150)));
				assertTrue(scroll.onInterceptTouchEvent(event(down, MotionEvent.ACTION_MOVE, 50, 150 - slop - 10)));
				scroll.onTouchEvent(event(down, MotionEvent.ACTION_MOVE, 50, 150 - slop - 40));
				assertEquals(30, scroll.getScrollY());
			}
		});
	}
}
