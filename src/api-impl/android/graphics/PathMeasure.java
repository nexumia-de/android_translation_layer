package android.graphics;

/*
 * The contours of a path, measured with GskPathMeasure. As on Android the path is read when it
 * is set, one contour is current at a time, and contours without length are left out.
 */
public class PathMeasure {
	public static final int POSITION_MATRIX_FLAG = 0x01;
	public static final int TANGENT_MATRIX_FLAG = 0x02;

	private long measure; // the contours, 0 without a path
	private int contour;  // index of the current one

	public PathMeasure() {}

	public PathMeasure(Path path, boolean forceClosed) {
		setPath(path, forceClosed);
	}

	public synchronized void setPath(Path path, boolean forceClosed) {
		if (measure != 0)
			native_free(measure);
		measure = path == null ? 0 : native_create(path.getGskPath(), forceClosed);
		contour = 0;
	}

	public synchronized float getLength() {
		return measure == 0 ? 0 : native_getLength(measure, contour);
	}

	public synchronized boolean getPosTan(float distance, float[] pos, float[] tan) {
		if ((pos != null && pos.length < 2) || (tan != null && tan.length < 2))
			throw new ArrayIndexOutOfBoundsException();
		return measure != 0 && native_getPosTan(measure, contour, distance, pos, tan);
	}

	public boolean getMatrix(float distance, Matrix matrix, int flags) {
		float[] pos = new float[2];
		float[] tan = new float[2];
		if (!getPosTan(distance, pos, tan))
			return false;
		if (matrix != null) {
			if ((flags & TANGENT_MATRIX_FLAG) != 0)
				matrix.setSinCos(tan[1], tan[0], 0, 0);
			else
				matrix.reset();
			if ((flags & POSITION_MATRIX_FLAG) != 0)
				matrix.postTranslate(pos[0], pos[1]);
		}
		return true;
	}

	public synchronized boolean getSegment(float startD, float stopD, Path dst, boolean startWithMoveTo) {
		return measure != 0 && dst != null && native_getSegment(measure, contour, startD, stopD, dst.getBuilder(), startWithMoveTo);
	}

	public synchronized boolean isClosed() {
		return measure != 0 && native_isClosed(measure, contour);
	}

	public synchronized boolean nextContour() {
		if (measure == 0)
			return false;
		contour++;
		return native_getLength(measure, contour) > 0;
	}

	@Override
	protected synchronized void finalize() throws Throwable {
		try {
			if (measure != 0)
				native_free(measure);
			measure = 0;
		} finally {
			super.finalize();
		}
	}

	private static native long native_create(long path, boolean forceClosed);
	private static native void native_free(long measure);
	private static native float native_getLength(long measure, int contour);
	private static native boolean native_getPosTan(long measure, int contour, float distance, float[] pos, float[] tan);
	private static native boolean native_getSegment(long measure, int contour, float startD, float stopD, long dstBuilder, boolean startWithMoveTo);
	private static native boolean native_isClosed(long measure, int contour);
}
