package de.nexumia.atl.conformance;

import android.graphics.Matrix;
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
}
