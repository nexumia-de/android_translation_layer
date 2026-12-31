package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

public class ProgressBar extends View {

	protected int max = 100;
	protected int progress = 0;
	private boolean indeterminate = false;
	private boolean draws_itself = false;
	private Drawable indeterminateDrawable;
	private Drawable progressDrawable = new Drawable();
	/* the stand-in for a missing indeterminate drawable, which is never drawn */
	private Drawable placeholderDrawable;
	/* the indeterminate drawable is drawn in Java (as on Android), not GTK's spinner */
	private boolean drawnInJava;
	private boolean attached;
	private boolean constructed;
	private boolean animating;
	private long levelAnimationStart;
	private int indeterminateDuration = 4000;
	private ColorStateList indeterminateTint;
	private PorterDuff.Mode indeterminateTintMode;
	private int pbMinWidth = 24, pbMaxWidth = 48, pbMinHeight = 24, pbMaxHeight = 48; // AOSP's defaults

	public ProgressBar(Context context, AttributeSet attrs, int defStyle) {
		super(context, attrs, defStyle);
		haveCustomMeasure = false;
		TypedArray a = context.obtainStyledAttributes(attrs, com.android.internal.R.styleable.ProgressBar, defStyle, 0);
		pbMinWidth = a.getDimensionPixelSize(com.android.internal.R.styleable.ProgressBar_minWidth, pbMinWidth);
		pbMaxWidth = a.getDimensionPixelSize(com.android.internal.R.styleable.ProgressBar_maxWidth, pbMaxWidth);
		pbMinHeight = a.getDimensionPixelSize(com.android.internal.R.styleable.ProgressBar_minHeight, pbMinHeight);
		pbMaxHeight = a.getDimensionPixelSize(com.android.internal.R.styleable.ProgressBar_maxHeight, pbMaxHeight);
		indeterminateDuration = a.getInt(com.android.internal.R.styleable.ProgressBar_indeterminateDuration, indeterminateDuration);
		if (a.hasValue(com.android.internal.R.styleable.ProgressBar_indeterminateTint))
			indeterminateTint = a.getColorStateList(com.android.internal.R.styleable.ProgressBar_indeterminateTint);
		if (a.hasValue(com.android.internal.R.styleable.ProgressBar_indeterminateTintMode))
			indeterminateTintMode = parseTintMode(a.getInt(com.android.internal.R.styleable.ProgressBar_indeterminateTintMode, -1));
		setIndeterminateDrawable(a.getDrawable(com.android.internal.R.styleable.ProgressBar_indeterminateDrawable));
		Drawable progressDrawable = a.getDrawable(com.android.internal.R.styleable.ProgressBar_progressDrawable);
		if (progressDrawable != null)
			setProgressDrawable(progressDrawable);
		indeterminate = a.getBoolean(com.android.internal.R.styleable.ProgressBar_indeterminate, false)
		             || a.getBoolean(com.android.internal.R.styleable.ProgressBar_indeterminateOnly, false);
		native_setIndeterminate(indeterminate);
		/* a subclass that draws itself (Material's progress indicators, CoMaps' route progress)
		 * drew under GTK's progress bar or spinner */
		/* SeekBar is a GtkScale of its own */
		if (!(this instanceof AbsSeekBar) && drawsItself()) {
			draws_itself = true;
			native_hideGtk(widget);
		}
		/* FIXME hack: NewPipe expects this to not be null, but for some reason it is */
		if (indeterminateDrawable == null)
			indeterminateDrawable = placeholderDrawable = new Drawable() {
				@Override
				public void draw(Canvas canvas) {
					// TODO Auto-generated method stub
					throw new UnsupportedOperationException("Unimplemented method 'draw'");
				}
			};
		a.recycle();
		constructed = true;
		updateDrawnInJava();
	}

	private static PorterDuff.Mode parseTintMode(int value) {
		switch (value) {
			case 3: return PorterDuff.Mode.SRC_OVER;
			case 5: return PorterDuff.Mode.SRC_IN;
			case 9: return PorterDuff.Mode.SRC_ATOP;
			case 14: return PorterDuff.Mode.MULTIPLY;
			case 15: return PorterDuff.Mode.SCREEN;
			case 16: return PorterDuff.Mode.ADD;
			default: return null;
		}
	}

