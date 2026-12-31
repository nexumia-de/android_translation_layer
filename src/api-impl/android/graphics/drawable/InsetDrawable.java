package android.graphics.drawable;

import android.content.res.Resources;
import android.content.res.Resources.Theme;
import android.content.res.TypedArray;
import android.graphics.Insets;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.util.TypedValue;
import com.android.internal.R;
import java.io.IOException;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

/**
 * A drawable that draws another one inset by a distance or a fraction of its bounds, as in AOSP:
 * the insets shrink the child's bounds, add to the padding and to the intrinsic size.
 */
public class InsetDrawable extends DrawableWrapper {

	/* one side's inset: a fraction of the bounds or a number of pixels */
	private static final class InsetValue {
		float fraction;
		int dimension;

		InsetValue(float fraction, int dimension) {
			this.fraction = fraction;
			this.dimension = dimension;
		}

		int getDimension(int boundSize) {
			return (int)(boundSize * fraction) + dimension;
		}
	}

	private final Rect tmpRect = new Rect();
	private final Rect tmpInsetRect = new Rect();

	private InsetValue insetLeft = new InsetValue(0f, 0);
	private InsetValue insetTop = new InsetValue(0f, 0);
	private InsetValue insetRight = new InsetValue(0f, 0);
	private InsetValue insetBottom = new InsetValue(0f, 0);

	InsetDrawable() {
		super(new InsetState(null, null), null);
	}

	public InsetDrawable(Drawable drawable, int inset) {
		this(drawable, inset, inset, inset, inset);
	}

	public InsetDrawable(Drawable drawable, float inset) {
		this(drawable, inset, inset, inset, inset);
	}

	public InsetDrawable(Drawable drawable, int insetLeft, int insetTop, int insetRight, int insetBottom) {
		super(drawable);
		this.insetLeft = new InsetValue(0f, insetLeft);
		this.insetTop = new InsetValue(0f, insetTop);
		this.insetRight = new InsetValue(0f, insetRight);
		this.insetBottom = new InsetValue(0f, insetBottom);
	}

	public InsetDrawable(Drawable drawable, float insetLeftFraction, float insetTopFraction, float insetRightFraction, float insetBottomFraction) {
		super(drawable);
		this.insetLeft = new InsetValue(insetLeftFraction, 0);
		this.insetTop = new InsetValue(insetTopFraction, 0);
		this.insetRight = new InsetValue(insetRightFraction, 0);
		this.insetBottom = new InsetValue(insetBottomFraction, 0);
	}

	@Override
	public void inflate(Resources r, XmlPullParser parser, AttributeSet attrs, Theme theme) throws XmlPullParserException, IOException {
		final TypedArray a = obtainAttributes(r, theme, attrs, R.styleable.InsetDrawable);
		// the child (attribute or element) first, as in AOSP
		super.inflate(r, parser, attrs, theme);
		// android:inset is for all sides; a side's own attribute wins
		if (a.hasValue(R.styleable.InsetDrawable_inset)) {
			final InsetValue inset = getInset(a, R.styleable.InsetDrawable_inset, new InsetValue(0f, 0));
			insetLeft = inset;
			insetTop = inset;
			insetRight = inset;
			insetBottom = inset;
		}
		insetLeft = getInset(a, R.styleable.InsetDrawable_insetLeft, insetLeft);
		insetTop = getInset(a, R.styleable.InsetDrawable_insetTop, insetTop);
		insetRight = getInset(a, R.styleable.InsetDrawable_insetRight, insetRight);
		insetBottom = getInset(a, R.styleable.InsetDrawable_insetBottom, insetBottom);
		a.recycle();
	}

	private static InsetValue getInset(TypedArray a, int index, InsetValue defaultValue) {
		if (a.hasValue(index)) {
			TypedValue tv = a.peekValue(index);
			if (tv.type == TypedValue.TYPE_FRACTION) {
				float f = tv.getFraction(1.0f, 1.0f);
				if (f >= 1.0f)
					throw new IllegalStateException("Fraction cannot be larger than 1");
				return new InsetValue(f, 0);
			}
			int dimension = a.getDimensionPixelOffset(index, 0);
			if (dimension != 0)
				return new InsetValue(0, dimension);
		}
		return defaultValue;
	}

	private void getInsets(Rect out) {
		final Rect b = getBounds();
		out.left = insetLeft.getDimension(b.width());
		out.right = insetRight.getDimension(b.width());
		out.top = insetTop.getDimension(b.height());
		out.bottom = insetBottom.getDimension(b.height());
	}

	@Override
	public boolean getPadding(Rect padding) {
		final boolean pad = super.getPadding(padding);
		getInsets(tmpInsetRect);
		padding.left += tmpInsetRect.left;
		padding.right += tmpInsetRect.right;
		padding.top += tmpInsetRect.top;
		padding.bottom += tmpInsetRect.bottom;
		return pad || (tmpInsetRect.left | tmpInsetRect.right | tmpInsetRect.top | tmpInsetRect.bottom) != 0;
	}

	@Override
	public Insets getOpticalInsets() {
		final Insets contentInsets = super.getOpticalInsets();
		getInsets(tmpInsetRect);
		return Insets.of(contentInsets.left + tmpInsetRect.left, contentInsets.top + tmpInsetRect.top,
		                 contentInsets.right + tmpInsetRect.right, contentInsets.bottom + tmpInsetRect.bottom);
	}

	@Override
	protected void onBoundsChange(Rect bounds) {
		final Rect r = tmpRect;
		r.set(bounds);
		r.left += insetLeft.getDimension(bounds.width());
		r.top += insetTop.getDimension(bounds.height());
		r.right -= insetRight.getDimension(bounds.width());
		r.bottom -= insetBottom.getDimension(bounds.height());
		// the wrapped drawable gets the inset bounds
		super.onBoundsChange(r);
	}

	@Override
	public int getIntrinsicWidth() {
		final int childWidth = super.getIntrinsicWidth();
		final float fraction = insetLeft.fraction + insetRight.fraction;
		if (childWidth < 0 || fraction >= 1)
			return -1;
		return (int)(childWidth / (1 - fraction)) + insetLeft.dimension + insetRight.dimension;
	}

	@Override
	public int getIntrinsicHeight() {
		final int childHeight = super.getIntrinsicHeight();
		final float fraction = insetTop.fraction + insetBottom.fraction;
		if (childHeight < 0 || fraction >= 1)
			return -1;
		return (int)(childHeight / (1 - fraction)) + insetTop.dimension + insetBottom.dimension;
	}

	static final class InsetState extends DrawableWrapper.DrawableWrapperState {

		InsetState(DrawableWrapperState orig, Resources res) {
			super(orig, res);
		}

		@Override
		public Drawable newDrawable(Resources res) {
			// TODO Auto-generated method stub
			throw new UnsupportedOperationException("Unimplemented method 'newDrawable'");
		}
	}
}
