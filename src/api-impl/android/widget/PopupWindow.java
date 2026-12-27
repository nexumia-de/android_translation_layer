package android.widget;

import android.atl.annotation.Export;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Gravity;
import android.view.View;

public class PopupWindow {

	int input_method_mode = 0;

	public PopupWindow(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		popover = native_constructor();
		/* as AOSP: androidx leaves android:overlapAnchor to the platform from API 23 */
		android.content.res.TypedArray a = context.obtainStyledAttributes(attrs, com.android.internal.R.styleable.PopupWindow, defStyleAttr, defStyleRes);
		overlapAnchor = a.getBoolean(com.android.internal.R.styleable.PopupWindow_overlapAnchor, false);
		a.recycle();
	}

	public PopupWindow(Context context) {
		this(context, null, 0, 0);
	}

	public PopupWindow() {
		popover = native_constructor();
	}

	public PopupWindow(View contentView, int width, int height, boolean focusable) {
		popover = native_constructor();
		setContentView(contentView);
		setWidth(width);
		setHeight(height);
		setFocusable(focusable);
	}

	public PopupWindow(View contentView, int width, int height) {
		this(contentView, width, height, true);
	}

	private View contentView;
	private Drawable background;
	private long popover; // native pointer to GtkPopover
	private boolean focusable;
	private boolean touchModal;
	private OnDismissListener onDismissListener;

	public interface OnDismissListener {
		@Export
		public void onDismiss();
	}

	public void setBackgroundDrawable(Drawable background) {
		this.background = background;
		/* FIXME: use a decorview? */
		if (contentView != null) {
			contentView.setBackgroundDrawable(background);
		}
	}

	public void setInputMethodMode(int mode) {
		input_method_mode = mode;
	}

	public int getInputMethodMode() {
		return input_method_mode;
	}

	public boolean isShowing() {
		return native_isShowing(popover);
	}

	public boolean isFocusable() {
		return focusable;
	}

	public void update() {}

	public void setFocusable(boolean focusable) {
		this.focusable = focusable;
		setTouchModal(focusable || touchModal);
	}

	public Drawable getBackground() {
		return background;
	}

	public void setContentView(View view) {
		contentView = view;
		if (contentView != null) {
			contentView.setBackground(getBackground());
			contentView.native_registerTouchEventPropagation(contentView.widget);
		}
		native_setContentView(popover, view == null ? 0 : view.widget);
	}

	public int getMaxAvailableHeight(View anchor, int yOffset) {
		return getMaxAvailableHeight(anchor, yOffset, false);
	}

	/* as AOSP: the larger of the space below and above the anchor, without the background's padding */
	public int getMaxAvailableHeight(View anchor, int yOffset, boolean ignoreKeyboard) {
		Rect displayFrame = new Rect();
		anchor.getWindowVisibleDisplayFrame(displayFrame);
		int[] anchorPos = new int[2];
		anchor.getLocationOnScreen(anchorPos);
		int distanceToBottom = displayFrame.bottom - (anchorPos[1] + anchor.getHeight()) - yOffset;
		int distanceToTop = anchorPos[1] - displayFrame.top + yOffset;
		int height = Math.max(distanceToBottom, distanceToTop);
		if (background != null) {
			Rect padding = new Rect();
			background.getPadding(padding);
			height -= padding.top + padding.bottom;
		}
		return height;
	}

	public void setOutsideTouchable(boolean touchable) {
		native_setOutsideTouchable(popover, touchable);
	}

	public void setTouchInterceptor(View.OnTouchListener listener) {}

	private boolean overlapAnchor;
	private int gravity = Gravity.NO_GRAVITY;

	/* setOverlapAnchor: the popup starts at the anchor's top instead of below it */
	private int anchoredY(View anchor, int yoff) {
		return overlapAnchor ? yoff - anchor.getHeight() : yoff;
	}

	public void showAsDropDown(View anchor, int xoff, int yoff, int gravity) {
		this.gravity = gravity;
		native_showAsDropDown(popover, anchor.widget, xoff, anchoredY(anchor, yoff), gravity);
	}

	public View getContentView() {
		return contentView;
	}

	public void setTouchable(boolean touchable) {
		native_setTouchable(popover, touchable);
	}

	public void showAsDropDown(View anchor, int xoff, int yoff) {
		if (!anchor.isAttachedToWindow()) {
			Log.e("PopupWindow", "anchor is not attached to window");
			return;
		}
		gravity = Gravity.NO_GRAVITY;
		native_showAsDropDown(popover, anchor.widget, xoff, anchoredY(anchor, yoff), Gravity.NO_GRAVITY);
	}

	public void showAsDropDown(View anchor) {
		showAsDropDown(anchor, 0, 0);
	}

	public void showAtLocation(View parent, int gravity, int x, int y) {
		native_showAsDropDown(popover, parent.widget, x, y, -1);
	}

	public void dismiss() {
		native_dismiss(popover);
	}

	public void setAnimationStyle(int animationStyle) {}

	public void setTouchModal(boolean touchModal) {
		this.touchModal = touchModal;
		native_setTouchModal(popover, focusable || touchModal);
	}

	public void setElevation(float elevation) {}

	public void update(View anchor, int xoff, int yoff, int width, int height) {
		native_update(popover, anchor.widget, xoff, anchoredY(anchor, yoff), width, height, gravity);
	}

	public void setWindowLayoutType(int type) {}

	public void setIsClippedToScreen(boolean isClippedToScreen) {}

	public void setEpicenterBounds(Rect bounds) {}

	public void setClippingEnabled(boolean enabled) {}

	/* TODO: handle LayoutParams.WRAP_CONTENT and LayoutParams.MATCH_PARENT */
	public void setWidth(int width) {
		if (width < 0)
			return;

		native_setWidth(popover, width);
	}

	public void setHeight(int height) {
		if (height < 0)
			return;

		native_setHeight(popover, height);
	}

	public int getWidth() {
		return native_getWidth(popover);
	}

	public int getHeight() {
		return native_getHeight(popover);
	}

	public void update(int x, int y, int width, int height) {}

	public void setWindowLayoutMode(int widthSpec, int heightSpec) {}

	public boolean isTouchable() {
		return native_isTouchable(popover);
	}

	public void setOverlapAnchor(boolean overlap) {
		overlapAnchor = overlap;
	}

	public boolean getOverlapAnchor() {
		return overlapAnchor;
	}

	public void setSoftInputMode(int mode) {}

	public void setOnDismissListener(OnDismissListener listener) {
		onDismissListener = listener;
	}

	@Export
	private void performDismiss() {
		if (onDismissListener != null)
			onDismissListener.onDismiss();
	}

	@Override
	protected void finalize() throws Throwable {
		try {
			native_destructor(popover);
		} finally {
			super.finalize();
		}
	}

	protected native long native_constructor();
	protected native void native_setContentView(long widget, long contentView);
	protected native void native_showAsDropDown(long widget, long anchor, int xoff, int yoff, int gravity);
	protected native boolean native_isShowing(long widget);
	protected native void native_setTouchable(long widget, boolean touchable);
	protected native void native_setTouchModal(long widget, boolean touchable);
	protected native void native_setOutsideTouchable(long widget, boolean touchable);
	protected native void native_dismiss(long widget);
	protected native void native_update(long widget, long anchor, int xoff, int yoff, int width, int height, int gravity);
	public native void native_setWidth(long widget, int width);
	public native void native_setHeight(long widget, int height);
	public native int native_getWidth(long widget);
	public native int native_getHeight(long widget);
	public native boolean native_isTouchable(long widget);
	protected native void native_destructor(long widget);
}