	/*
	 * An indeterminate ProgressBar draws its indeterminate drawable, as on Android: the theme's
	 * (Material's turning arc) or the app's, with the app's tint. GTK's spinner is left for a bar
	 * without a drawable; a subclass that draws itself does so in its own onDraw.
	 */
	private void updateDrawnInJava() {
		boolean java = indeterminate && !draws_itself && !(this instanceof AbsSeekBar)
		            && indeterminateDrawable != null && indeterminateDrawable != placeholderDrawable;
		if (java != drawnInJava) {
			drawnInJava = java;
			native_setDrawnInJava(widget, java);
			requestLayout();
		}
		updateAnimation();
		/* posted, as AOSP's setIndeterminateDrawable/setIndeterminate do: this runs inside the
		 * constructors, and a subclass's invalidate() may use state its constructor has not set
		 * yet (Material's casts getProgressDrawable() to its DeterminateDrawable) */
		postInvalidate();
	}
	private native void native_setDrawnInJava(long widget, boolean java);

	private boolean isShownForAnimation() {
		if (!attached)
			return false;
		for (View view = this; view != null; view = view.getParent() instanceof View ? (View)view.getParent() : null) {
			if (view.getVisibility() != VISIBLE)
				return false;
		}
		return true;
	}

	/* as Android's startAnimation/stopAnimation: an Animatable runs itself, any other drawable
	 * gets its level moved from 0 to 10000 in indeterminateDuration (a RotateDrawable turns) */
	private void updateAnimation() {
		boolean run = drawnInJava && isShownForAnimation();
		if (run == animating)
			return;
		animating = run;
		Drawable d = indeterminateDrawable;
		if (run) {
			if (d instanceof Animatable) {
				((Animatable)d).start();
			} else {
				levelAnimationStart = SystemClock.uptimeMillis();
				postInvalidateOnAnimation();
			}
		} else if (d instanceof Animatable) {
			((Animatable)d).stop();
		}
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		attached = true;
		updateAnimation();
	}

	@Override
	protected void onDetachedFromWindow() {
		attached = false;
		updateAnimation();
		super.onDetachedFromWindow();
	}

	@Override
	protected void onVisibilityChanged(View changedView, int visibility) {
		super.onVisibilityChanged(changedView, visibility);
		updateAnimation();
	}

	@Override
	protected boolean verifyDrawable(Drawable who) {
		return who == indeterminateDrawable || super.verifyDrawable(who);
	}

	@Override
	public void invalidateDrawable(Drawable drawable) {
		if (drawable == indeterminateDrawable) {
			if (drawnInJava)
				invalidate();
			return;
		}
		super.invalidateDrawable(drawable);
	}

	@Override
	protected void drawableStateChanged() {
		super.drawableStateChanged();
		Drawable d = indeterminateDrawable;
		if (d != null && d != placeholderDrawable && d.isStateful())
			d.setState(getDrawableState());
	}

	@Override
	public void onDraw(Canvas canvas) {
		if (!drawnInJava) {
			super.onDraw(canvas);
			return;
		}
		Drawable d = indeterminateDrawable;
		int width = getWidth() - getPaddingLeft() - getPaddingRight();
		int height = getHeight() - getPaddingTop() - getPaddingBottom();
		/* as AOSP's updateDrawableBounds: a drawable keeps its aspect ratio, centred */
		int left = 0, top = 0, right = width, bottom = height;
		int intrinsicWidth = d.getIntrinsicWidth();
		int intrinsicHeight = d.getIntrinsicHeight();
		if (intrinsicWidth > 0 && intrinsicHeight > 0 && width > 0 && height > 0) {
			float intrinsicAspect = (float)intrinsicWidth / intrinsicHeight;
			float boundAspect = (float)width / height;
			if (intrinsicAspect != boundAspect) {
				if (boundAspect > intrinsicAspect) {
					int w = (int)(height * intrinsicAspect);
					left = (width - w) / 2;
					right = left + w;
				} else {
					int h = (int)(width / intrinsicAspect);
					top = (height - h) / 2;
					bottom = top + h;
				}
			}
		}
		d.setBounds(left, top, right, bottom);
		if (animating && !(d instanceof Animatable)) {
			long elapsed = (SystemClock.uptimeMillis() - levelAnimationStart) % Math.max(1, indeterminateDuration);
			d.setLevel((int)(10000 * elapsed / Math.max(1, indeterminateDuration)));
			postInvalidateOnAnimation();
		}
		int count = canvas.save();
		canvas.translate(getPaddingLeft(), getPaddingTop());
		d.draw(canvas);
		canvas.restoreToCount(count);
	}

