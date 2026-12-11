package de.nexumia.atl.conformance;

import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.test.AndroidTestCase;

/** Lengths, positions and segments of a path's contours (Lottie moves layers along paths and
 * trims shapes with these). */
public class PathMeasureTest extends AndroidTestCase {
	private static Path corner() {
		Path path = new Path();
		path.moveTo(0, 0);
		path.lineTo(10, 0);
		path.lineTo(10, 10);
		return path;
	}

	public void testLengthAndPosition() {
		PathMeasure measure = new PathMeasure(corner(), false);
		assertEquals(20f, measure.getLength(), 0.01f);
		assertFalse(measure.isClosed());
		float[] pos = new float[2];
		float[] tan = new float[2];
		assertTrue(measure.getPosTan(5, pos, tan));
		assertEquals(5f, pos[0], 0.01f);
		assertEquals(0f, pos[1], 0.01f);
		assertEquals(1f, tan[0], 0.01f);
		assertEquals(0f, tan[1], 0.01f);
		assertTrue(measure.getPosTan(15, pos, tan));
		assertEquals(10f, pos[0], 0.01f);
		assertEquals(5f, pos[1], 0.01f);
		assertEquals(0f, tan[0], 0.01f);
		assertEquals(1f, tan[1], 0.01f);
		/* a distance beyond the end is the end */
		assertTrue(measure.getPosTan(25, pos, null));
		assertEquals(10f, pos[0], 0.01f);
		assertEquals(10f, pos[1], 0.01f);
		assertTrue(measure.getPosTan(-3, pos, null));
		assertEquals(0f, pos[0], 0.01f);
		assertEquals(0f, pos[1], 0.01f);
	}

	public void testForceClosed() {
		PathMeasure measure = new PathMeasure(corner(), true);
		assertEquals(20f + (float)Math.hypot(10, 10), measure.getLength(), 0.01f);
		assertTrue(measure.isClosed());
	}

	public void testCurve() {
		Path circle = new Path();
		circle.addCircle(0, 0, 10, Path.Direction.CW);
		PathMeasure measure = new PathMeasure(circle, false);
		assertEquals((float)(2 * Math.PI * 10), measure.getLength(), 0.5f);
		assertTrue(measure.isClosed());
		float[] pos = new float[2];
		assertTrue(measure.getPosTan(measure.getLength() / 2, pos, null));
		assertEquals(10f, (float)Math.hypot(pos[0], pos[1]), 0.1f);
	}

	public void testSegment() {
		PathMeasure measure = new PathMeasure(corner(), false);
		Path segment = new Path();
		assertTrue(measure.getSegment(5, 15, segment, true));
		RectF bounds = new RectF();
		segment.computeBounds(bounds, true);
		assertEquals(5f, bounds.left, 0.01f);
		assertEquals(0f, bounds.top, 0.01f);
		assertEquals(10f, bounds.right, 0.01f);
		assertEquals(5f, bounds.bottom, 0.01f);
		assertEquals(10f, new PathMeasure(segment, false).getLength(), 0.01f);
		/* the ends are pinned to the contour, a start after the stop gives nothing */
		Path whole = new Path();
		assertTrue(measure.getSegment(-5, 100, whole, true));
		assertEquals(20f, new PathMeasure(whole, false).getLength(), 0.01f);
		assertFalse(measure.getSegment(15, 5, new Path(), true));
	}

	public void testContours() {
		Path path = corner();
		path.moveTo(50, 50); // a contour without length is left out
		path.moveTo(100, 0);
		path.lineTo(100, 30);
		PathMeasure measure = new PathMeasure(path, false);
		assertEquals(20f, measure.getLength(), 0.01f);
		assertTrue(measure.nextContour());
		assertEquals(30f, measure.getLength(), 0.01f);
		float[] pos = new float[2];
		assertTrue(measure.getPosTan(10, pos, null));
		assertEquals(100f, pos[0], 0.01f);
		assertEquals(10f, pos[1], 0.01f);
		assertFalse(measure.nextContour());
		assertEquals(0f, measure.getLength(), 0.01f);
		assertFalse(measure.getPosTan(0, pos, null));
	}

	public void testEmptyAndMatrix() {
		PathMeasure empty = new PathMeasure();
		assertEquals(0f, empty.getLength(), 0f);
		assertFalse(empty.getPosTan(0, new float[2], null));
		assertFalse(empty.nextContour());
		empty.setPath(new Path(), false);
		assertEquals(0f, empty.getLength(), 0f);

		PathMeasure measure = new PathMeasure(corner(), false);
		Matrix matrix = new Matrix();
		assertTrue(measure.getMatrix(15, matrix, PathMeasure.POSITION_MATRIX_FLAG | PathMeasure.TANGENT_MATRIX_FLAG));
		/* at (10, 5), heading down: the x axis maps to (0, 1) */
		float[] point = {1, 0};
		matrix.mapPoints(point);
		assertEquals(10f, point[0], 0.01f);
		assertEquals(6f, point[1], 0.01f);
	}
}
