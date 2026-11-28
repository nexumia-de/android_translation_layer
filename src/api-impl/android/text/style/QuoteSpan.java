package android.text.style;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.text.ParcelableSpan;

public class QuoteSpan implements LeadingMarginSpan, ParcelableSpan {
	public static final int STANDARD_COLOR = 0xff0000ff;
	public static final int STANDARD_STRIPE_WIDTH_PX = 2;
	public static final int STANDARD_GAP_WIDTH_PX = 2;

	private final int color;
	private final int stripeWidth;
	private final int gapWidth;

	public QuoteSpan() {
		this(STANDARD_COLOR, STANDARD_STRIPE_WIDTH_PX, STANDARD_GAP_WIDTH_PX);
	}

	public QuoteSpan(int color) {
		this(color, STANDARD_STRIPE_WIDTH_PX, STANDARD_GAP_WIDTH_PX);
	}

	public QuoteSpan(int color, int stripeWidth, int gapWidth) {
		this.color = color;
		this.stripeWidth = stripeWidth;
		this.gapWidth = gapWidth;
	}

	public int getColor() {
		return color;
	}

	public int getStripeWidth() {
		return stripeWidth;
	}

	public int getGapWidth() {
		return gapWidth;
	}

	@Override
	public int getLeadingMargin(boolean first) {
		return stripeWidth + gapWidth;
	}

	@Override
	public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline, int bottom,
	                              CharSequence text, int start, int end, boolean first, Layout layout) {}
}
