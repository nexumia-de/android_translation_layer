package android.view;

import android.os.CancellationSignal;
import android.view.WindowInsets.Type.InsetsType;
import android.view.animation.Interpolator;

public interface WindowInsetsController {
	int APPEARANCE_OPAQUE_STATUS_BARS = 1 << 0;
	int APPEARANCE_OPAQUE_NAVIGATION_BARS = 1 << 1;
	int APPEARANCE_LOW_PROFILE_BARS = 1 << 2;
	int APPEARANCE_LIGHT_STATUS_BARS = 1 << 3;
	int APPEARANCE_LIGHT_NAVIGATION_BARS = 1 << 4;
	int BEHAVIOR_DEFAULT = 1;
	int BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE = 2;

	void setSystemBarsAppearance(int appearance, int mask);
	int getSystemBarsAppearance();
	void setSystemBarsBehavior(int behavior);
	int getSystemBarsBehavior();
	void show(@InsetsType int types);
	void hide(@InsetsType int types);

	/* API 30: ATL's windows let apps control none of the insets; Android calls the listener at once */
	default void addOnControllableInsetsChangedListener(OnControllableInsetsChangedListener listener) {
		listener.onControllableInsetsChanged(this, 0);
	}

	/* API 30: no inset is controllable (see above); Android then cancels the request at once
	 * with a null controller (InsetsController.controlAnimationUnchecked) */
	default void controlWindowInsetsAnimation(@InsetsType int types, long durationMillis, Interpolator interpolator,
	                                          CancellationSignal cancellationSignal, WindowInsetsAnimationControlListener listener) {
		listener.onCancelled(null);
	}

	default void removeOnControllableInsetsChangedListener(OnControllableInsetsChangedListener listener) {}

	public interface OnControllableInsetsChangedListener {
		void onControllableInsetsChanged(WindowInsetsController controller, int typeMask);
	}
}