	/* the theme's progressBarStyle, as in AOSP: it holds the spinner drawable (and makes a plain
	 * ProgressBar indeterminate) */
	public ProgressBar(Context context, AttributeSet attrs) {
		this(context, attrs, com.android.internal.R.attr.progressBarStyle);
	}

	public ProgressBar(Context context) {
		this(context, null);
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);
	protected native void native_setProgress(long widget, float fraction);

	public boolean isIndeterminate() {
		return indeterminate;
	}

	public void setIndeterminate(boolean indeterminate) {
		this.indeterminate = indeterminate;
		updateDrawnInJava();
		native_setIndeterminate(indeterminate);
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
		if (!draws_itself && !drawnInJava) {
			super.onMeasure(widthMeasureSpec, heightMeasureSpec);
			return;
		}
		Drawable d = indeterminate ? indeterminateDrawable : progressDrawable;
		int dw = 0;
		int dh = 0;
		if (d != null) {
			dw = Math.max(0, d.getIntrinsicWidth());
			dh = Math.max(0, d.getIntrinsicHeight());
			if (drawnInJava) {
				dw = Math.max(pbMinWidth, Math.min(pbMaxWidth, dw));
				dh = Math.max(pbMinHeight, Math.min(pbMaxHeight, dh));
			}
		}
		dw = Math.max(dw, getSuggestedMinimumWidth()) + getPaddingLeft() + getPaddingRight();
		dh = Math.max(dh, getSuggestedMinimumHeight()) + getPaddingTop() + getPaddingBottom();
		setMeasuredDimension(resolveSizeAndState(dw, widthMeasureSpec, 0), resolveSizeAndState(dh, heightMeasureSpec, 0));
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
		if (this.indeterminateDrawable == indeterminateDrawable)
			return;
		if (animating && this.indeterminateDrawable instanceof Animatable)
			((Animatable)this.indeterminateDrawable).stop();
		animating = false;
		if (this.indeterminateDrawable != null)
			this.indeterminateDrawable.setCallback(null);
		this.indeterminateDrawable = indeterminateDrawable;
		if (indeterminateDrawable != null) {
			indeterminateDrawable.setCallback(this);
			applyIndeterminateTint();
		}
		/* the constructor decides once it knows whether a subclass draws itself */
		if (constructed)
			updateDrawnInJava();
	}

	private void applyIndeterminateTint() {
		Drawable d = indeterminateDrawable;
		if (d == null || d == placeholderDrawable || (indeterminateTint == null && indeterminateTintMode == null))
			return;
		d = d.mutate();
		if (indeterminateTint != null)
			d.setTintList(indeterminateTint);
		if (indeterminateTintMode != null)
			d.setTintMode(indeterminateTintMode);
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

	public void setIndeterminateTintList(ColorStateList tint) {
		indeterminateTint = tint;
		applyIndeterminateTint();
	}

	public ColorStateList getIndeterminateTintList() {
		return indeterminateTint;
	}

	public void setIndeterminateTintMode(PorterDuff.Mode tintMode) {
		indeterminateTintMode = tintMode;
		applyIndeterminateTint();
	}

	public PorterDuff.Mode getIndeterminateTintMode() {
		return indeterminateTintMode;
	}

	public void setProgressTintList(ColorStateList tint) {}

	private int min;

	public int getMin() { return min; }
	public void setMin(int min) { this.min = min; }
	public void setProgressDrawableTiled(Drawable d) { setProgressDrawable(d); }
}
