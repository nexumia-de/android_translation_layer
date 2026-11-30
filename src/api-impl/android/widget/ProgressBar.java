package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

public class ProgressBar extends View {

	protected int max = 100;
	protected int progress = 0;
	private boolean indeterminate = false;
	private boolean draws_itself = false;
	private Drawable indeterminateDrawable;
	private Drawable progressDrawable = new Drawable();

	public ProgressBar(Context context, AttributeSet attrs, int defStyle) {
		super(context, attrs, defStyle);
		haveCustomMeasure = false;
		TypedArray a = context.obtainStyledAttributes(attrs, com.android.internal.R.styleable.ProgressBar, defStyle, 0);
		setIndeterminateDrawable(a.getDrawable(com.android.internal.R.styleable.ProgressBar_indeterminateDrawable));
		Drawable progressDrawable = a.getDrawable(com.android.internal.R.styleable.ProgressBar_progressDrawable);
		if (progressDrawable != null)
			setProgressDrawable(progressDrawable);
		indeterminate = a.getBoolean(com.android.internal.R.styleable.ProgressBar_indeterminate, false)
		             || a.getBoolean(com.android.internal.R.styleable.ProgressBar_indeterminateOnly, false);
		native_setIndeterminate(indeterminate);
		/* a subclass that draws itself (Material's progress indicators, CoMaps' route progress)
		 * drew under GTK's progress bar or spinner */
		if (drawsItself()) {
			draws_itself = true;
			native_hideGtk(widget);
		}
		/* FIXME hack: NewPipe expects this to not be null, but for some reason it is */
		if (indeterminateDrawable == null)
			indeterminateDrawable = new Drawable() {
				@Override
				public void draw(Canvas canvas) {
					// TODO Auto-generated method stub
					throw new UnsupportedOperationException("Unimplemented method 'draw'");
				}
			};
		a.recycle();
	}

	public ProgressBar(Context context, AttributeSet attrs) {
		this(context, attrs, 0);
	}

	public ProgressBar(Context context) {
		this(context, null, 0);
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);
	protected native void native_setProgress(long widget, float fraction);

	public boolean isIndeterminate() {
		return indeterminate;
	}

	public void setIndeterminate(boolean indeterminate) {
		native_setIndeterminate(indeterminate);
		this.indeterminate = indeterminate;
	}

	private boolean drawsItself() {
		for (Class<?> c = getClass(); c != ProgressBar.class; c = c.getSuperclass()) {
			try {
				c.getDeclaredMethod("onDraw", Canvas.class);
				return true;
			} catch (NoSuchMethodException e) {
			}
		}
		return false;
	}
	private native void native_hideGtk(long widget);

	/* as ProgressBar.onMeasure in AOSP for a subclass that draws itself: the drawable's size */
	@Override
	protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
		if (!draws_itself) {
			super.onMeasure(widthMeasureSpec, heightMeasureSpec);
			return;
		}
		Drawable d = indeterminate ? indeterminateDrawable : progressDrawable;
		int dw = 0;
		int dh = 0;
		if (d != null) {
			dw = Math.max(0, d.getIntrinsicWidth());
			dh = Math.max(0, d.getIntrinsicHeight());
		}
		dw = Math.max(dw, getSuggestedMinimumWidth()) + getPaddingLeft() + getPaddingRight();
		dh = Math.max(dh, getSuggestedMinimumHeight()) + getPaddingTop() + getPaddingBottom();
		setMeasuredDimension(resolveSizeAndState(dw, widthMeasureSpec, 0), resolveSizeAndState(dh, heightMeasureSpec, 0));
		android.util.Log.w("ATLDBG", getClass().getName() + " measure " + getMeasuredWidth() + "x" + getMeasuredHeight() + " d=" + d + " ind=" + indeterminate + " minH=" + getSuggestedMinimumHeight());
	}

	@Override
	protected void onLayout(boolean changed, int l, int t, int r, int b) {
		super.onLayout(changed, l, t, r, b);
		if (draws_itself)
			android.util.Log.w("ATLDBG", getClass().getName() + " layout " + l + "," + t + "," + r + "," + b + " vis=" + getVisibility());
	}

	public Drawable getProgressDrawable() {
		return progressDrawable;
	}

	public Drawable getIndeterminateDrawable() {
		return indeterminateDrawable;
	}

	public void setMax(int max) {
		this.max = max;
		native_setProgress(widget, progress / (float)max);
	}

	public int getMax() {
		return max;
	}

	public void setProgress(int progress) {
		if (progress > max)
			progress = max;
		else if (progress < 0)
			progress = 0;
		this.progress = progress;
		native_setProgress(widget, progress / (float)max);
	}

	public void setProgress(int progress, boolean animate) {
		setProgress(progress);
	}

	public void setSecondaryProgress(int secondaryProgress) {}

	public int getProgress() {
		return progress;
	}

	public void setIndeterminateDrawable(Drawable indeterminateDrawable) {
		this.indeterminateDrawable = indeterminateDrawable;
	}

	public void setProgressDrawable(Drawable progressDrawable) {
		this.progressDrawable = progressDrawable;
	}

	public native void native_setIndeterminate(boolean indeterminate);

	public void incrementProgressBy(int diff) {
		setProgress(progress + diff);
	}

	public int getSecondaryProgress() {
		return 0;
	}

	public void setIndeterminateTintList(ColorStateList tint) {}

	public void setIndeterminateTintMode(PorterDuff.Mode tintMode) {}

	public void setProgressTintList(ColorStateList tint) {}
}
