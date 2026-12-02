package android.text.style;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.text.TextPaint;

public class TextAppearanceSpan extends MetricAffectingSpan {
	private String family;
	private int style;
	private int textSize = -1;
	private ColorStateList textColor;
	private ColorStateList textColorLink;

	public TextAppearanceSpan(Context context, int resId) {
		this(context, resId, -1);
	}

	public TextAppearanceSpan(Context context, int resId, int colorList) {
		TypedArray a = context.obtainStyledAttributes(resId, com.android.internal.R.styleable.TextAppearance);
		textColor = a.getColorStateList(com.android.internal.R.styleable.TextAppearance_textColor);
		textColorLink = a.getColorStateList(com.android.internal.R.styleable.TextAppearance_textColorLink);
		textSize = a.getDimensionPixelSize(com.android.internal.R.styleable.TextAppearance_textSize, -1);
		style = a.getInt(com.android.internal.R.styleable.TextAppearance_textStyle, 0);
		family = a.getString(com.android.internal.R.styleable.TextAppearance_fontFamily);
		a.recycle();
	}

	public TextAppearanceSpan(String family, int style, int size, ColorStateList color, ColorStateList linkColor) {
		this.family = family;
		this.style = style;
		this.textSize = size;
		this.textColor = color;
		this.textColorLink = linkColor;
	}

	public String getFamily() { return family; }
	public ColorStateList getTextColor() { return textColor; }
	public ColorStateList getLinkTextColor() { return textColorLink; }
	public int getTextSize() { return textSize; }
	public int getTextStyle() { return style; }

	@Override
	public void updateDrawState(TextPaint ds) {
		updateMeasureState(ds);
		if (textColor != null)
			ds.setColor(textColor.getColorForState(ds.drawableState, 0));
		if (textColorLink != null)
			ds.linkColor = textColorLink.getColorForState(ds.drawableState, 0);
	}

	@Override
	public void updateMeasureState(TextPaint ds) {
		if (textSize > 0)
			ds.setTextSize(textSize);
		if (family != null || style != 0) {
			android.graphics.Typeface old = ds.getTypeface();
			ds.setTypeface(family != null ? android.graphics.Typeface.create(family, style) : android.graphics.Typeface.create(old, style));
		}
	}
}
