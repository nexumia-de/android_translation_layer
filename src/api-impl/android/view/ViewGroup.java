package android.view;

import android.R;
import android.animation.LayoutTransition;
import android.annotation.UnsupportedAppUsage;
import android.atl.GskCanvas;
import android.atl.annotation.Export;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.os.Parcelable;
import android.util.AttributeSet;
import android.util.Log;
import android.util.Slog;
import android.util.SparseArray;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import android.view.accessibility.AccessibilityEvent;
import java.util.Objects;

public class ViewGroup extends View implements ViewParent, ViewManager {
	/* clang-format off */
	static final int FLAG_CLIP_CHILDREN        = (1 << 0);
	static final int FLAG_INVALIDATE_REQUIRED  = (1 << 2);
	static final int FLAG_ANIMATION_DONE       = (1 << 4);
	static final int FLAG_OPTIMIZE_INVALIDATE  = (1 << 7);
	static final int FLAG_CLEAR_TRANSFORMATION = (1 << 8);
	@UnsupportedAppUsage
	protected static final int FLAG_USE_CHILD_DRAWING_ORDER = (1 << 10);
	@UnsupportedAppUsage
	protected static final int FLAG_SUPPORT_STATIC_TRANSFORMATIONS = (1 << 11);
	private static final int FLAG_MASK_FOCUSABILITY  = (3 << 17);
	public static final int FOCUS_BEFORE_DESCENDANTS = (1 << 17);
	public static final int FOCUS_AFTER_DESCENDANTS  = (2 << 17);
	public static final int FOCUS_BLOCK_DESCENDANTS  = (3 << 17);
	@UnsupportedAppUsage
	protected static final int FLAG_DISALLOW_INTERCEPT = (1 << 19);
	static final int FLAG_IS_TRANSITION_GROUP          = (1 << 24);
	static final int FLAG_IS_TRANSITION_GROUP_SET      = (1 << 25);
	static final int FLAG_TOUCHSCREEN_BLOCKS_FOCUS     = (1 << 26);
	/* clang-format on */

	public ArrayList<View> children;
	private ArrayList<View> detachedChildren;
	private boolean pendingHideDetachedChildren = false;
	private OnHierarchyChangeListener onHierarchyChangeListener;
	private LayoutTransition transition;
	private ViewGroupOverlay viewGroupOverlay;

	public ViewGroup(Context context) {
		this(context, null);
	}

	public ViewGroup(Context context, AttributeSet attrs) {
		this(context, attrs, 0);
	}

	public ViewGroup(Context context, AttributeSet attrs, int defStyleAttr) {
		this(context, attrs, defStyleAttr, 0);
	}

	public ViewGroup(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		super(context, attrs, defStyleAttr);

		children = new ArrayList<View>();
		detachedChildren = new ArrayList<View>();
		if (attrs != null) {
			android.content.res.TypedArray a = context.obtainStyledAttributes(attrs, com.android.internal.R.styleable.ViewGroup, defStyleAttr, defStyleRes);
			clipChildren = a.getBoolean(com.android.internal.R.styleable.ViewGroup_clipChildren, true);
			a.recycle();
			if (!clipChildren)
				native_setClipChildren(widget, false);
		}
	}

	/* as on Android, children are clipped to the bounds of their parent unless it says otherwise;
	 * View.dispatchDraw clips (only views drawn through Java draw their children there) */
	private boolean clipChildren = true;

	public void addView(View child) {
		addView(child, -1);
	}

	public void addView(View child, int index) {
		LayoutParams params = child.getLayoutParams();
		if (params == null) {
			params = generateDefaultLayoutParams();
		}
		addView(child, index, params);
	}

	public void addView(View child, LayoutParams params) {
		addView(child, -1, params);
	}

	public void addView(View child, int width, int height) {
		final LayoutParams params = generateDefaultLayoutParams();
		params.width = width;
		params.height = height;
		addView(child, params);
	}

	public void addView(View child, int index, LayoutParams params) {
		addViewInternal(child, index, params, true);
		requestLayout();
	}

	public void onViewAdded(View view) {}
	public void onViewRemoved(View view) {}

	protected void addViewInternal(View child, int index, LayoutParams params, boolean callOnViewAdded) {
		if (child.parent == this)
			return;
		if (!checkLayoutParams(params))
			params = generateLayoutParams(params);

		child.parent = this;
		child.setLayoutParams(params);
		if (index < 0)
			index = children.size();
		children.add(index, child);
		int sortedIndex = index;
		ArrayList<View> sortedChildren = childrenByZ();
		if (sortedChildren != children)
			sortedIndex = sortedChildren.indexOf(child);
		native_addView(widget, child.widget, sortedIndex, params);
		syncDrawingOrder();
		if (callOnViewAdded) {
			onViewAdded(child);
			if (onHierarchyChangeListener != null)
				onHierarchyChangeListener.onChildViewAdded(this, child);
		}
	}

