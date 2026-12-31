package android.view.animation;

import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.util.AttributeSet;
import android.util.PathParser;
import android.view.InflateException;
import com.android.internal.R;

/*
 * An interpolator along a path from (0, 0) to (1, 1), as in AOSP: the curve is cut into points,
 * and the value for an x is the y of the line between the two points around it.
 */
public class PathInterpolator extends BaseInterpolator {

	// the precision of AOSP's Path.approximate() in PathInterpolator
	private static final float PRECISION = 0.002f;

	private float[] mX;
	private float[] mY;

	public PathInterpolator(Path path) {
		initPath(path);
	}

	public PathInterpolator(float controlX, float controlY) {
		initCubic(2 * controlX / 3, 2 * controlY / 3, (1 + 2 * controlX) / 3, (1 + 2 * controlY) / 3);
	}

	public PathInterpolator(float controlX1, float controlY1, float controlX2, float controlY2) {
		initCubic(controlX1, controlY1, controlX2, controlY2);
	}

	public PathInterpolator(Context context, AttributeSet attrs) {
		this(context.getResources(), context.getTheme(), attrs);
	}

	public PathInterpolator(Resources res, Resources.Theme theme, AttributeSet attrs) {
		TypedArray a = theme != null ? theme.obtainStyledAttributes(attrs, R.styleable.PathInterpolator, 0, 0)
		                             : res.obtainAttributes(attrs, R.styleable.PathInterpolator);
		try {
			if (a.hasValue(R.styleable.PathInterpolator_pathData)) {
				String pathData = a.getString(R.styleable.PathInterpolator_pathData);
				Path path = PathParser.createPathFromPathData(pathData);
				if (path == null)
					throw new InflateException("The path is null, which is created from " + pathData);
				initPath(path);
			} else if (!a.hasValue(R.styleable.PathInterpolator_controlX1)) {
				throw new InflateException("pathInterpolator requires the controlX1 attribute");
			} else if (!a.hasValue(R.styleable.PathInterpolator_controlY1)) {
				throw new InflateException("pathInterpolator requires the controlY1 attribute");
			} else {
				float x1 = a.getFloat(R.styleable.PathInterpolator_controlX1, 0);
				float y1 = a.getFloat(R.styleable.PathInterpolator_controlY1, 0);
				boolean hasX2 = a.hasValue(R.styleable.PathInterpolator_controlX2);
				boolean hasY2 = a.hasValue(R.styleable.PathInterpolator_controlY2);
				if (hasX2 != hasY2)
					throw new InflateException("pathInterpolator requires both controlX2 and controlY2 for cubic Beziers.");
				if (!hasX2)
					initCubic(2 * x1 / 3, 2 * y1 / 3, (1 + 2 * x1) / 3, (1 + 2 * y1) / 3);
				else
					initCubic(x1, y1, a.getFloat(R.styleable.PathInterpolator_controlX2, 0),
					          a.getFloat(R.styleable.PathInterpolator_controlY2, 0));
			}
		} finally {
			a.recycle();
		}
	}

	/* a Bezier curve (a quadratic one raised to a cubic) is computed here: most interpolators
	 * are one (FastOutSlowIn), made often and also off the main thread */
	private void initCubic(float x1, float y1, float x2, float y2) {
		int n = (int)Math.ceil(1 / PRECISION);
		mX = new float[n + 1];
		mY = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			float t = i / (float)n;
			float u = 1 - t;
			mX[i] = 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t;
			mY[i] = 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t;
		}
		checkMonotonic();
	}

	private void initPath(Path path) {
		PathMeasure measure = new PathMeasure(path, false);
		float total = 0;
		do {
			total += measure.getLength();
		} while (measure.nextContour());
		int n = Math.max(2, (int)Math.ceil(total / PRECISION));
		float[] x = new float[n + 1];
		float[] y = new float[n + 1];
		float[] pos = new float[2];
		measure.setPath(path, false);
		float start = 0;
		float length = measure.getLength();
		int count = 0;
		for (int i = 0; i <= n; i++) {
			float distance = total * i / n;
			while (distance > start + length && measure.nextContour()) {
				start += length;
				length = measure.getLength();
			}
			if (!measure.getPosTan(Math.min(distance - start, length), pos, null))
				continue;
			x[count] = pos[0];
			y[count] = pos[1];
			count++;
		}
		if (count < 2 || Math.abs(x[0]) > 0.01f || Math.abs(y[0]) > 0.01f
		    || Math.abs(x[count - 1] - 1) > 0.01f || Math.abs(y[count - 1] - 1) > 0.01f)
			throw new IllegalArgumentException("The Path must start at (0,0) and end at (1,1)");
		mX = new float[count];
		mY = new float[count];
		System.arraycopy(x, 0, mX, 0, count);
		System.arraycopy(y, 0, mY, 0, count);
		mX[0] = 0;
		mY[0] = 0;
		mX[count - 1] = 1;
		mY[count - 1] = 1;
		checkMonotonic();
	}

	/* like AOSP, a curve may not go back in x; the points measured along it may by a hair */
	private void checkMonotonic() {
		for (int i = 1; i < mX.length; i++) {
			if (mX[i] < mX[i - 1]) {
				if (mX[i - 1] - mX[i] > 0.01f)
					throw new IllegalArgumentException("The Path cannot loop back on itself.");
				mX[i] = mX[i - 1];
			}
		}
	}

	@Override
	public float getInterpolation(float t) {
		if (t <= 0)
			return 0;
		if (t >= 1)
			return 1;
		int startIndex = 0;
		int endIndex = mX.length - 1;
		while (endIndex - startIndex > 1) {
			int midIndex = (startIndex + endIndex) / 2;
			if (t < mX[midIndex])
				endIndex = midIndex;
			else
				startIndex = midIndex;
		}
		float xRange = mX[endIndex] - mX[startIndex];
		if (xRange == 0)
			return mY[startIndex];
		float fraction = (t - mX[startIndex]) / xRange;
		return mY[startIndex] + fraction * (mY[endIndex] - mY[startIndex]);
	}
}
