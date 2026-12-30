package android.view;

public interface ViewParent {
	/* the parent asks its own parent, the top one starts the mode for the window */
	public default ActionMode startActionModeForChild(View originalView, ActionMode.Callback callback, int type) {
		ViewParent parent = getParent();
		if (parent != null)
			return parent.startActionModeForChild(originalView, callback, type);
		return android.atl.FloatingActionMode.startFromRoot(originalView, callback, type);
	}

	public default ActionMode startActionModeForChild(View originalView, ActionMode.Callback callback) {
		return startActionModeForChild(originalView, callback, ActionMode.TYPE_PRIMARY);
	}

	public abstract ViewParent getParent();

	public boolean isLayoutRequested();

	public void requestDisallowInterceptTouchEvent(boolean disallowIntercept);

	public abstract boolean onStartNestedScroll(View child, View target, int nestedScrollAxes);

	public boolean onNestedPreFling(View target, float velocityX, float velocityY);

	public boolean onNestedFling(View target, float velocityX, float velocityY, boolean consumed);

	public void onNestedScrollAccepted(View child, View target, int nestedScrollAxes);

	public void onNestedPreScroll(View target, int dx, int dy, int[] consumed);

	public void onNestedScroll(View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed);

	public void onStopNestedScroll(View target);

	public void onDescendantInvalidated(View child, View target);

	public void requestLayout();

	public void notifySubtreeAccessibilityStateChanged(View child, View source, int changeType);

	public boolean requestSendAccessibilityEvent(View child, android.view.accessibility.AccessibilityEvent event);

	public boolean requestChildRectangleOnScreen(View child, android.graphics.Rect rectangle, boolean immediate);
}