	/* Android draws and dispatches touches in the order of the children's Z (elevation +
	 * translationZ), keeping the order of children with the same Z; that order is the child
	 * order, or the one getChildDrawingOrder() gives when a group enabled it
	 * (buildOrderedChildList in AOSP). Returns the children themselves when nothing reorders. */
	private ArrayList<View> childrenByZ() {
		ArrayList<View> children = this.children;
		if (childrenDrawingOrderEnabled && children.size() > 1) {
			int count = children.size();
			ArrayList<View> ordered = new ArrayList<View>(count);
			for (int i = 0; i < count; i++) {
				int index = getChildDrawingOrder(count, i);
				if (index < 0 || index >= count)
					throw new IndexOutOfBoundsException("getChildDrawingOrder() returned invalid index " + index + " (child count is " + count + ")");
				ordered.add(children.get(index));
			}
			children = ordered;
		}
		float z = 0;
		boolean sameZ = true;
		for (int i = 0; i < children.size(); i++) {
			float childZ = children.get(i).getZ();
			if (i == 0)
				z = childZ;
			else if (childZ != z) {
				sameZ = false;
				break;
			}
		}
		if (sameZ)
			return children;
		ArrayList<View> sortedChildren = new ArrayList<View>(children);
		sortedChildren.sort(new Comparator<View>() {
			@Override
			public int compare(View o1, View o2) {
				return Float.compare(o1.getZ(), o2.getZ());
			}
		});
		return sortedChildren;
	}

	/* called by a child whose Z changed: move its widget to its place in the drawing order */
	void onChildZChanged(View child) {
		if (!children.contains(child))
			return;
		ArrayList<View> sortedChildren = childrenByZ();
		int index = sortedChildren.indexOf(child);
		View next = index + 1 < sortedChildren.size() ? sortedChildren.get(index + 1) : null;
		native_reorderChild(widget, child.widget, next != null ? next.widget : 0);
		invalidate();
	}

	private View touchTarget;
	private boolean intercepting_touch = false;

	private boolean isTouchPointInView(float x, float y, View child) {
		if (child.getVisibility() != View.VISIBLE)
			return false;
		float localX = x + getScrollX() - child.getLeft();
		float localY = y + getScrollY() - child.getTop();
		if (child.atlHasLinearTransform()) {
			Matrix inverse = new Matrix();
			if (!child.getMatrix().invert(inverse))
				return false;
			float[] point = {localX, localY};
			inverse.mapPoints(point);
			localX = point[0];
			localY = point[1];
		} else {
			localX -= child.getTranslationX();
			localY -= child.getTranslationY();
		}
		return localX >= 0 && localX <= child.getWidth() && localY >= 0 && localY <= child.getHeight();
	}

	private boolean dispatchTransformedTouchEvent(MotionEvent event, boolean cancel, View child) {
		int oldAction = event.getAction();
		if (cancel)
			event.setAction(MotionEvent.ACTION_CANCEL);

		boolean handled;
		Matrix inverse = null;
		if (child.atlHasLinearTransform()) {
			inverse = new Matrix();
			if (!child.getMatrix().invert(inverse))
				inverse = null;
		}
		if (inverse != null) {
			/* like Android: the child gets a copy with its own coordinates */
			MotionEvent copy = MotionEvent.obtain(event);
			copy.offsetLocation(getScrollX() - child.getLeft(), getScrollY() - child.getTop());
			copy.transform(inverse);
			handled = child.dispatchTouchEvent(copy);
			copy.recycle();
		} else {
			float offsetX = getScrollX() - child.getLeft() - child.getTranslationX();
			float offsetY = getScrollY() - child.getTop() - child.getTranslationY();
			event.offsetLocation(offsetX, offsetY);
			handled = child.dispatchTouchEvent(event);
			event.offsetLocation(-offsetX, -offsetY);
		}

		if (cancel)
			event.setAction(oldAction);
		return handled;
	}

	@Override
	public void dispatchConfigurationChanged(Configuration newConfig) {
		super.dispatchConfigurationChanged(newConfig);
		for (View child : children.toArray(new View[0]))
			child.dispatchConfigurationChanged(newConfig);
	}

