package android.graphics.drawable;

/* ATL never calls this; it exists so that app classes extending it load */
public class PaintDrawable extends ShapeDrawable {
	public PaintDrawable() {}

	public PaintDrawable(int color) {
		getPaint().setColor(color);
	}

	public void setCornerRadius(float radius) {}

	public void setCornerRadii(float[] radii) {}
}
