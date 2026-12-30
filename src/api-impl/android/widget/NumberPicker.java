package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import java.util.Locale;

/* A selector wheel drawn in Java, with the sizes and the behaviour of Android's Material style:
 * drag, fling, and a tap on the value above or below. Unlike Android, a tap on the selected
 * value does not open a text field to type a number. */
public class NumberPicker extends LinearLayout {
	/* Android wraps only when there are at least as many values as rows on the wheel */
	private static final int WHEEL_ROWS = 3;
	private static final int SNAP_DURATION_MS = 300;
	private static final int MAX_FLING_DURATION_MS = 1500;

	private int minValue;
	private int maxValue;
	private int value;
	private boolean wrapPreferred = true;
	private String[] displayedValues;
	private Formatter formatter;
	private OnValueChangeListener onValueChangeListener;
	private OnScrollListener onScrollListener;
	private int scrollState = OnScrollListener.SCROLL_STATE_IDLE;

	private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint dividerPaint = new Paint();
	private int dividerHeight;
	private final int dividersDistance;
	private final int minWidth;
	private final int maxHeight;

	/* how far the selected value is drawn below the centre, in pixels */
	private int wheelOffset;
	private final OverScroller scroller;
	private int lastScrollerY;
	private VelocityTracker velocityTracker;
	private float downY;
	private float lastY;
	private boolean dragging;
	/* the finger stopped a moving wheel: not a tap on a value */
	private boolean stoppedWheel;

	public interface OnValueChangeListener {
		void onValueChange(NumberPicker picker, int oldVal, int newVal);
	}

	public interface OnScrollListener {
		public static final int SCROLL_STATE_IDLE = 0;
		public static final int SCROLL_STATE_TOUCH_SCROLL = 1;
		public static final int SCROLL_STATE_FLING = 2;

		void onScrollStateChange(NumberPicker view, int scrollState);
	}

	public interface Formatter {
		String format(int value);
	}

	public NumberPicker(Context context) {
		this(context, null);
	}

	public NumberPicker(Context context, AttributeSet attrs) {
		this(context, attrs, com.android.internal.R.attr.numberPickerStyle);
	}

	public NumberPicker(Context context, AttributeSet attrs, int defStyleAttr) {
		this(context, attrs, defStyleAttr, 0);
	}

	public NumberPicker(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		super(context, attrs, defStyleAttr, defStyleRes);
		float density = getResources().getDisplayMetrics().density;

		TypedArray a = context.obtainStyledAttributes(attrs, com.android.internal.R.styleable.NumberPicker, defStyleAttr, defStyleRes);
		dividerHeight = a.getDimensionPixelSize(com.android.internal.R.styleable.NumberPicker_selectionDividerHeight, Math.round(2 * density));
		dividersDistance = a.getDimensionPixelSize(com.android.internal.R.styleable.NumberPicker_selectionDividersDistance, Math.round(48 * density));
		minWidth = a.getDimensionPixelSize(com.android.internal.R.styleable.NumberPicker_internalMinWidth, Math.round(64 * density));
		maxHeight = a.getDimensionPixelSize(com.android.internal.R.styleable.NumberPicker_internalMaxHeight, Math.round(180 * density));
		a.recycle();

		textPaint.setTextAlign(Paint.Align.CENTER);
		textPaint.setTextSize(14 * getResources().getDisplayMetrics().scaledDensity); // TextAppearance.Material.NumberPicker
		textPaint.setColor(themeColor(context, com.android.internal.R.attr.textColorPrimary, Color.BLACK));
		/* the style's selectionDivider is a shape in this colour, whose tint ATL does not apply */
		dividerPaint.setColor(themeColor(context, com.android.internal.R.attr.colorControlNormal, Color.GRAY));

		scroller = new OverScroller(context);
	}

	private static int themeColor(Context context, int attr, int fallback) {
		TypedArray a = context.obtainStyledAttributes(new int[] {attr});
		ColorStateList colors = a.getColorStateList(0);
		a.recycle();
		return colors != null ? colors.getDefaultColor() : fallback;
	}

	public int getMinValue() {
		return minValue;
	}

	public void setMinValue(int minValue) {
		if (this.minValue == minValue)
			return;
		if (minValue < 0)
			throw new IllegalArgumentException("minValue must be >= 0");
		this.minValue = minValue;
		if (value < minValue)
			value = minValue;
		requestLayout();
		invalidate();
	}

	public int getMaxValue() {
		return maxValue;
	}

	public void setMaxValue(int maxValue) {
		if (this.maxValue == maxValue)
			return;
		if (maxValue < 0)
			throw new IllegalArgumentException("maxValue must be >= 0");
		this.maxValue = maxValue;
		if (value > maxValue)
			value = maxValue;
		requestLayout();
		invalidate();
	}

	public int getValue() {
		return value;
	}

	/* does not call the listener, as on Android */
	public void setValue(int value) {
		setValueInternal(value, false);
	}

