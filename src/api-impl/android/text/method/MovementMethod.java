package android.text.method;

import android.text.Spannable;
import android.view.MotionEvent;
import android.widget.TextView;

public interface MovementMethod {
	default boolean onTouchEvent(TextView widget, Spannable text, MotionEvent event) {
		return false;
	}

	default boolean canSelectArbitrarily() {
		return false;
	}
}
