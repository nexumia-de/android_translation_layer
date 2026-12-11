package de.nexumia.atl.conformance;

import android.content.Context;
import android.os.SystemClock;
import android.test.AndroidTestCase;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

/** A group with its own drawing order: the child it draws last is on top and gets the touch. */
public class ChildDrawingOrderTest extends AndroidTestCase {
	private static class Reversed extends FrameLayout {
		boolean reversed = true;

		Reversed(Context context) {
			super(context);
			setChildrenDrawingOrderEnabled(true);
		}

		@Override
		protected int getChildDrawingOrder(int childCount, int drawingPosition) {
			return reversed ? childCount - 1 - drawingPosition : drawingPosition;
		}
	}

	private static class Touched extends View {
		boolean down;

		Touched(Context context) {
			super(context);
		}

		@Override
		public boolean onTouchEvent(MotionEvent event) {
			if (event.getActionMasked() == MotionEvent.ACTION_DOWN)
				down = true;
			return true;
		}
	}

	private static void tap(View view) {
		long now = SystemClock.uptimeMillis();
		MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 50, 50, 0);
		view.dispatchTouchEvent(down);
		MotionEvent up = MotionEvent.obtain(now, now + 10, MotionEvent.ACTION_UP, 50, 50, 0);
		view.dispatchTouchEvent(up);
	}

	private Touched first, second;

	private Reversed group() {
		Reversed group = new Reversed(getContext());
		first = new Touched(getContext());
		second = new Touched(getContext());
		group.addView(first);
		group.addView(second);
		group.measure(View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY));
		group.layout(0, 0, 100, 100);
		return group;
	}

	public void testTouchGoesToTheChildDrawnLast() {
		tap(group());
		assertTrue("the first child is drawn last and is on top", first.down);
		assertFalse(second.down);
	}

	public void testChildOrderWithoutCustomOrder() {
		Reversed group = group();
		group.reversed = false;
		tap(group);
		assertTrue("the last child is on top", second.down);
		assertFalse(first.down);
	}
}
