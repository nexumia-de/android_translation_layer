package android.widget;

import android.content.Context;
import android.content.res.TypedArray;
import android.atl.annotation.Export;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;

public class ScrollView extends FrameLayout {
	private boolean fillViewport;

	public ScrollView(Context context, AttributeSet attrs) {
		this(context, attrs, 0, 0);
	}

	public ScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
		this(context, attrs, defStyleAttr, 0);
	}

	public ScrollView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		super(context, attrs, defStyleAttr, defStyleRes);
		TypedArray a = context.obtainStyledAttributes(attrs, com.android.internal.R.styleable.ScrollView, defStyleAttr, defStyleRes);
		fillViewport = a.getBoolean(com.android.internal.R.styleable.ScrollView_fillViewport, false);
		a.recycle();
		initScrollView();
	}

	public ScrollView(Context context) {
		super(context);
		initScrollView();
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);
	@Override
	protected native void native_addView(long widget, long child, int index, ViewGroup.LayoutParams params);
	@Override
	protected native void native_removeView(long widget, long child);

	/* Touch scrolling as in Android's ScrollView: the children get the touch until
	 * it moves vertically beyond the touch slop, then the scroll view takes it
	 * (apps such as React Native read onInterceptTouchEvent's result that way).
	 * The position lives in View's scrollX/scrollY and is mirrored to the
	 * GtkScrolledWindow, which still scrolls itself for wheel and touchpad. */
	private int touchSlop;
	private int minimumVelocity;
	private int maximumVelocity;
	private boolean beingDragged;
	private float lastMotionY;
	private int activePointerId = -1;
	private VelocityTracker velocityTracker;
	private OverScroller flingScroller;

	private void initScrollView() {
		ViewConfiguration configuration = ViewConfiguration.get(getContext());
		touchSlop = configuration.getScaledTouchSlop();
		minimumVelocity = configuration.getScaledMinimumFlingVelocity();
		maximumVelocity = configuration.getScaledMaximumFlingVelocity();
		flingScroller = new OverScroller(getContext());
	}

	private native void native_scrollTo(long widget, int x, int y);

	/* the GtkScrolledWindow moved by itself (wheel, touchpad, keyboard) */
	@Export
	final void onGtkScrollChanged(int x, int y) {
		int oldX = getScrollX();
		int oldY = getScrollY();
		if (x == oldX && y == oldY)
			return;
		super.scrollTo(x, y);
		onScrollChanged(x, y, oldX, oldY);
	}

	private int getScrollRange() {
		if (getChildCount() == 0)
			return 0;
		return Math.max(0, getChildAt(0).getHeight() - (getHeight() - getPaddingBottom() - getPaddingTop()));
	}

	private int getScrollRangeX() {
		if (getChildCount() == 0)
			return 0;
		return Math.max(0, getChildAt(0).getWidth() - (getWidth() - getPaddingLeft() - getPaddingRight()));
	}

	@Override
	public void scrollTo(int x, int y) {
		if (getChildCount() > 0) {
			x = Math.max(0, Math.min(x, getScrollRangeX()));
			y = Math.max(0, Math.min(y, getScrollRange()));
		}
		int oldX = getScrollX();
		int oldY = getScrollY();
		if (x == oldX && y == oldY)
			return;
		super.scrollTo(x, y);
		native_scrollTo(widget, x, y);
		onScrollChanged(x, y, oldX, oldY);
	}

	private boolean inChild(int x, int y) {
		if (getChildCount() == 0)
			return false;
		int scrollY = getScrollY();
		View child = getChildAt(0);
		return !(y < child.getTop() - scrollY || y >= child.getBottom() - scrollY || x < child.getLeft() || x >= child.getRight());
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
			lastMotionY = event.getY(newPointerIndex);
			activePointerId = event.getPointerId(newPointerIndex);
			if (velocityTracker != null)
				velocityTracker.clear();
		}
	}

	@Override
	public boolean onInterceptTouchEvent(MotionEvent event) {
		int action = event.getActionMasked();
		if (action == MotionEvent.ACTION_MOVE && beingDragged)
			return true;
		if (super.onInterceptTouchEvent(event))
			return true;
		if (getScrollY() == 0 && getScrollRange() == 0)
			return false;
		switch (action) {
			case MotionEvent.ACTION_MOVE: {
				if (activePointerId == -1)
					break;
				int pointerIndex = event.findPointerIndex(activePointerId);
				if (pointerIndex == -1)
					break;
				float y = event.getY(pointerIndex);
				if (Math.abs(y - lastMotionY) > touchSlop) {
					startDrag();
					lastMotionY = y;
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
				lastMotionY = event.getY();
				activePointerId = event.getPointerId(0);
				initOrResetVelocityTracker();
				velocityTracker.addMovement(event);
				/* a touch during a fling catches the content, as on Android */
				beingDragged = !flingScroller.isFinished();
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
				if (!flingScroller.isFinished()) {
					flingScroller.abortAnimation();
					startDrag();
				}
				lastMotionY = event.getY();
				activePointerId = event.getPointerId(0);
				break;
			case MotionEvent.ACTION_MOVE: {
				int pointerIndex = event.findPointerIndex(activePointerId);
				if (pointerIndex == -1)
					break;
				float y = event.getY(pointerIndex);
				float deltaY = lastMotionY - y;
				if (!beingDragged && Math.abs(deltaY) > touchSlop) {
					startDrag();
					deltaY += deltaY > 0 ? -touchSlop : touchSlop;
				}
				if (beingDragged) {
					lastMotionY = y;
					scrollTo(getScrollX(), getScrollY() + Math.round(deltaY));
				}
				break;
			}
			case MotionEvent.ACTION_UP:
				if (beingDragged) {
					velocityTracker.addMovement(event);
					velocityTracker.computeCurrentVelocity(1000, maximumVelocity);
					int initialVelocity = (int)velocityTracker.getYVelocity(activePointerId);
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
				lastMotionY = event.getY(index);
				activePointerId = event.getPointerId(index);
				break;
			}
			case MotionEvent.ACTION_POINTER_UP:
				onSecondaryPointerUp(event);
				int index = event.findPointerIndex(activePointerId);
				if (index != -1)
					lastMotionY = event.getY(index);
				break;
		}
		if (velocityTracker != null)
			velocityTracker.addMovement(event);
		return true;
	}

	private final Runnable flingStep = new Runnable() {
		@Override
		public void run() {
			if (!flingScroller.computeScrollOffset())
				return;
			scrollTo(flingScroller.getCurrX(), flingScroller.getCurrY());
			if (!flingScroller.isFinished())
				postOnAnimation(this);
		}
	};

	/**
	 * Fling the scroll view; positive numbers scroll down.
	 */
	public void fling(int velocityY) {
		if (getChildCount() == 0)
			return;
		flingScroller.fling(getScrollX(), getScrollY(), 0, velocityY, 0, 0, 0, getScrollRange());
		postOnAnimation(flingStep);
	}

	/**
	 * Like scrollBy, but scroll smoothly instead of immediately.
	 */
	public final void smoothScrollBy(int dx, int dy) {
		if (getChildCount() == 0)
			return;
		int scrollY = getScrollY();
		dy = Math.max(0, Math.min(scrollY + dy, getScrollRange())) - scrollY;
		flingScroller.startScroll(getScrollX(), scrollY, 0, dy);
		postOnAnimation(flingStep);
	}

	/**
	 * Like scrollTo, but scroll smoothly instead of immediately.
	 */
	public final void smoothScrollTo(int x, int y) {
		smoothScrollBy(x - getScrollX(), y - getScrollY());
	}

	@Override
	protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
		int width = 0;
		int height = 0;
		if (getChildCount() > 0) {
			View child = getChildAt(0);
			ViewGroup.LayoutParams lp = child.getLayoutParams();
			/* AOSP (measureChildWithMargins): the child's width is what the padding and its
			 * margins leave. With the full width, ING's log-in form (a padded ScrollView)
			 * was wider than the window and cut at the right edge. */
			int widthUsed = getPaddingLeft() + getPaddingRight();
			int heightUsed = getPaddingTop() + getPaddingBottom();
			if (lp instanceof ViewGroup.MarginLayoutParams) {
				ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams)lp;
				widthUsed += mlp.leftMargin + mlp.rightMargin;
				heightUsed += mlp.topMargin + mlp.bottomMargin;
			}
			int childWidthMeasureSpec = getChildMeasureSpec(widthMeasureSpec, widthUsed, lp.width);
			/* AOSP: the child's height is unbounded, whatever its layout params say */
			int childHeightMeasureSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
			child.measure(childWidthMeasureSpec, childHeightMeasureSpec);
			width = child.getMeasuredWidth() + widthUsed;
			height = child.getMeasuredHeight() + heightUsed;
		}
		setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(height, heightMeasureSpec));

		// like Android: with fillViewport a shorter child is stretched to the height of the scroll view
		if (!fillViewport || MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED || getChildCount() == 0)
			return;
		View child = getChildAt(0);
		ViewGroup.LayoutParams lp = child.getLayoutParams();
		int widthPadding = getPaddingLeft() + getPaddingRight();
		int heightPadding = getPaddingTop() + getPaddingBottom();
		if (lp instanceof ViewGroup.MarginLayoutParams) { // API 23 and later
			ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams)lp;
			widthPadding += mlp.leftMargin + mlp.rightMargin;
			heightPadding += mlp.topMargin + mlp.bottomMargin;
		}
		int desiredHeight = getMeasuredHeight() - heightPadding;
		if (child.getMeasuredHeight() < desiredHeight) {
			int childWidthMeasureSpec = getChildMeasureSpec(widthMeasureSpec, widthPadding, lp.width);
			int childHeightMeasureSpec = MeasureSpec.makeMeasureSpec(desiredHeight, MeasureSpec.EXACTLY);
			child.measure(childWidthMeasureSpec, childHeightMeasureSpec);
		}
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
		return true;
	}

	public boolean executeKeyEvent(android.view.KeyEvent event) { return false; }
	public boolean pageScroll(int direction) { return false; }
	public boolean arrowScroll(int direction) { return false; }
	protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect rect) { return 0; }
}
