package android.widget;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;

public class Button extends TextView {

	private Drawable compoundDrawableLeft;

	public Button(Context context) {
		this(context, null);
	}

	public Button(Context context, AttributeSet attributeSet) {
		this(context, attributeSet, 0);
	}

	public Button(Context context, AttributeSet attrs, int defStyleAttr) {
		this(context, attrs, defStyleAttr, 0);
	}

	public Button(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		super(context, attrs, defStyleAttr, defStyleRes);

		TypedArray a = context.obtainStyledAttributes(attrs, com.android.internal.R.styleable.TextView, 0, 0);
		if (a.hasValue(com.android.internal.R.styleable.TextView_text)) {
			setText(a.getText(com.android.internal.R.styleable.TextView_text));
		}

		if (getBackground() != null) {
			native_addClass(widget, "ATL-no-border");
		}
		a.recycle();
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);
	public native void native_setText(long widget, String text);
	@Override
	protected native void nativeSetOnClickListener(long widget);
	protected native void native_setCompoundDrawables(long widget, Drawable drawable);

	@Override
	public boolean onTouchEvent(MotionEvent event) {
		/* the GtkButton would not get the event: do the click in Java */
		boolean covered = isCoveredForGtk(event.getX(), event.getY());
		boolean r = covered ? super.onTouchEvent(event) : native_gtkEventPropagation();
		System.err.println("ATLDBG Button.onTouchEvent " + getText() + " action=" + event.getAction() + " covered=" + covered + " ret=" + r + " clickable=" + isClickable() + " enabled=" + isEnabled());
		return r;
	}

	@Override
	public void setText(CharSequence text) {
		native_setText(widget, String.valueOf(text));
	}

	@Override
	public native CharSequence getText();

	@Override
	public native void setTextSize(float size);

	@Override
	public void setHint(CharSequence s) {}

	@Override
	public native void setCompoundDrawablePadding(int pad);

	@Override
	public void setBackgroundDrawable(Drawable background) {
		super.setBackgroundDrawable(background);
		if (background != null)
			native_addClass(widget, "ATL-no-border");
	}

	@Override
	public void setCompoundDrawables(Drawable left, Drawable top, Drawable right, Drawable bottom) {
		compoundDrawableLeft = left;
		native_setCompoundDrawables(widget, left);
		rememberCompoundDrawables(left, top, right, bottom);
	}
}
