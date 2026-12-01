package android.text.style;

import android.text.TextPaint;

public class BackgroundColorSpan extends CharacterStyle {
	private int color;

	public BackgroundColorSpan(int color) {
		this.color = color;
	}

	public int getBackgroundColor() {
		return color;
	}

	@Override
	public void updateDrawState(TextPaint tp) {
		tp.bgColor = color;
	}
}
