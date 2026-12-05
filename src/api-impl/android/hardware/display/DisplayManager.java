package android.hardware.display;

import android.os.Handler;
import android.view.Display;

public final class DisplayManager {
	public static interface DisplayListener {}

	public Display getDisplay(int dummy) {
		return new Display();
	}

	public void registerDisplayListener(DisplayListener listener, Handler handler) {
	}

	public void unregisterDisplayListener(DisplayListener listener) {}

	/* there is always the default display, apps read getDisplays()[0] */
	public Display[] getDisplays() {
		return new Display[] {getDisplay(0)};
	}

	public static final String DISPLAY_CATEGORY_PRESENTATION = "android.hardware.display.category.PRESENTATION";

	/* the default display is no presentation display, so a category filter matches nothing */
	public Display[] getDisplays(String category) {
		return category == null ? getDisplays() : new Display[0];
	}

	public void registerDisplayListener(java.util.concurrent.Executor executor, long eventFilter, DisplayListener listener) {
	}

	public float getBrightness(int displayId) {
		return 0.5f;
	}
}