	@Export
	@Override
	public boolean dispatchTouchEvent(MotionEvent event) {
		int action = event.getActionMasked();
		if (action == MotionEvent.ACTION_DOWN) {
			if (touchTarget != null) {
				dispatchTransformedTouchEvent(event, true, touchTarget);
				touchTarget = null;
			}
			disallowIntercept = false;
			intercepting_touch = false;
		}

		if (!intercepting_touch && !disallowIntercept) {
			intercepting_touch = onInterceptTouchEvent(event);
			if ((intercepting_touch) && touchTarget != null) {
				dispatchTransformedTouchEvent(event, true, touchTarget);
				touchTarget = null;
			}
		}

		boolean handled = false;

		if (!intercepting_touch && touchTarget != null) {
			handled = dispatchTransformedTouchEvent(event, false, touchTarget);
		} else if (!intercepting_touch && action == MotionEvent.ACTION_DOWN) {
			// Find a child that handles the gesture, trying siblings front to back.
			ArrayList<View> sortedChildren = childrenByZ();
			for (int i = sortedChildren.size() - 1; i >= 0; i--) {
				View child = sortedChildren.get(i);
				if (!isTouchPointInView(event.getX(), event.getY(), child))
					continue;
				handled = dispatchTransformedTouchEvent(event, false, child);
				if (handled) {
					touchTarget = child;
					break;
				}
			}
		}

		if (touchTarget == null)
			handled = super.dispatchTouchEvent(event);

		if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
			touchTarget = null;
			intercepting_touch = false;
			disallowIntercept = false;
		}

