package android.text.style;

import android.text.TextPaint;

public class CharacterStyle {

	/* abstract on Android; empty here so spans without an own version change nothing */
	public void updateDrawState(TextPaint tp) {}

	public CharacterStyle getUnderlying() {
		return this;
	}

	/* Android wraps the span so that it is not the same object; the style itself is what counts here */
	public static CharacterStyle wrap(CharacterStyle cs) {
		return cs;
	}
}