	private void setValueInternal(int newValue, boolean notify) {
		if (newValue == value)
			return;
		if (getWrapSelectorWheel())
			newValue = wrap(newValue);
		else
			newValue = Math.min(Math.max(newValue, minValue), maxValue);
		int oldValue = value;
		value = newValue;
		if (notify && onValueChangeListener != null)
			onValueChangeListener.onValueChange(this, oldValue, newValue);
		invalidate();
	}

	private int wrap(int selector) {
		int count = maxValue - minValue + 1;
		return minValue + (((selector - minValue) % count) + count) % count;
	}

	public String[] getDisplayedValues() {
		return displayedValues;
	}

	public void setDisplayedValues(String[] displayedValues) {
		if (this.displayedValues == displayedValues)
			return;
		this.displayedValues = displayedValues;
		requestLayout();
		invalidate();
	}

	public boolean getWrapSelectorWheel() {
		return wrapPreferred && maxValue - minValue >= WHEEL_ROWS;
	}

	public void setWrapSelectorWheel(boolean wrapSelectorWheel) {
		wrapPreferred = wrapSelectorWheel;
		invalidate();
	}

	public void setFormatter(Formatter formatter) {
		if (this.formatter == formatter)
			return;
		this.formatter = formatter;
		requestLayout();
		invalidate();
	}

	public void setOnValueChangedListener(OnValueChangeListener listener) {
		onValueChangeListener = listener;
	}

	public void setOnScrollListener(OnScrollListener listener) {
		onScrollListener = listener;
	}

	/* for the buttons of Android's old styles, which this picker does not have */
	public void setOnLongPressUpdateInterval(long intervalMillis) {}

	public int getTextColor() {
		return textPaint.getColor();
	}

	public void setTextColor(int color) {
		textPaint.setColor(color);
		invalidate();
	}

	public float getTextSize() {
		return textPaint.getTextSize();
	}

	public void setTextSize(float size) {
		textPaint.setTextSize(size);
		requestLayout();
		invalidate();
	}

	public int getSelectionDividerHeight() {
		return dividerHeight;
	}

	public void setSelectionDividerHeight(int height) {
		dividerHeight = height;
		invalidate();
	}

	private String textFor(int selector) {
		if (displayedValues != null) {
			int index = selector - minValue;
			return index >= 0 && index < displayedValues.length ? displayedValues[index] : "";
		}
		return formatter != null ? formatter.format(selector) : String.format(Locale.getDefault(), "%d", selector);
	}

	private int wantedWidth() {
		int width = 0;
		if (displayedValues != null) {
			for (String text : displayedValues)
				if (text != null)
					width = Math.max(width, textWidth(text));
		} else {
			width = Math.max(textWidth(textFor(minValue)), textWidth(textFor(maxValue)));
		}
		return Math.max(minWidth, width + getPaddingLeft() + getPaddingRight());
	}

	/* Paint.measureText only estimates */
	private int textWidth(String text) {
		Rect bounds = new Rect();
		textPaint.getTextBounds(text, 0, text.length(), bounds);
		return bounds.width();
	}

