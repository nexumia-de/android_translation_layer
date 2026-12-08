package android.text.method;

import android.text.Editable;
import android.view.KeyEvent;
import android.view.View;

/**
 * Turns key events into edits of an Editable.
 */
public interface KeyListener {
	/**
	 * The input type (android.text.InputType) of the text this listener edits.
	 */
	public int getInputType();

	public boolean onKeyDown(View view, Editable text, int keyCode, KeyEvent event);

	public boolean onKeyUp(View view, Editable text, int keyCode, KeyEvent event);

	public boolean onKeyOther(View view, Editable text, KeyEvent event);

	public void clearMetaKeyState(View view, Editable content, int states);
}
