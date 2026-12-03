package android.view;

import android.graphics.Rect;
import android.graphics.Region;
import android.util.ArrayMap;
import android.view.accessibility.AccessibilityNodeInfo;

/* AOSP's: touches in the bounds (plus the touch slop) go to the delegate view */
public class TouchDelegate {
	public static final int ABOVE = 1;
	public static final int BELOW = 2;
	public static final int TO_LEFT = 4;
	public static final int TO_RIGHT = 8;

	private final View mDelegateView;
	private final Rect mBounds;
	private final Rect mSlopBounds;
	private boolean mDelegateTargeted;

	public TouchDelegate(Rect bounds, View delegateView) {
		mBounds = bounds;
		mSlopBounds = new Rect(bounds);
		int slop = ViewConfiguration.get(delegateView.getContext()).getScaledTouchSlop();
		mSlopBounds.inset(-slop, -slop);
		mDelegateView = delegateView;
	}

	public boolean onTouchEvent(MotionEvent event) {
		int x = (int)event.getX();
		int y = (int)event.getY();
		boolean sendToDelegate = false;
		boolean hit = true;
		switch (event.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				mDelegateTargeted = mBounds.contains(x, y);
				sendToDelegate = mDelegateTargeted;
				break;
			case MotionEvent.ACTION_POINTER_DOWN:
			case MotionEvent.ACTION_POINTER_UP:
			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_MOVE:
				sendToDelegate = mDelegateTargeted;
				if (sendToDelegate && !mSlopBounds.contains(x, y))
					hit = false;
				break;
			case MotionEvent.ACTION_CANCEL:
				sendToDelegate = mDelegateTargeted;
				mDelegateTargeted = false;
				break;
		}
		if (!sendToDelegate)
			return false;
		if (hit) {
			event.setLocation(mDelegateView.getWidth() / 2, mDelegateView.getHeight() / 2);
		} else {
			int slop = mSlopBounds.left - mBounds.left;
			event.setLocation(-(slop * 2), -(slop * 2));
		}
		return mDelegateView.dispatchTouchEvent(event);
	}

	public boolean onTouchExplorationHoverEvent(MotionEvent event) {
		return false;
	}

	public AccessibilityNodeInfo.TouchDelegateInfo getTouchDelegateInfo() {
		ArrayMap<Region, View> targetMap = new ArrayMap<>(1);
		targetMap.put(new Region(mBounds), mDelegateView);
		return new AccessibilityNodeInfo.TouchDelegateInfo(targetMap);
	}
}