	@Override
	protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
		setMeasuredDimension(resolveSize(wantedWidth(), widthMeasureSpec), resolveSize(maxHeight, heightMeasureSpec));
	}

	@Override
	protected void onLayout(boolean changed, int l, int t, int r, int b) {}

	private int rowHeight() {
		return Math.max(1, getHeight() / WHEEL_ROWS);
	}

	@Override
	public void onDraw(Canvas canvas) {
		super.onDraw(canvas);
		int width = getWidth();
		int height = getHeight();
		if (width == 0 || height == 0)
			return;
		int row = rowHeight();
		float centreX = (getPaddingLeft() + width - getPaddingRight()) / 2f;
		float centreY = height / 2f;
		Paint.FontMetrics metrics = textPaint.getFontMetrics();
		float baseline = -(metrics.ascent + metrics.descent) / 2;
		boolean wraps = getWrapSelectorWheel();
		int alpha = textPaint.getAlpha();

		canvas.save();
		canvas.clipRect(0, 0, width, height);
		for (int i = -2; i <= 2; i++) {
			int selector = value + i;
			if (wraps)
				selector = wrap(selector);
			else if (selector < minValue || selector > maxValue)
				continue;
			float y = centreY + wheelOffset + i * row;
			/* in place of Android's fading edges */
			float fade = 1 - 0.7f * Math.min(1, Math.abs(y - centreY) / row);
			textPaint.setAlpha(Math.round(alpha * (isEnabled() ? fade : fade * 0.4f)));
			canvas.drawText(textFor(selector), centreX, y + baseline, textPaint);
		}
		canvas.restore();
		textPaint.setAlpha(alpha);

		int top = (height - dividersDistance) / 2 - dividerHeight;
		canvas.drawRect(0, top, width, top + dividerHeight, dividerPaint);
		top += dividersDistance + dividerHeight;
		canvas.drawRect(0, top, width, top + dividerHeight, dividerPaint);
	}

	private void setScrollState(int state) {
		if (scrollState == state)
			return;
		scrollState = state;
		if (onScrollListener != null)
			onScrollListener.onScrollStateChange(this, state);
	}

	/* turns the wheel; the listener hears of each value that passes the centre */
	private void turnWheel(int dy) {
		int row = rowHeight();
		wheelOffset += dy;
		while (Math.abs(wheelOffset) > row / 2) {
			int step = wheelOffset > 0 ? -1 : 1;
			if (!getWrapSelectorWheel() && (value + step < minValue || value + step > maxValue))
				break;
			wheelOffset += step * row;
			setValueInternal(value + step, true);
		}
		if (!getWrapSelectorWheel() && ((value <= minValue && wheelOffset > 0) || (value >= maxValue && wheelOffset < 0)))
			wheelOffset = 0;
		invalidate();
	}

	private final Runnable wheelStep = new Runnable() {
		@Override
		public void run() {
			boolean running = scroller.computeScrollOffset();
			int y = scroller.getCurrY();
			turnWheel(y - lastScrollerY);
			lastScrollerY = y;
			if (running && !scroller.isFinished()) {
				postOnAnimation(this);
			} else {
				/* the end of the wheel, or a changed height, can leave a rest */
				wheelOffset = 0;
				invalidate();
				setScrollState(OnScrollListener.SCROLL_STATE_IDLE);
			}
		}
	};

	/* turns the wheel by about dy pixels, so that a value ends in the centre */
	private void settle(int dy, int duration) {
		int row = rowHeight();
		int distance = Math.round((wheelOffset + dy) / (float)row) * row - wheelOffset;
		lastScrollerY = 0;
		scroller.startScroll(0, 0, 0, distance, duration);
		removeCallbacks(wheelStep);
		postOnAnimation(wheelStep);
	}

	private void stopWheel() {
		scroller.forceFinished(true);
		removeCallbacks(wheelStep);
	}

	@Override
	public boolean onInterceptTouchEvent(MotionEvent event) {
		return true;
	}

	@Override
	public boolean onTouchEvent(MotionEvent event) {
		if (!isEnabled())
			return false;
		ViewConfiguration configuration = ViewConfiguration.get(getContext());
		switch (event.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				stoppedWheel = !scroller.isFinished();
				stopWheel();
				dragging = false;
				downY = lastY = event.getY();
				velocityTracker = VelocityTracker.obtain();
				velocityTracker.addMovement(event);
				/* a list or a bottom sheet around the picker must not take the drag */
				if (getParent() != null)
					getParent().requestDisallowInterceptTouchEvent(true);
				break;
			case MotionEvent.ACTION_MOVE:
				if (velocityTracker == null)
					break;
				velocityTracker.addMovement(event);
				if (!dragging && Math.abs(event.getY() - downY) > configuration.getScaledTouchSlop()) {
					dragging = true;
					setScrollState(OnScrollListener.SCROLL_STATE_TOUCH_SCROLL);
				}
				if (dragging) {
					turnWheel(Math.round(event.getY() - lastY));
					lastY = event.getY();
				}
				break;
			case MotionEvent.ACTION_UP:
				if (velocityTracker == null)
					break;
				velocityTracker.addMovement(event);
				if (dragging) {
					velocityTracker.computeCurrentVelocity(1000, configuration.getScaledMaximumFlingVelocity());
					fling((int)velocityTracker.getYVelocity(), configuration.getScaledMinimumFlingVelocity());
				} else if (stoppedWheel) {
					settle(0, SNAP_DURATION_MS);
				} else {
					int row = (int)Math.floor((event.getY() - (getHeight() - rowHeight()) / 2f) / rowHeight());
					if (row != 0)
						settle(row < 0 ? rowHeight() : -rowHeight(), SNAP_DURATION_MS);
					else
						performClick();
				}
				endTouch();
				break;
			case MotionEvent.ACTION_CANCEL:
				settle(0, SNAP_DURATION_MS);
				endTouch();
				break;
		}
		return true;
	}

	private void endTouch() {
		dragging = false;
		if (velocityTracker != null) {
			velocityTracker.recycle();
			velocityTracker = null;
		}
	}

	private void fling(int velocity, int minimumVelocity) {
		if (Math.abs(velocity) <= minimumVelocity) {
			settle(0, SNAP_DURATION_MS);
			return;
		}
		setScrollState(OnScrollListener.SCROLL_STATE_FLING);
		/* the finger's speed falls evenly to zero in the time of the animation */
		int duration = Math.min(MAX_FLING_DURATION_MS, SNAP_DURATION_MS + Math.abs(velocity) / 5);
		settle(Math.round(velocity * (duration / 1000f) / 4), duration);
	}

	@Override
	protected void onDetachedFromWindow() {
		super.onDetachedFromWindow();
		stopWheel();
		wheelOffset = 0;
	}
}
