package android.text;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class SegmentFinder {
	public static final int DONE = -1;

	public abstract int previousStartBoundary(int offset);

	public abstract int previousEndBoundary(int offset);

	public abstract int nextStartBoundary(int offset);

	public abstract int nextEndBoundary(int offset);
}