		return handled;
	}

	protected boolean addViewInLayout(View child, int index, LayoutParams params) {
		if (detachedChildren.contains(child))
			attachViewToParent(child, index, params);
		else
			addViewInternal(child, index, params, true);
		return true;
	}

	protected boolean addViewInLayout(View child, int index, LayoutParams params, boolean preventRequestLayout) {
		if (detachedChildren.contains(child))
			attachViewToParent(child, index, params);
		else
			addViewInternal(child, index, params, true);
		if (!preventRequestLayout)
			requestLayout();
		return true;
	}

	// This internal method is used to share code between removeView and removeViewInLayout.
	// Reusing removeView in removeViewInLayout is not possible, because e.g.
	// ViewPager overrides removeView to call removeViewInLayout
	protected void removeViewInternal(View child) {
		if (child == null || child.parent != this)
			return;
		child.parent = null;
		children.remove(child);
		native_removeView(widget, child.widget);
		syncDrawingOrder();
		onViewRemoved(child);
		if (onHierarchyChangeListener != null) {
			onHierarchyChangeListener.onChildViewRemoved(this, child);
		}
	}

	public void removeView(View child) {
		removeViewInternal(child);
		requestLayout();
	}

	public void removeViewInLayout(View child) {
		removeViewInternal(child);
	}

	/* not through the overridable removeView, as on Android: ViewAnimator's removeView calls
	 * removeViewAt, which recursed until the stack overflowed (Instagram) */
	public void removeViewAt(int index) {
		removeViewInternal(children.get(index));
		requestLayout();
	}

	public void removeViews(int start, int count) {
		removeViewsInLayout(start, count);
		requestLayout();
	}

	public void removeViewsInLayout(int start, int count) {
		for (int i = start + count - 1; i >= start; i--)
			removeViewInternal(children.get(i));
	}

	public void removeAllViews() {
		for (Iterator<View> it = children.iterator(); it.hasNext();) {
			View child = it.next();
			child.parent = null;
			it.remove();
			native_removeView(widget, child.widget);
			onViewRemoved(child);
			if (onHierarchyChangeListener != null) {
				onHierarchyChangeListener.onChildViewRemoved(this, child);
			}
		}
		requestLayout();
	}

	public void detachViewFromParent(int index) {
		detachViewFromParent(getChildAt(index));
	}

	public void attachViewToParent(View view, int index, LayoutParams params) {
		if (!detachedChildren.remove(view)) {
			addViewInternal(view, index, params, false);
		}
		if (!checkLayoutParams(params))
			params = generateLayoutParams(params);

		view.parent = this;
		view.setLayoutParams(params);
		if (index < 0)
			index = children.size();
		children.add(index, view);
		view.native_setVisibility(view.widget, view.getVisibility(), view.getAlpha(), view.isEnabled());
	}

	protected void removeDetachedView(View child, boolean animate) {
		if (!detachedChildren.remove(child))
			return;
		child.parent = null;
		native_removeView(widget, child.widget);
		if (onHierarchyChangeListener != null) {
			onHierarchyChangeListener.onChildViewRemoved(this, child);
		}
	}

	@Override
	protected void dispatchVisibilityChanged(View changedView, int visibility) {
		if (children == null) // happens if this gets called during super constructor
			return;

		for (View child : children) {
			child.dispatchVisibilityChanged(changedView, visibility);
		}
	}

	protected native void native_addView(long widget, long child, int index, LayoutParams params);
	protected native void native_removeView(long widget, long child);
	private native void native_reorderChild(long widget, long child, long next);
	@Override
	protected native void native_drawChildren(long widget, long snapshot);
	protected native void native_drawChild(long widget, long child, long snapshot);
	protected native void native_setClipChildren(long widget, boolean clip);
	@Override
	protected void native_drawContent(long widget, long snapshot) {}

	public View getChildAt(int index) {
		try {
			return children.get(index);
		} catch (IndexOutOfBoundsException e) {
			return null;
		}
	}

	public int indexOfChild(View child) {
		return children.indexOf(child);
	}

	public void updateViewLayout(View view, ViewGroup.LayoutParams params) {
		view.setLayoutParams(params);
		view.requestLayout();
	}

	public LayoutParams generateLayoutParams(AttributeSet attrs) {
		return new LayoutParams(getContext(), attrs);
	}
	protected LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
		return p;
	}

	public void bringChildToFront(View child) {
		// TODO: actually implement this (might make sense to implement it in the subclasses instead), when applicable
	}

	/**
	 * Returns the number of children in the group.
	 *
	 * @return a positive integer representing the number of children in
	 *         the group
	 */
	public int getChildCount() {
		return children.size();
	}

	public void setMotionEventSplittingEnabled(boolean enabled) {}

	public boolean isMotionEventSplittingEnabled() {
		return true;
	}

	public void setOnHierarchyChangeListener(OnHierarchyChangeListener listener) {
		this.onHierarchyChangeListener = listener;
	}

	protected boolean checkLayoutParams(LayoutParams params) {
		return true;
	}

	public LayoutTransition getLayoutTransition() {
		if (transition == null)
			transition = new LayoutTransition();
		return transition;
	}

	public static int getChildMeasureSpec(int spec, int padding, int childDimension) {
		int specMode = MeasureSpec.getMode(spec);
		int specSize = MeasureSpec.getSize(spec);
		int size = Math.max(0, specSize - padding);
		int resultSize = 0;
		int resultMode = 0;
		switch (specMode) {
			// Parent has imposed an exact size on us
			case MeasureSpec.EXACTLY:
				if (childDimension >= 0) {
					resultSize = childDimension;
					resultMode = MeasureSpec.EXACTLY;
				} else if (childDimension == LayoutParams.MATCH_PARENT) {
					// Child wants to be our size. So be it.
					resultSize = size;
					resultMode = MeasureSpec.EXACTLY;
				} else if (childDimension == LayoutParams.WRAP_CONTENT) {
					// Child wants to determine its own size. It can't be
					// bigger than us.
					resultSize = size;
					resultMode = MeasureSpec.AT_MOST;
				}
				break;
			// Parent has imposed a maximum size on us
			case MeasureSpec.AT_MOST:
				if (childDimension >= 0) {
					// Child wants a specific size... so be it
					resultSize = childDimension;
					resultMode = MeasureSpec.EXACTLY;
				} else if (childDimension == LayoutParams.MATCH_PARENT) {
					// Child wants to be our size, but our size is not fixed.
					// Constrain child to not be bigger than us.
					resultSize = size;
					resultMode = MeasureSpec.AT_MOST;
				} else if (childDimension == LayoutParams.WRAP_CONTENT) {
					// Child wants to determine its own size. It can't be
					// bigger than us.
					resultSize = size;
					resultMode = MeasureSpec.AT_MOST;
				}
				break;
			// Parent asked to see how big we want to be
			case MeasureSpec.UNSPECIFIED:
				if (childDimension >= 0) {
					// Child wants a specific size... let them have it
					resultSize = childDimension;
					resultMode = MeasureSpec.EXACTLY;
				} else if (childDimension == LayoutParams.MATCH_PARENT) {
					// Child wants to be our size... find out how big it should
					// be
					resultSize = 0; // View.sUseZeroUnspecifiedMeasureSpec ? 0 : size;
					resultMode = MeasureSpec.UNSPECIFIED;
				} else if (childDimension == LayoutParams.WRAP_CONTENT) {
					// Child wants to determine its own size.... find out how
					// big it should be
					resultSize = 0; // View.sUseZeroUnspecifiedMeasureSpec ? 0 : size;
					resultMode = MeasureSpec.UNSPECIFIED;
				}
				break;
		}
		// noinspection ResourceType
		return MeasureSpec.makeMeasureSpec(resultSize, resultMode);
	}

	protected void measureChildWithMargins(View child,
	                                       int parentWidthMeasureSpec, int widthUsed,
	                                       int parentHeightMeasureSpec, int heightUsed) {
		final MarginLayoutParams lp = (MarginLayoutParams)child.getLayoutParams();
		final int childWidthMeasureSpec = getChildMeasureSpec(parentWidthMeasureSpec, paddingLeft + paddingRight + lp.leftMargin + lp.rightMargin + widthUsed, lp.width);
		final int childHeightMeasureSpec = getChildMeasureSpec(parentHeightMeasureSpec, paddingTop + paddingBottom + lp.topMargin + lp.bottomMargin + heightUsed, lp.height);
		child.measure(childWidthMeasureSpec, childHeightMeasureSpec);
	}

	protected void measureChild(View child, int parentWidthMeasureSpec,
	                            int parentHeightMeasureSpec) {
		final LayoutParams lp = child.getLayoutParams();
		final int childWidthMeasureSpec = getChildMeasureSpec(parentWidthMeasureSpec, paddingLeft + paddingRight, lp.width);
		final int childHeightMeasureSpec = getChildMeasureSpec(parentHeightMeasureSpec, paddingTop + paddingBottom, lp.height);
		child.measure(childWidthMeasureSpec, childHeightMeasureSpec);
	}

	protected void measureChildren(int widthMeasureSpec, int heightMeasureSpec) {
		for (View child : children) {
			measureChild(child, widthMeasureSpec, heightMeasureSpec);
		}
	}

	public void setAddStatesFromChildren(boolean addsStates) {}

	public View getFocusedChild() { return null; }

	public int getDescendantFocusability() { return 0; }

	public void startViewTransition(View view) {}
	public void endViewTransition(View view) {}

	protected LayoutParams generateDefaultLayoutParams() {
		return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
	}

	public void focusableViewAvailable(View v) {}

	private boolean childrenDrawingOrderEnabled;
	private ArrayList<View> nativeDrawingOrder;
	private boolean drawingOrderSyncPosted;

	protected void setChildrenDrawingOrderEnabled(boolean enabled) {
		childrenDrawingOrderEnabled = enabled;
		syncDrawingOrder();
	}

	/* The children's widgets are drawn (and picked) in their order in this group's widget.
	 * Android asks getChildDrawingOrder() at every draw; here the widgets are put into that order
	 * whenever the group is invalidated, laid out or changes its children - a group that changes
	 * its order has to invalidate itself on Android too. Posted, as widgets must not be moved
	 * while the window is drawn. */
	private void syncDrawingOrder() {
		if (!childrenDrawingOrderEnabled && nativeDrawingOrder == null)
			return;
		if (drawingOrderSyncPosted)
			return;
		drawingOrderSyncPosted = true;
		post(new Runnable() {
			@Override
			public void run() {
				drawingOrderSyncPosted = false;
				ArrayList<View> order;
				try {
					order = new ArrayList<View>(childrenByZ());
				} catch (IndexOutOfBoundsException e) {
					return;
				}
				if (order.equals(nativeDrawingOrder) || new java.util.HashSet<View>(order).size() != order.size())
					return;
				if (nativeDrawingOrder == null && order.equals(children)) {
					nativeDrawingOrder = order;
					return;
				}
				for (int i = order.size() - 1; i >= 0; i--)
					native_reorderChild(widget, order.get(i).widget, i + 1 < order.size() ? order.get(i + 1).widget : 0);
				nativeDrawingOrder = order;
			}
		});
	}

	@Override
	public void invalidate() {
		super.invalidate();
		syncDrawingOrder();
	}

	@Override
	public void requestLayout() {
		super.requestLayout();
		syncDrawingOrder();
	}

	public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
		for (ViewGroup iter = this; iter != null; iter = iter.parent instanceof ViewGroup ? (ViewGroup)iter.parent : null)
			iter.disallowIntercept = disallowIntercept;
	}

	protected boolean isChildrenDrawingOrderEnabled() { return childrenDrawingOrderEnabled; }

	/* Android's routing between the two variants, so a subclass overriding either one is asked */
	private static final ActionMode SENTINEL_ACTION_MODE = new ActionMode() {
		public void setTitle(CharSequence title) {}
		public void setTitle(int resId) {}
		public void setSubtitle(CharSequence subtitle) {}
		public void setSubtitle(int resId) {}
		public void setCustomView(View view) {}
		public void invalidate() {}
		public void finish() {}
		public Menu getMenu() { return null; }
		public CharSequence getTitle() { return null; }
		public CharSequence getSubtitle() { return null; }
		public View getCustomView() { return null; }
		public MenuInflater getMenuInflater() { return null; }
	};
	private boolean startActionModeIsTyped;
	private boolean startActionModeIsNotTyped;

	@Override
	public ActionMode startActionModeForChild(View originalView, ActionMode.Callback callback) {
		if (startActionModeIsTyped)
			return SENTINEL_ACTION_MODE;
		startActionModeIsNotTyped = true;
		try {
			return startActionModeForChild(originalView, callback, ActionMode.TYPE_PRIMARY);
		} finally {
			startActionModeIsNotTyped = false;
		}
	}

	@Override
	public ActionMode startActionModeForChild(View originalView, ActionMode.Callback callback, int type) {
		if (!startActionModeIsNotTyped && type == ActionMode.TYPE_PRIMARY) {
			ActionMode mode;
			startActionModeIsTyped = true;
			try {
				mode = startActionModeForChild(originalView, callback);
			} finally {
				startActionModeIsTyped = false;
			}
			if (mode != SENTINEL_ACTION_MODE)
				return mode;
		}
		ViewParent parent = getParent();
		if (parent != null)
			return parent.startActionModeForChild(originalView, callback, type);
		return android.atl.FloatingActionMode.startFromRoot(originalView, callback, type);
	}

	@Override
	public boolean onStartNestedScroll(View child, View target, int nestedScrollAxes) {
		return false;
	}

	/* AOSP: a plain ViewGroup passes nested scrolls it accepted on to its own parent */
	private int nestedScrollAxes;

	@Override
	public boolean onNestedPreFling(View target, float velocityX, float velocityY) {
		return dispatchNestedPreFling(velocityX, velocityY);
	}

	@Override
	public boolean onNestedFling(View target, float velocityX, float velocityY, boolean consumed) {
		return dispatchNestedFling(velocityX, velocityY, consumed);
	}

	public int getNestedScrollAxes() {
		return nestedScrollAxes;
	}

	public void setClipToPadding(boolean clipToPadding) {}

	public View findViewById(int id) {
		if (id == NO_ID)
			return null;
		if (Log.isLoggable(TAG, Log.VERBOSE))
			Slog.v(TAG, "findViewById: looking for id: " + String.format("%x", id) + "(" + getResources().getAssets().getResourceName(id) + ")"
			            + " | checking: " + this + ",id: " + String.format("%x", this.getId()) + ", id_str: " + this.getIdName());
		if (this.id == id) {
			if (Log.isLoggable(TAG, Log.VERBOSE))
				Slog.v(TAG, "findViewById: found: " + this + " | id: " + String.format("%x", this.getId()) + ", id_str: " + this.getIdName());
			return this;
		}
		for (View child : children) {
			View result = child.findViewById(id);
			if (result != null)
				return result;
		}
		return null;
	}

	public void detachViewFromParent(View view) {
		children.remove(view);
		view.parent = null;
		detachedChildren.add(view);
		if (!pendingHideDetachedChildren) {
			pendingHideDetachedChildren = true;
			post(new Runnable() {
				@Override
				public void run() {
					pendingHideDetachedChildren = false;
					for (View child : detachedChildren)
						child.native_setVisibility(child.widget, GONE, 0, false);
				}
			});
		}
	}

	public void setTouchscreenBlocksFocus(boolean touchscreenBlocksFocus) {}

	public void setClipChildren(boolean clipChildren) {
		if (this.clipChildren != clipChildren) {
			this.clipChildren = clipChildren;
			native_setClipChildren(widget, clipChildren);
			invalidate();
		}
	}

	@Override
	/* Copyright (C) 2006 The Android Open Source Project */
	protected void drawableStateChanged() {
		super.drawableStateChanged();

		if (children == null)
			return;
		for (View child : children) {
			if (child.isDuplicateParentStateEnabled()) {
				child.refreshDrawableState();
			}
		}
	}

	@Override
	/* Copyright (C) 2006 The Android Open Source Project */
	public void dispatchSetSelected(boolean selected) {
		if (children == null)
			return;
		for (View child : children)
			child.setSelected(selected);
	}

	@Override
	/* Copyright (C) 2006 The Android Open Source Project */
	public void dispatchSetActivated(boolean activated) {
		if (children == null)
			return;
		for (View child : children)
			child.setActivated(activated);
	}

	@Override
	/* Copyright (C) 2006 The Android Open Source Project */
	protected void dispatchSetPressed(boolean pressed) {
		if (children == null)
			return;
		for (View child : children) {
			// Children that are clickable on their own should not
			// show a pressed state when their parent view does.
			// Clearing a pressed state always propagates.
			if (!pressed || (!child.isClickable() && !child.isLongClickable())) {
				child.setPressed(pressed);
			}
		}
	}

	@Override
	public View findViewWithTag(Object tag) {
		if (Objects.equals(tag, getTag()))
			return this;
		for (View child : children) {
			View result = child.findViewWithTag(tag);
			if (result != null)
				return result;
		}
		return null;
	}

	public void setLayoutTransition(LayoutTransition transition) {
		this.transition = transition;
	}

	public boolean drawChild(Canvas canvas, View child, long drawingTime) {
		if (canvas instanceof GskCanvas)
			native_drawChild(widget, child.widget, ((GskCanvas)canvas).snapshot);
		return false;
	}

	/* as on Android: the child no longer has a layout requested */
	protected void cleanupLayoutState(View child) {
		child.atlClearLayoutRequested();
	}

	public boolean shouldDelayChildPressedState() { return false; }

	public void removeAllViewsInLayout() {
		for (int i = getChildCount() - 1; i >= 0; i--) {
			removeViewInLayout(getChildAt(i));
		}
	}

	public void offsetChildrenTopAndBottom(int offset) {
		// FIXME
	}

	private native void native_offsetRect(long from_widget, long to_widget, Rect rect);

	public final void offsetDescendantRectToMyCoords(View descendant, Rect rect) {
		native_offsetRect(descendant.widget, widget, rect);
	}

	public final void offsetRectIntoDescendantCoords(View descendant, Rect rect) {
		native_offsetRect(widget, descendant.widget, rect);
	}

	public boolean getClipToPadding() { return false; }

	public boolean isTransitionGroup() { return false; }

	/* drawing order = child order, unless a subclass says otherwise (setChildrenDrawingOrderEnabled) */
	protected int getChildDrawingOrder(int childCount, int drawingPosition) {
		return drawingPosition;
	}

	/* the view hierarchy is not saved yet (see View.saveHierarchyState) */
	protected void dispatchFreezeSelfOnly(SparseArray<Parcelable> container) {}

	protected void dispatchThawSelfOnly(SparseArray<Parcelable> container) {}

	public static class LayoutParams {
		public static final int FILL_PARENT = -1;
		public static final int MATCH_PARENT = -1;
		public static final int WRAP_CONTENT = -2;

		public int width = 0;
		public int height = 0;

		public LayoutParams() {
			// FIXME
		}

		public LayoutParams(LayoutParams source) {
			this.width = source.width;
			this.height = source.height;
		}

		public LayoutParams(int width, int height) {
			this.width = width;
			this.height = height;
		}

		public LayoutParams(Context context, AttributeSet attrs) {
			TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.ViewGroup_Layout);
			setBaseAttributes(a, R.styleable.ViewGroup_Layout_layout_width, R.styleable.ViewGroup_Layout_layout_height);
			a.recycle();
		}

		protected void setBaseAttributes(TypedArray a, int widthAttr, int heightAttr) {
			width = a.getLayoutDimension(widthAttr, "layout_width");
			height = a.getLayoutDimension(heightAttr, "layout_height");
		}

		public void resolveLayoutDirection(int layoutDirection) {}

		/**
		 * Used to animate layouts.
		 */
		//public LayoutAnimationController.AnimationParameters layoutAnimationParameters;
	}

	public static class MarginLayoutParams extends ViewGroup.LayoutParams {
		public int leftMargin;
		public int topMargin;
		public int rightMargin;
		public int bottomMargin;

		public MarginLayoutParams() {
			super();
		}

		public MarginLayoutParams(LayoutParams params) {
			super();
			width = params.width;
			height = params.height;
		}

		public MarginLayoutParams(int width, int height) {
			super(width, height);
		}

		public MarginLayoutParams(Context context, AttributeSet attributeSet) {
			super(context, attributeSet);
			TypedArray a = context.obtainStyledAttributes(attributeSet, com.android.internal.R.styleable.ViewGroup_MarginLayout);

			int margin = a.getDimensionPixelSize(com.android.internal.R.styleable.ViewGroup_MarginLayout_layout_margin, -1);

			int marginVertical = a.getDimensionPixelSize(com.android.internal.R.styleable.ViewGroup_MarginLayout_layout_marginVertical, -1);
			int marginHorizontal = a.getDimensionPixelSize(com.android.internal.R.styleable.ViewGroup_MarginLayout_layout_marginHorizontal, -1);

			int marginStart = a.getDimensionPixelSize(com.android.internal.R.styleable.ViewGroup_MarginLayout_layout_marginStart, -1);
			int marginEnd = a.getDimensionPixelSize(com.android.internal.R.styleable.ViewGroup_MarginLayout_layout_marginEnd, -1);

			leftMargin = 0;
			topMargin = 0;
			rightMargin = 0;
			bottomMargin = 0;

			if (margin >= 0) {
				leftMargin = margin;
				topMargin = margin;
				rightMargin = margin;
				bottomMargin = margin;
			} else {
				if (marginVertical >= 0) {
					topMargin = marginVertical;
					bottomMargin = marginVertical;
				} else {
					topMargin = a.getDimensionPixelSize(com.android.internal.R.styleable.ViewGroup_MarginLayout_layout_marginTop, 0);
					bottomMargin = a.getDimensionPixelSize(com.android.internal.R.styleable.ViewGroup_MarginLayout_layout_marginBottom, 0);
				}

				if (marginHorizontal >= 0) {
					leftMargin = marginHorizontal;
					rightMargin = marginHorizontal;
				} else {
					leftMargin = a.getDimensionPixelSize(com.android.internal.R.styleable.ViewGroup_MarginLayout_layout_marginLeft, 0);
					rightMargin = a.getDimensionPixelSize(com.android.internal.R.styleable.ViewGroup_MarginLayout_layout_marginRight, 0);

					if (marginStart >= 0) {
						leftMargin = marginStart;
					}

					if (marginEnd >= 0) {
						rightMargin = marginEnd;
					}
				}
			}

			a.recycle();
		}

		public MarginLayoutParams(ViewGroup.MarginLayoutParams source) {
			super();
			width = source.width;
			height = source.height;
			leftMargin = source.leftMargin;
			topMargin = source.topMargin;
			rightMargin = source.rightMargin;
			bottomMargin = source.bottomMargin;
		}

		public void setMargins(int left, int top, int right, int bottom) {
			leftMargin = left;
			topMargin = top;
			rightMargin = right;
			bottomMargin = bottom;
		}

		public int getMarginStart() {
			return leftMargin;
		}

		public int getMarginEnd() {
			return rightMargin;
		}

		public void setMarginStart(int marginStart) {
			leftMargin = marginStart;
		}
		public void setMarginEnd(int marginEnd) {
			rightMargin = marginEnd;
		}

		public int getLayoutDirection() { return LAYOUT_DIRECTION_LTR; }

		public boolean isMarginRelative() { return false; }
	}

	public interface OnHierarchyChangeListener {
		public void onChildViewAdded(View parent, View child);
		public void onChildViewRemoved(View parent, View child);
	}

	@Override
	public void onNestedScrollAccepted(View child, View target, int axes) {
		nestedScrollAxes = axes;
	}

	@Override
	public void onNestedPreScroll(View target, int dx, int dy, int[] consumed) {
		dispatchNestedPreScroll(dx, dy, consumed, null);
	}

	@Override
	public void onNestedScroll(View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed) {
		dispatchNestedScroll(dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, null);
	}

	@Override
	public void onStopNestedScroll(View target) {
		nestedScrollAxes = 0;
		stopNestedScroll();
	}

	public void requestChildFocus(View child, View focused) {}

	public boolean getClipChildren() {
		return clipChildren;
	}

	/* Since API 26 a view whose drawing only moved (a RenderNode's properties
	 * changed) tells its parent with onDescendantInvalidated instead of calling
	 * invalidate(): Compose does this for every scrolled or moved layer. Android
	 * then draws the next frame; here the target's GTK widget has to be queued.
	 * Coming from invalidate() it already is. */
	@Override
	public void onDescendantInvalidated(View child, View target) {
		if (target != null && !target.propagatingInvalidation)
			target.queueNativeDraw();
	}

	/* only matters to accessibility services, which ATL does not have */
	public void notifySubtreeAccessibilityStateChanged(View child, View source, int changeType) {}

	public boolean requestSendAccessibilityEvent(View child, AccessibilityEvent event) { return false; }

	public boolean onRequestSendAccessibilityEvent(View child, AccessibilityEvent event) { return true; }

	public boolean requestChildRectangleOnScreen(View child, Rect rectangle, boolean immediate) { return false; }

	public void setTransitionGroup(boolean isTransitionGroup) {}

	public boolean getTouchscreenBlocksFocus() { return false; }

	public ViewGroupOverlay getOverlay() {
		if (viewGroupOverlay == null)
			viewGroupOverlay = new ViewGroupOverlay();
		return viewGroupOverlay;
	}

	public void scheduleLayoutAnimation() {}

	private android.view.animation.LayoutAnimationController layoutAnimation;
	private android.view.animation.Animation.AnimationListener layoutAnimationListener;

	/* stored only: the children appear without their layout animation */
	public void setLayoutAnimation(android.view.animation.LayoutAnimationController controller) {
		layoutAnimation = controller;
	}

	public android.view.animation.LayoutAnimationController getLayoutAnimation() {
		return layoutAnimation;
	}

	public void setLayoutAnimationListener(android.view.animation.Animation.AnimationListener listener) {
		layoutAnimationListener = listener;
	}

	public android.view.animation.Animation.AnimationListener getLayoutAnimationListener() {
		return layoutAnimationListener;
	}

	public void startLayoutAnimation() {}

	public boolean addStatesFromChildren() { return false; }

	@Deprecated
	public void setPersistentDrawingCache(int drawingCacheToKeep) {
	}

	public View focusSearch(View focused, int direction) {
		return null;
	}

	/* androidx.transition (ChangeBounds) holds back layout requests while it moves the children */
	private boolean layoutSuppressed;

	/* only remembered: layout goes on, the transition's frames are a little off at worst */
	public void suppressLayout(boolean suppress) {
		layoutSuppressed = suppress;
	}

	public boolean isLayoutSuppressed() {
		return layoutSuppressed;
	}
}
