package de.nexumia.atl.conformance;

import android.graphics.Path;
import android.test.AndroidTestCase;
import android.view.animation.PathInterpolator;

/** PathInterpolator follows its curve: y for a given x. */
public class PathInterpolatorTest extends AndroidTestCase {
	/* y of the cubic Bezier (0,0) (x1,y1) (x2,y2) (1,1) where its x is the given one */
	private static float bezier(float x1, float y1, float x2, float y2, float x) {
		float lo = 0, hi = 1;
		for (int i = 0; i < 60; i++) {
			float t = (lo + hi) / 2;
			float u = 1 - t;
			float bx = 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t;
			if (bx < x)
				lo = t;
			else
				hi = t;
		}
		float t = (lo + hi) / 2;
		float u = 1 - t;
		return 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t;
	}

	public void testCubic() {
		// Material's fast-out-slow-in
		PathInterpolator interpolator = new PathInterpolator(0.4f, 0f, 0.2f, 1f);
		assertEquals(0f, interpolator.getInterpolation(0f), 0.0001f);
		assertEquals(1f, interpolator.getInterpolation(1f), 0.0001f);
		for (float x = 0.05f; x < 1f; x += 0.05f)
			assertEquals("x " + x, bezier(0.4f, 0f, 0.2f, 1f, x), interpolator.getInterpolation(x), 0.005f);
		assertTrue(interpolator.getInterpolation(0.5f) > 0.7f);
	}

	public void testQuad() {
		PathInterpolator interpolator = new PathInterpolator(0f, 1f);
		// a quadratic curve is the cubic with control points 2/3 of the way to its one
		for (float x = 0.1f; x < 1f; x += 0.1f)
			assertEquals("x " + x, bezier(0f, 2f / 3, 1f / 3, 1f, x), interpolator.getInterpolation(x), 0.005f);
	}

	public void testPath() {
		Path path = new Path();
		path.moveTo(0, 0);
		path.lineTo(0.5f, 0.8f);
		path.lineTo(1, 1);
		PathInterpolator interpolator = new PathInterpolator(path);
		assertEquals(0.4f, interpolator.getInterpolation(0.25f), 0.01f);
		assertEquals(0.8f, interpolator.getInterpolation(0.5f), 0.01f);
		assertEquals(0.9f, interpolator.getInterpolation(0.75f), 0.01f);
		assertEquals(1f, interpolator.getInterpolation(1f), 0.0001f);
	}

	public void testPathMustEndAtOneOne() {
		Path path = new Path();
		path.moveTo(0, 0);
		path.lineTo(1, 0.5f);
		try {
			new PathInterpolator(path);
			fail("a path that does not end at (1,1) was taken");
		} catch (IllegalArgumentException expected) {
		}
	}
}
