package android.widget;

import android.content.Context;
import android.util.AttributeSet;

public class HorizontalScrollView extends FrameLayout {

	public HorizontalScrollView(Context context) {
		super(context);
	}

	public HorizontalScrollView(Context context, AttributeSet attributeSet) {
		super(context, attributeSet);
	}

	public void setHorizontalScrollBarEnabled(boolean enabled) {}

	public void smoothScrollTo(int x, int y) { scrollTo(x, y); }

	public void setFillViewport(boolean fillViewport) {}

	public boolean fullScroll(int direction) {
		return true;
	}

	/* the GtkScrolledWindow scrolls; these jump instead of animating */
	public final void smoothScrollBy(int dx, int dy) { scrollBy(dx, dy); }
	public void fling(int velocity) {}
	public boolean executeKeyEvent(android.view.KeyEvent event) { return false; }
	public boolean pageScroll(int direction) { return false; }
	public boolean arrowScroll(int direction) { return false; }
	protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect rect) { return 0; }
	protected float getLeftFadingEdgeStrength() { return 0.0f; }
	protected float getRightFadingEdgeStrength() { return 0.0f; }
}
