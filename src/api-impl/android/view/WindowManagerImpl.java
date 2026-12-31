package android.view;

import android.graphics.Rect;
import android.util.Slog;

public class WindowManagerImpl implements WindowManager, ViewManager {

	private static final String TAG = "WindowManagerImpl";

	/* the views added with addView() and not removed yet, for WindowInspector */
	private static final java.util.List<View> atlRootViews = new java.util.ArrayList<View>();

	public static void atlAddRootViews(java.util.List<View> views) {
		synchronized (atlRootViews) {
			views.addAll(atlRootViews);
		}
	}

	private static class WindowViewParent implements ViewParent {

		@Override
		public void notifySubtreeAccessibilityStateChanged(View child, View source, int changeType) {}

		@Override
		public boolean requestSendAccessibilityEvent(View child, android.view.accessibility.AccessibilityEvent event) { return false; }

		@Override
		public boolean requestChildRectangleOnScreen(View child, Rect rectangle, boolean immediate) { return false; }

		@Override
		public android.view.ViewParent getParent() {
			return null;
		}

		@Override
		public boolean isLayoutRequested() {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'isLayoutRequested'");
		}

		@Override
		public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'requestDisallowInterceptTouchEvent'");
		}

		@Override
		public boolean onStartNestedScroll(View child, View target, int nestedScrollAxes) {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'onStartNestedScroll'");
		}

		@Override
		public boolean onNestedPreFling(View target, float velocityX, float velocityY) {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'onNestedPreFling'");
		}

		@Override
		public boolean onNestedFling(View target, float velocityX, float velocityY, boolean consumed) {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'onNestedFling'");
		}

		@Override
		public void onNestedScrollAccepted(View child, View target, int nestedScrollAxes) {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'onNestedScrollAccepted'");
		}

		@Override
		public void onNestedPreScroll(View target, int dx, int dy, int[] consumed) {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'onNestedPreScroll'");
		}

		@Override
		public void onNestedScroll(View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed) {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'onNestedScroll'");
		}

		@Override
		public void onStopNestedScroll(View target) {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'onStopNestedScroll'");
		}

		@Override
		public void onDescendantInvalidated(View child, View target) {
			if (target != null && !target.propagatingInvalidation)
				target.invalidate();
		}

		@Override
		public void requestLayout() {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'requestLayout'");
		}
	}

	public android.view.Display getDefaultDisplay() {
		return new android.view.Display();
	}

	/* an app has one window, which fills the display */
	public WindowMetrics getCurrentWindowMetrics() {
		Rect bounds = new Rect();
		getDefaultDisplay().getRectSize(bounds);
		return new WindowMetrics(bounds, new WindowInsets());
	}

	public WindowMetrics getMaximumWindowMetrics() {
		return getCurrentWindowMetrics();
	}

	@Override
	public void addView(View view, android.view.ViewGroup.LayoutParams params) {
		Slog.v(TAG, "addView(" + view + ", " + params + ") called");
		view.setLayoutParams(params);
		view.parent = new WindowViewParent();
		view.atlDispatchAttachedToWindow();
		Rect displayFrame = new Rect();
		view.getWindowVisibleDisplayFrame(displayFrame);
		view.internalSetDefaultMeasureSpec(View.MeasureSpec.AT_MOST | displayFrame.width(), View.MeasureSpec.AT_MOST | displayFrame.height());
		WindowManager.LayoutParams windowParams = (WindowManager.LayoutParams)params;
		native_addView(view.widget, windowParams.type, windowParams.x, windowParams.y, params.width, params.height);
		synchronized (atlRootViews) {
			atlRootViews.add(view);
		}
	}

	@Override
	public void updateViewLayout(View view, android.view.ViewGroup.LayoutParams params) {
		Slog.v(TAG, "updateViewLayout(" + view + ", " + params + ") called");
		Rect displayFrame = new Rect();
		view.getWindowVisibleDisplayFrame(displayFrame);
		view.internalSetDefaultMeasureSpec(View.MeasureSpec.AT_MOST | displayFrame.width(), View.MeasureSpec.AT_MOST | displayFrame.height());
		WindowManager.LayoutParams windowParams = (WindowManager.LayoutParams)params;
		view.setLayoutParams(params);
		native_updateViewLayout(view.widget, windowParams.x, windowParams.y, params.width, params.height);
	}

	@Override
	public void removeView(View view) {
		native_removeView(view.widget);
		view.parent = null;
		synchronized (atlRootViews) {
			atlRootViews.remove(view);
		}
	}

	@Override
	public void removeViewImmediate(View view) {
		removeView(view);
	}

	private static native void native_addView(long widget, int type, int x, int y, int width, int height);
	private static native void native_updateViewLayout(long widget, int x, int y, int width, int height);
	private static native void native_removeView(long widget);
}
