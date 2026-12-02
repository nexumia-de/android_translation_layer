package android.transition;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class PathMotion {
	public PathMotion() {}

	public abstract android.graphics.Path getPath(float startX, float startY, float endX, float endY);
}
