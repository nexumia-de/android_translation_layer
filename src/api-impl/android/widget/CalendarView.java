package android.widget;

/* ATL: no picker yet, an empty layout; the listener types let app classes load */
public class CalendarView extends FrameLayout {
	public CalendarView(android.content.Context context) {
		super(context);
	}

	public CalendarView(android.content.Context context, android.util.AttributeSet attrs) {
		super(context, attrs);
	}

	public interface OnDateChangeListener {
		void onSelectedDayChange(CalendarView view, int year, int month, int dayOfMonth);
	}
}
