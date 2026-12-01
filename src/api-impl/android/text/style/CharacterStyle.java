package android.text.style;

import android.text.TextPaint;

public class CharacterStyle {

	/* abstract on Android; empty here so spans without an own version change nothing */
	public void updateDrawState(TextPaint tp) {}

	public CharacterStyle getUnderlying() {
		return this;
	}
}
