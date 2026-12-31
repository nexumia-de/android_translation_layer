package android.widget;

import android.view.View;

/* API 28: ATL shows no magnifier; the calls do nothing */
public final class Magnifier {
	private final int width;
	private final int height;
	private float zoom;

	public Magnifier(View view) {
		this(100, 48, 1.25f);
	}

	private Magnifier(int width, int height, float zoom) {
		this.width = width;
		this.height = height;
		this.zoom = zoom;
	}

	public void show(float sourceCenterX, float sourceCenterY) {}

	public void show(float sourceCenterX, float sourceCenterY, float magnifierCenterX, float magnifierCenterY) {}

	public void dismiss() {}

	public void update() {}

	public int getWidth() { return width; }

	public int getHeight() { return height; }

	public int getSourceWidth() { return Math.round(width / zoom); }

	public int getSourceHeight() { return Math.round(height / zoom); }

	public void setZoom(float zoom) {
		if (zoom <= 0)
			throw new IllegalArgumentException("Zoom should be positive");
		this.zoom = zoom;
	}

	public float getZoom() { return zoom; }

	public float getElevation() { return 0; }

	public float getCornerRadius() { return 0; }

	public boolean isClippingEnabled() { return true; }

	public android.graphics.Point getPosition() { return null; }

	public android.graphics.Point getSourcePosition() { return null; }

	public static final class Builder {
		private int width = 100;
		private int height = 48;
		private float zoom = 1.25f;

		public Builder(View view) {}

		public Builder setSize(int width, int height) {
			this.width = width;
			this.height = height;
			return this;
		}

		public Builder setInitialZoom(float zoom) {
			this.zoom = zoom;
			return this;
		}

		public Builder setElevation(float elevation) { return this; }

		public Builder setCornerRadius(float cornerRadius) { return this; }

		public Builder setOverlay(android.graphics.drawable.Drawable overlay) { return this; }

		public Builder setClippingEnabled(boolean clip) { return this; }

		public Builder setDefaultSourceToMagnifierOffset(int horizontalOffset, int verticalOffset) { return this; }

		public Builder setSourceBounds(int left, int top, int right, int bottom) { return this; }

		public Magnifier build() {
			return new Magnifier(width, height, zoom);
		}
	}
}
