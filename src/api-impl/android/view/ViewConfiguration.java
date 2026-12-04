package android.view;

import android.content.Context;

/**
 * default values are mainly based on AOSPs defaults. Does not account for scaling yet.
 */
public class ViewConfiguration {

	public static ViewConfiguration get(Context context) {
		return new ViewConfiguration();
	}

	public int getScaledTouchSlop() {
		return 8;
	}

	public int getScaledEdgeSlop() {
		return 12; // Android's EDGE_SLOP in dp at density 1
	}

	public int getScaledMaximumFlingVelocity() {
		return 8000;
	}

	public int getScaledMinimumFlingVelocity() {
		return 50;
	}

	public static int getTapTimeout() {
		return 100;
	}

	public static int getLongPressTimeout() {
		return 400;
	}

	public int getScaledPagingTouchSlop() {
		return 16;
	}

	public boolean hasPermanentMenuKey() {
		return false;
	}

	public static int getDoubleTapTimeout() {
		return 300;
	}

	/* hidden in Android, AppsFlyer calls it anyway */
	public static int getJumpTapTimeout() {
		return 500;
	}

	public int getScaledDoubleTapSlop() {
		return 100;
	}

	public static float getScrollFriction() {
		return 0.015f;
	}

	public int getScaledWindowTouchSlop() {
		return 8;
	}

	public float getScaledHorizontalScrollFactor() {
		return 1;
	}

	public float getScaledVerticalScrollFactor() {
		return 64; // matching android.R.attr.listPreferredItemHeight which androidx uses as scroll factor when sdk_int < 26
	}

	public static int getScrollBarFadeDuration() {
		return 100;
	}

	public static int getScrollDefaultDelay() {
		return 16;
	}

	public boolean shouldShowMenuShortcutsWhenKeyboardPresent() {
		return true;
	}

	public static int getKeyRepeatTimeout() {
		return 1000;
	}

	public static int getKeyRepeatDelay() {
		return 100;
	}

	/* deprecated unscaled getters and other members with AOSP's default values;
	 * AppsFlyer (Discord) reads them while fingerprinting the device */

	public static int getScrollBarSize() {
		return 4;
	}

	public int getScaledScrollBarSize() {
		return 4;
	}

	public static int getFadingEdgeLength() {
		return 12;
	}

	public int getScaledFadingEdgeLength() {
		return 12;
	}

	public static int getPressedStateDuration() {
		return 64;
	}

	public static int getMultiPressTimeout() {
		return 300;
	}

	public static int getEdgeSlop() {
		return 12;
	}

	public static int getTouchSlop() {
		return 8;
	}

	public static int getDoubleTapSlop() {
		return 100;
	}

	public static int getWindowTouchSlop() {
		return 16;
	}

	public static int getMinimumFlingVelocity() {
		return 50;
	}

	public static int getMaximumFlingVelocity() {
		return 8000;
	}

	public int getScaledMinimumFlingVelocity(int inputDeviceId, int axis, int source) {
		return getScaledMinimumFlingVelocity();
	}

	public int getScaledMaximumFlingVelocity(int inputDeviceId, int axis, int source) {
		return getScaledMaximumFlingVelocity();
	}

	public int getScaledHoverSlop() {
		return 4;
	}

	public int getScaledMinimumScalingSpan() {
		return 170;
	}

	public int getScaledOverscrollDistance() {
		return 0;
	}

	public int getScaledOverflingDistance() {
		return 6;
	}

	public static float getAmbiguousGestureMultiplier() {
		return 2.0f;
	}

	public float getScaledAmbiguousGestureMultiplier() {
		return 2.0f;
	}

	@Deprecated
	public static int getMaximumDrawingCacheSize() {
		return 480 * 800 * 4; // ARGB8888 of a WVGA screen, as in AOSP
	}

	public int getScaledMaximumDrawingCacheSize() {
		return getMaximumDrawingCacheSize();
	}

	public static long getZoomControlsTimeout() {
		return 3000;
	}

	@Deprecated
	public static long getGlobalActionKeyTimeout() {
		return 500;
	}

	public long getDeviceGlobalActionKeyTimeout() {
		return 500;
	}

	public static int getDefaultActionModeHideDuration() {
		return 2000;
	}

	public static int getHoverTapTimeout() {
		return 150;
	}

	public static int getHoverTapSlop() {
		return 20;
	}
}
