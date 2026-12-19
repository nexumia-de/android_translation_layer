package de.nexumia.atl.conformance;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.test.AndroidTestCase;
import android.text.style.ImageSpan;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.widget.FrameLayout;

/** A background's padding and tint, a view's location while its parent scrolls, the
 * velocity of a pointer and the size of an image span. */
public class ViewBackgroundTest extends AndroidTestCase {

	public void testBackgroundPaddingBecomesViewPadding() {
		ShapeDrawable shape = new ShapeDrawable();
		shape.setPadding(8, 2, 8, 2);
		View view = new View(getContext());
		view.setBackground(shape);
		assertEquals(8, view.getPaddingLeft());
		assertEquals(2, view.getPaddingTop());
		assertEquals(8, view.getPaddingRight());
		assertEquals(2, view.getPaddingBottom());
	}

	public void testBackgroundWithoutPaddingKeepsViewPadding() {
		View view = new View(getContext());
		view.setPadding(5, 6, 7, 8);
		view.setBackground(new ColorDrawable(Color.RED));
		assertEquals(5, view.getPaddingLeft());
		assertEquals(8, view.getPaddingBottom());
	}

	public void testBackgroundTintList() {
		View view = new View(getContext());
		ColorStateList tint = ColorStateList.valueOf(Color.GRAY);
		view.setBackgroundTintList(tint);
		view.setBackgroundTintMode(PorterDuff.Mode.MULTIPLY);
		view.setBackground(new ShapeDrawable());
		assertSame(tint, view.getBackgroundTintList());
		assertEquals(PorterDuff.Mode.MULTIPLY, view.getBackgroundTintMode());
	}

	public void testLocationFollowsParentScrollAtOnce() {
		FrameLayout parent = new FrameLayout(getContext());
		View child = new View(getContext());
		parent.addView(child, new FrameLayout.LayoutParams(100, 1000));
		parent.measure(View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY),
		               View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY));
		parent.layout(0, 0, 100, 200);
		int[] before = new int[2];
		child.getLocationInWindow(before);
		parent.scrollTo(0, 50);
		int[] after = new int[2];
		child.getLocationInWindow(after);
		assertEquals(before[0], after[0]);
		assertEquals(before[1] - 50, after[1]);
	}

	public void testVelocityIsTheRecentSpeed() {
		VelocityTracker tracker = VelocityTracker.obtain();
		long down = 1000;
		float y = 500;
		tracker.addMovement(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, 50, y, 0));
		/* 200 ms at 0.1 px/ms, then 100 ms at 2 px/ms upwards */
		for (int t = 10; t <= 300; t += 10) {
			y -= t <= 200 ? 1 : 20;
			tracker.addMovement(MotionEvent.obtain(down, down + t, MotionEvent.ACTION_MOVE, 50, y, 0));
		}
		tracker.addMovement(MotionEvent.obtain(down, down + 305, MotionEvent.ACTION_UP, 50, y, 0));
		tracker.computeCurrentVelocity(1000, 8000);
		float velocity = tracker.getYVelocity();
		tracker.recycle();
		assertTrue("velocity " + velocity, velocity < -1500 && velocity > -2500);
	}

	public void testImageSpanSizeIsTheDrawablesBounds() {
		ShapeDrawable drawable = new ShapeDrawable();
		drawable.setBounds(0, 0, 30, 20);
		ImageSpan span = new ImageSpan(drawable);
		Paint.FontMetricsInt metrics = new Paint.FontMetricsInt();
		assertEquals(30, span.getSize(new Paint(), "x", 0, 1, metrics));
		assertEquals(-20, metrics.ascent);
		assertEquals(0, metrics.descent);
	}
}
