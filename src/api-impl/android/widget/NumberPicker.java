package android.widget;

/* ATL: no picker yet, an empty layout; the listener types let app classes load */
public class NumberPicker extends LinearLayout {
	public NumberPicker(android.content.Context context) {
		super(context);
	}

	public NumberPicker(android.content.Context context, android.util.AttributeSet attrs) {
		super(context, attrs);
	}

	public interface OnValueChangeListener {
		void onValueChange(NumberPicker picker, int oldVal, int newVal);
	}

	public interface OnScrollListener {
		public static final int SCROLL_STATE_IDLE = 0;
		public static final int SCROLL_STATE_TOUCH_SCROLL = 1;
		public static final int SCROLL_STATE_FLING = 2;

		void onScrollStateChange(NumberPicker view, int scrollState);
	}
}
