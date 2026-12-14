package de.nexumia.atl.conformance;

import android.content.Context;
import android.graphics.Matrix;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.test.AndroidTestCase;
import android.view.View;

/** Rotation, scale and pivot of a view: the values it keeps and its matrix. */
public class ViewTransformTest extends AndroidTestCase {
	private View view() {
		View view = new View(getContext());
		view.measure(View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(60, View.MeasureSpec.EXACTLY));
		view.layout(0, 0, 100, 60);
		return view;
	}

	public void testDefaults() {
		View view = view();
		assertEquals(0f, view.getRotation());
		assertEquals(1f, view.getScaleX());
		assertEquals(1f, view.getScaleY());
		assertEquals(50f, view.getPivotX());
		assertEquals(30f, view.getPivotY());
		assertTrue(view.getMatrix().isIdentity());
	}

	public void testValuesAreKept() {
		View view = view();
		view.setRotation(15);
		view.setScaleX(0.5f);
		view.setScaleY(2);
		view.setPivotX(10);
		assertEquals(15f, view.getRotation());
		assertEquals(0.5f, view.getScaleX());
		assertEquals(2f, view.getScaleY());
		assertEquals(10f, view.getPivotX());
		/* the other coordinate is not checked: once one is set, Android reports what its last
		 * matrix update left there (0 before the first one, the centre after), see the run of
		 * "Conformance on Android" of 2026-12-11 */
	}

	public void testMatrixRotatesAroundTheCentre() {
		View view = view();
		view.setRotation(90);
		float[] points = {50, 30, 100, 30};
		view.getMatrix().mapPoints(points);
		assertEquals(50f, points[0], 0.01f);
		assertEquals(30f, points[1], 0.01f);
		assertEquals(50f, points[2], 0.01f);
		assertEquals(80f, points[3], 0.01f);
	}

	public void testMatrixScalesAroundThePivotAfterTranslation() {
		View view = view();
		view.setPivotX(0);
		view.setPivotY(0);
		view.setScaleX(2);
		view.setScaleY(3);
		view.setTranslationX(5);
		float[] points = {10, 10};
		view.getMatrix().mapPoints(points);
		assertEquals(25f, points[0], 0.01f);
		assertEquals(30f, points[1], 0.01f);
	}

	public void testRotationXYAndCameraDistanceAreKept() {
		View view = view();
		assertEquals(0f, view.getRotationX());
		assertEquals(0f, view.getRotationY());
		view.setRotationX(30);
		view.setRotationY(-20);
		view.setCameraDistance(5000);
		assertEquals(30f, view.getRotationX());
		assertEquals(-20f, view.getRotationY());
		assertEquals(5000f, view.getCameraDistance());
		/* the matrix is the 2D one */
		assertTrue(view.getMatrix().isIdentity());
	}

	private static class Touched extends View {
		float x = -1, y = -1;

		Touched(Context context) {
			super(context);
		}

		@Override
		public boolean onTouchEvent(MotionEvent event) {
			if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
				x = event.getX();
				y = event.getY();
			}
			return true;
		}
	}

	private static MotionEvent down(float x, float y) {
		long now = SystemClock.uptimeMillis();
		return MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0);
	}

	/** A 40x40 child at (30,30) of a 100x100 group, scaled by 2 around its centre: it covers (10,10)-(90,90). */
	private Touched scaledChild(FrameLayout group) {
		Touched child = new Touched(getContext());
		group.addView(child);
		group.measure(View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY));
		group.layout(0, 0, 100, 100);
		child.layout(30, 30, 70, 70);
		child.setScaleX(2);
		child.setScaleY(2);
		return child;
	}

	public void testTouchOnScaledChildIsMappedBack() {
		FrameLayout group = new FrameLayout(getContext());
		Touched child = scaledChild(group);
		/* outside the unscaled bounds, inside the scaled ones: the child sees (2.5, 2.5) */
		group.dispatchTouchEvent(down(15, 15));
		assertEquals(2.5f, child.x, 0.01f);
		assertEquals(2.5f, child.y, 0.01f);
	}

	public void testTouchOutsideScaledChildMisses() {
		FrameLayout group = new FrameLayout(getContext());
		Touched child = scaledChild(group);
		group.dispatchTouchEvent(down(5, 5));
		assertEquals(-1f, child.x);
	}

	public void testTouchOnRotatedChildIsMappedBack() {
		FrameLayout group = new FrameLayout(getContext());
		Touched child = scaledChild(group);
		child.setScaleX(1);
		child.setScaleY(1);
		child.setRotation(90);
		/* centre (50,50); the point (50, 25) of the group is the child's (25, 50)-ish: rotated back by 90 */
		group.dispatchTouchEvent(down(50, 35));
		Matrix inverse = new Matrix();
		child.getMatrix().invert(inverse);
		float[] local = {50 - 30, 35 - 30};
		inverse.mapPoints(local);
		assertEquals(local[0], child.x, 0.01f);
		assertEquals(local[1], child.y, 0.01f);
	}
}
