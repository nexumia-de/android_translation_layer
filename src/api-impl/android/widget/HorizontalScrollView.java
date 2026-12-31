package android.widget;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;

/* The horizontal counterpart of ScrollView, without a GTK widget of its own: the
 * position lives in View's scrollX, and the wrapper widget places the child there
 * (as for every view that overrides computeScroll). */
public class HorizontalScrollView extends FrameLayout {
	private boolean fillViewport;
	private int touchSlop;
	private int minimumVelocity;
	private int maximumVelocity;
	private boolean beingDragged;
	private float lastMotionX;
	private int activePointerId = -1;
	private VelocityTracker velocityTracker;
	private OverScroller scroller;

	public HorizontalScrollView(Context context) {
		this(context, null);
	}

	public HorizontalScrollView(Context context, AttributeSet attrs) {
		this(context, attrs, 0, 0);
	}

	public HorizontalScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
		this(context, attrs, defStyleAttr, 0);
	}

	public HorizontalScrollView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		super(context, attrs, defStyleAttr, defStyleRes);
		if (attrs != null) {
			/* fillViewport has the same attribute for both scroll views */
			TypedArray a = context.obtainStyledAttributes(attrs, com.android.internal.R.styleable.ScrollView, defStyleAttr, defStyleRes);
			fillViewport = a.getBoolean(com.android.internal.R.styleable.ScrollView_fillViewport, false);
			a.recycle();
		}
		ViewConfiguration configuration = ViewConfiguration.get(context);
		touchSlop = configuration.getScaledTouchSlop();
		minimumVelocity = configuration.getScaledMinimumFlingVelocity();
		maximumVelocity = configuration.getScaledMaximumFlingVelocity();
		scroller = new OverScroller(context);
	}

	public void setHorizontalScrollBarEnabled(boolean enabled) {}

	private int getScrollRange() {
		if (getChildCount() == 0)
			return 0;
		return Math.max(0, getChildAt(0).getWidth() - (getWidth() - getPaddingLeft() - getPaddingRight()));
	}

	public int getMaxScrollAmount() {
		return (int)(0.5f * getWidth());
	}

	@Override
	protected int computeHorizontalScrollRange() {
		if (getChildCount() == 0)
			return getWidth() - getPaddingLeft() - getPaddingRight();
		return Math.max(getChildAt(0).getRight(), getWidth() - getPaddingLeft() - getPaddingRight());
	}

	@Override
	protected int computeHorizontalScrollOffset() {
		return Math.max(0, getScrollX());
	}

	/* AOSP: the position is clamped to the child's size */
	@Override
	public void scrollTo(int x, int y) {
		if (getChildCount() > 0) {
			View child = getChildAt(0);
			x = clamp(x, getWidth() - getPaddingRight() - getPaddingLeft(), child.getWidth());
			y = clamp(y, getHeight() - getPaddingBottom() - getPaddingTop(), child.getHeight());
		}
		int oldX = getScrollX();
		int oldY = getScrollY();
		if (x == oldX && y == oldY)
			return;
		super.scrollTo(x, y);
		onScrollChanged(x, y, oldX, oldY);
	}

	private static int clamp(int n, int my, int child) {
		if (my >= child || n < 0)
			return 0;
		if (my + n > child)
			return child - my;
		return n;
	}

	/* the wrapper widget asks for the position here before it places the child */
	@Override
	public void computeScroll() {
		if (scroller.computeScrollOffset()) {
			scrollTo(scroller.getCurrX(), scroller.getCurrY());
			if (!scroller.isFinished())
				postInvalidateOnAnimation();
		}
	}

	private boolean inChild(int x, int y) {
		if (getChildCount() == 0)
			return false;
		int scrollX = getScrollX();
		View child = getChildAt(0);
		return !(y < child.getTop() || y >= child.getBottom() || x < child.getLeft() - scrollX || x >= child.getRight() - scrollX);
	}

	private void initOrResetVelocityTracker() {
		if (velocityTracker == null)
			velocityTracker = VelocityTracker.obtain();
		else
			velocityTracker.clear();
	}

	private void initVelocityTrackerIfNotExists() {
		if (velocityTracker == null)
			velocityTracker = VelocityTracker.obtain();
	}

	private void recycleVelocityTracker() {
		if (velocityTracker != null) {
			velocityTracker.recycle();
			velocityTracker = null;
		}
	}

	private void startDrag() {
		beingDragged = true;
		ViewParent parent = getParent();
		if (parent != null)
			parent.requestDisallowInterceptTouchEvent(true);
	}

	private void endDrag() {
		beingDragged = false;
		activePointerId = -1;
		recycleVelocityTracker();
	}

	private void onSecondaryPointerUp(MotionEvent event) {
		int pointerIndex = event.getActionIndex();
		if (event.getPointerId(pointerIndex) == activePointerId) {
			int newPointerIndex = pointerIndex == 0 ? 1 : 0;
			lastMotionX = event.getX(newPointerIndex);
			activePointerId = event.getPointerId(newPointerIndex);
			if (velocityTracker != null)
				velocityTracker.clear();
		}
	}

	@Override
	public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
		if (disallowIntercept)
			recycleVelocityTracker();
		super.requestDisallowInterceptTouchEvent(disallowIntercept);
	}

	/* As in Android's HorizontalScrollView: the children get the touch until it
	 * moves horizontally beyond the touch slop, then the scroll view takes it. */
	@Override
	public boolean onInterceptTouchEvent(MotionEvent event) {
		int action = event.getActionMasked();
		if (action == MotionEvent.ACTION_MOVE && beingDragged)
			return true;
		if (super.onInterceptTouchEvent(event))
			return true;
		switch (action) {
			case MotionEvent.ACTION_MOVE: {
				if (activePointerId == -1)
					break;
				int pointerIndex = event.findPointerIndex(activePointerId);
				if (pointerIndex == -1)
					break;
				float x = event.getX(pointerIndex);
				if (Math.abs(x - lastMotionX) > touchSlop) {
					startDrag();
					lastMotionX = x;
					initVelocityTrackerIfNotExists();
					velocityTracker.addMovement(event);
				}
				break;
			}
			case MotionEvent.ACTION_DOWN: {
				if (!inChild((int)event.getX(), (int)event.getY())) {
					beingDragged = false;
					recycleVelocityTracker();
					break;
				}
				lastMotionX = event.getX();
				activePointerId = event.getPointerId(0);
				initOrResetVelocityTracker();
				velocityTracker.addMovement(event);
				/* a touch during a fling catches the content */
				beingDragged = !scroller.isFinished();
				break;
			}
			case MotionEvent.ACTION_CANCEL:
			case MotionEvent.ACTION_UP:
				endDrag();
				break;
			case MotionEvent.ACTION_POINTER_UP:
				onSecondaryPointerUp(event);
				break;
		}
		return beingDragged;
	}

	@Override
	public boolean onTouchEvent(MotionEvent event) {
		initVelocityTrackerIfNotExists();
		switch (event.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				if (getChildCount() == 0)
					return false;
				if (!scroller.isFinished()) {
					scroller.abortAnimation();
					startDrag();
				}
				lastMotionX = event.getX();
				activePointerId = event.getPointerId(0);
				break;
			case MotionEvent.ACTION_MOVE: {
				int pointerIndex = event.findPointerIndex(activePointerId);
				if (pointerIndex == -1)
					break;
				float x = event.getX(pointerIndex);
				float deltaX = lastMotionX - x;
				if (!beingDragged && Math.abs(deltaX) > touchSlop) {
					startDrag();
					deltaX += deltaX > 0 ? -touchSlop : touchSlop;
				}
				if (beingDragged) {
					lastMotionX = x;
					scrollTo(getScrollX() + Math.round(deltaX), getScrollY());
				}
				break;
			}
			case MotionEvent.ACTION_UP:
				if (beingDragged) {
					velocityTracker.addMovement(event);
					velocityTracker.computeCurrentVelocity(1000, maximumVelocity);
					int initialVelocity = (int)velocityTracker.getXVelocity(activePointerId);
					if (Math.abs(initialVelocity) > minimumVelocity)
						fling(-initialVelocity);
				}
				endDrag();
				return true;
			case MotionEvent.ACTION_CANCEL:
				endDrag();
				return true;
			case MotionEvent.ACTION_POINTER_DOWN: {
				int index = event.getActionIndex();
				lastMotionX = event.getX(index);
				activePointerId = event.getPointerId(index);
				break;
			}
			case MotionEvent.ACTION_POINTER_UP:
				onSecondaryPointerUp(event);
				int index = event.findPointerIndex(activePointerId);
				if (index != -1)
					lastMotionX = event.getX(index);
				break;
		}
		if (velocityTracker != null)
			velocityTracker.addMovement(event);
		return true;
	}

	/**
	 * Fling the scroll view; positive numbers scroll to the right.
	 */
	public void fling(int velocityX) {
		if (getChildCount() == 0)
			return;
		scroller.fling(getScrollX(), getScrollY(), velocityX, 0, 0, getScrollRange(), 0, 0);
		postInvalidateOnAnimation();
	}

	public final void smoothScrollBy(int dx, int dy) {
		if (getChildCount() == 0)
			return;
		int scrollX = getScrollX();
		dx = Math.max(0, Math.min(scrollX + dx, getScrollRange())) - scrollX;
		scroller.startScroll(scrollX, getScrollY(), dx, 0);
		postInvalidateOnAnimation();
	}

	public final void smoothScrollTo(int x, int y) {
		smoothScrollBy(x - getScrollX(), y - getScrollY());
	}

	/* AOSP: the child's width is unbounded, whatever its layout params say */
	@Override
	protected void measureChild(View child, int parentWidthMeasureSpec, int parentHeightMeasureSpec) {
		ViewGroup.LayoutParams lp = child.getLayoutParams();
		int childHeightMeasureSpec = getChildMeasureSpec(parentHeightMeasureSpec, getPaddingTop() + getPaddingBottom(), lp.height);
		child.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), childHeightMeasureSpec);
	}

	@Override
	protected void measureChildWithMargins(View child, int parentWidthMeasureSpec, int widthUsed, int parentHeightMeasureSpec, int heightUsed) {
		MarginLayoutParams lp = (MarginLayoutParams)child.getLayoutParams();
		int childHeightMeasureSpec = getChildMeasureSpec(parentHeightMeasureSpec, getPaddingTop() + getPaddingBottom() + lp.topMargin + lp.bottomMargin + heightUsed, lp.height);
		child.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), childHeightMeasureSpec);
	}

	@Override
	protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
		super.onMeasure(widthMeasureSpec, heightMeasureSpec);

		/* with fillViewport a narrower child is stretched to the width of the scroll view */
		if (!fillViewport || MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED || getChildCount() == 0)
			return;
		View child = getChildAt(0);
		MarginLayoutParams lp = (MarginLayoutParams)child.getLayoutParams();
		int widthPadding = getPaddingLeft() + getPaddingRight() + lp.leftMargin + lp.rightMargin;
		int heightPadding = getPaddingTop() + getPaddingBottom() + lp.topMargin + lp.bottomMargin;
		int desiredWidth = getMeasuredWidth() - widthPadding;
		if (child.getMeasuredWidth() < desiredWidth) {
			int childWidthMeasureSpec = MeasureSpec.makeMeasureSpec(desiredWidth, MeasureSpec.EXACTLY);
			int childHeightMeasureSpec = getChildMeasureSpec(heightMeasureSpec, heightPadding, lp.height);
			child.measure(childWidthMeasureSpec, childHeightMeasureSpec);
		}
	}

	@Override
	protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
		super.onLayout(changed, left, top, right, bottom);
		/* the child may have shrunk: stay inside it */
		scrollTo(getScrollX(), getScrollY());
	}

	public boolean isFillViewport() {
		return fillViewport;
	}

	public void setFillViewport(boolean fillViewport) {
		if (this.fillViewport != fillViewport) {
			this.fillViewport = fillViewport;
			requestLayout();
		}
	}

	public boolean fullScroll(int direction) {
		scrollTo(direction == View.FOCUS_RIGHT ? getScrollRange() : 0, getScrollY());
		return true;
	}

	public boolean executeKeyEvent(android.view.KeyEvent event) { return false; }
	public boolean pageScroll(int direction) { return false; }
	public boolean arrowScroll(int direction) { return false; }
	protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect rect) { return 0; }
	protected float getLeftFadingEdgeStrength() { return 0.0f; }
	protected float getRightFadingEdgeStrength() { return 0.0f; }
}
