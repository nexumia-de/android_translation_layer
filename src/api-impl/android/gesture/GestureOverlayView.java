package android.gesture;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import com.android.internal.R;
import java.util.ArrayList;

/**
 * Container that reports touch strokes to OnGestureListener/OnGesturingListener, like
 * Android's GestureOverlayView. Simplified: no stroke drawing, no gesture recognition
 * (OnGesturePerformedListener is never called), children always get the touch events.
 */
public class GestureOverlayView extends FrameLayout {
	public static final int GESTURE_STROKE_TYPE_SINGLE = 0;
	public static final int GESTURE_STROKE_TYPE_MULTIPLE = 1;
	public static final int ORIENTATION_HORIZONTAL = 0;
	public static final int ORIENTATION_VERTICAL = 1;

	private final ArrayList<OnGestureListener> gestureListeners = new ArrayList<>();
	private final ArrayList<OnGesturePerformedListener> performedListeners = new ArrayList<>();
	private final ArrayList<OnGesturingListener> gesturingListeners = new ArrayList<>();

	private int strokeType = GESTURE_STROKE_TYPE_SINGLE;
	private int orientation = ORIENTATION_VERTICAL;
	private float strokeLengthThreshold = 50.0f;
	private boolean interceptEvents = true;
	private boolean gestureVisible = true;
	private boolean gesturing;
	private float lastX, lastY, totalLength;

	public GestureOverlayView(Context context) {
		this(context, null);
	}

	public GestureOverlayView(Context context, AttributeSet attrs) {
		this(context, attrs, R.attr.gestureOverlayViewStyle);
	}

	public GestureOverlayView(Context context, AttributeSet attrs, int defStyleAttr) {
		this(context, attrs, defStyleAttr, 0);
	}

	public GestureOverlayView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		super(context, attrs, defStyleAttr, defStyleRes);
		if (attrs != null) {
			TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.GestureOverlayView, defStyleAttr, defStyleRes);
			strokeType = a.getInt(R.styleable.GestureOverlayView_gestureStrokeType, strokeType);
			orientation = a.getInt(R.styleable.GestureOverlayView_orientation, orientation);
			strokeLengthThreshold = a.getFloat(R.styleable.GestureOverlayView_gestureStrokeLengthThreshold, strokeLengthThreshold);
			interceptEvents = a.getBoolean(R.styleable.GestureOverlayView_eventsInterceptionEnabled, interceptEvents);
			a.recycle();
		}
	}

	public void setGestureStrokeType(int type) { strokeType = type; }
	public int getGestureStrokeType() { return strokeType; }
	public void setOrientation(int orientation) { this.orientation = orientation; }
	public int getOrientation() { return orientation; }
	public void setGestureStrokeLengthThreshold(float threshold) { strokeLengthThreshold = threshold; }
	public float getGestureStrokeLengthThreshold() { return strokeLengthThreshold; }
	public void setEventsInterceptionEnabled(boolean enabled) { interceptEvents = enabled; }
	public boolean isEventsInterceptionEnabled() { return interceptEvents; }
	public void setGestureVisible(boolean visible) { gestureVisible = visible; }
	public boolean isGestureVisible() { return gestureVisible; }
	public boolean isGesturing() { return gesturing; }
	public void setGestureColor(int color) {}
	public void setUncertainGestureColor(int color) {}
	public void setFadeEnabled(boolean enabled) {}
	public void setFadeOffset(long offset) {}
	public void clear(boolean animated) {}
	public void cancelClearAnimation() {}

	public void addOnGestureListener(OnGestureListener listener) { gestureListeners.add(listener); }
	public void removeOnGestureListener(OnGestureListener listener) { gestureListeners.remove(listener); }
	public void removeAllOnGestureListeners() { gestureListeners.clear(); }
	public void addOnGesturePerformedListener(OnGesturePerformedListener listener) { performedListeners.add(listener); }
	public void removeOnGesturePerformedListener(OnGesturePerformedListener listener) { performedListeners.remove(listener); }
	public void removeAllOnGesturePerformedListeners() { performedListeners.clear(); }
	public void addOnGesturingListener(OnGesturingListener listener) { gesturingListeners.add(listener); }
	public void removeOnGesturingListener(OnGesturingListener listener) { gesturingListeners.remove(listener); }
	public void removeAllOnGesturingListeners() { gesturingListeners.clear(); }

	@Override
	public boolean dispatchTouchEvent(MotionEvent event) {
		if (!isEnabled())
			return super.dispatchTouchEvent(event);
		processEvent(event);
		super.dispatchTouchEvent(event);
		return true;
	}

	private void processEvent(MotionEvent event) {
		int action = event.getActionMasked();
		if (action == MotionEvent.ACTION_DOWN) {
			lastX = event.getX();
			lastY = event.getY();
			totalLength = 0;
			gesturing = false;
			for (OnGestureListener l : gestureListeners.toArray(new OnGestureListener[0]))
				l.onGestureStarted(this, event);
		} else if (action == MotionEvent.ACTION_MOVE) {
			totalLength += (float)Math.hypot(event.getX() - lastX, event.getY() - lastY);
			lastX = event.getX();
			lastY = event.getY();
			if (!gesturing && totalLength > strokeLengthThreshold) {
				gesturing = true;
				for (OnGesturingListener l : gesturingListeners.toArray(new OnGesturingListener[0]))
					l.onGesturingStarted(this);
			}
			for (OnGestureListener l : gestureListeners.toArray(new OnGestureListener[0]))
				l.onGesture(this, event);
		} else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
			for (OnGestureListener l : gestureListeners.toArray(new OnGestureListener[0])) {
				if (action == MotionEvent.ACTION_CANCEL)
					l.onGestureCancelled(this, event);
				else
					l.onGestureEnded(this, event);
			}
			if (gesturing) {
				gesturing = false;
				for (OnGesturingListener l : gesturingListeners.toArray(new OnGesturingListener[0]))
					l.onGesturingEnded(this);
			}
		}
	}

	public interface OnGestureListener {
		void onGestureStarted(GestureOverlayView overlay, MotionEvent event);
		void onGesture(GestureOverlayView overlay, MotionEvent event);
		void onGestureEnded(GestureOverlayView overlay, MotionEvent event);
		void onGestureCancelled(GestureOverlayView overlay, MotionEvent event);
	}

	public interface OnGesturePerformedListener {
	}

	public interface OnGesturingListener {
		void onGesturingStarted(GestureOverlayView overlay);
		void onGesturingEnded(GestureOverlayView overlay);
	}
}
