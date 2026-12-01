package android.text.style;

import android.text.TextPaint;

import android.view.View;

public class ClickableSpan extends CharacterStyle {
	public void onClick(View widget) {}

	/* links look like links: the link color and underlined, as on Android */
	@Override
	public void updateDrawState(TextPaint tp) {
		if (tp.linkColor != 0)
			tp.setColor(tp.linkColor);
		tp.setUnderlineText(true);
	}
}
