package android.widget;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.method.DigitsKeyListener;
import android.text.method.KeyListener;
import android.text.method.PasswordTransformationMethod;
import android.text.method.TextKeyListener;
import android.util.AttributeSet;
import android.view.MotionEvent;

public class EditText extends TextView {
	public EditText(Context context) {
		super(context);
		initKeyListener();
	}

	public EditText(Context context, AttributeSet attrs) {
		super(context, attrs);
		initKeyListener();
	}

	public EditText(Context context, AttributeSet attrs, int defStyleAttr) {
		super(context, attrs, defStyleAttr);
		initKeyListener();
	}

	public EditText(Context context, AttributeSet attrs, int defStyle, int defStyleRes) {
		super(context, attrs, defStyle, defStyleRes);
		initKeyListener();
	}

	/* AOSP: editable text without android:inputType is plain text, multi-line
	 * unless android:singleLine is set; it has a key listener unless an app
	 * removes it. React Native only adds variations (password, email) to the
	 * type a new EditText has. */
	private void initKeyListener() {
		/* AOSP's TextView constructor: text is important for autofill unless the app says otherwise */
		if (getImportantForAutofill() == IMPORTANT_FOR_AUTOFILL_AUTO)
			setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_YES);
		if (getInputType() == InputType.TYPE_NULL) {
			setRawInputType(InputType.TYPE_CLASS_TEXT);
			setInputTypeSingleLine(isSingleLineFlag());
		}
		if (getKeyListener() == null)
			setKeyListenerOnly(keyListenerForInputType(getInputType()));
	}

	/* the listener AOSP's TextView.setInputType picks for a type; ATL has no
	 * date, time or dialer key listeners and uses the text one for those */
	private static KeyListener keyListenerForInputType(int type) {
		int klass = type & InputType.TYPE_MASK_CLASS;
		if (klass == InputType.TYPE_CLASS_NUMBER)
			return DigitsKeyListener.getInstance((type & InputType.TYPE_NUMBER_FLAG_SIGNED) != 0,
			                                     (type & InputType.TYPE_NUMBER_FLAG_DECIMAL) != 0);
		if (klass != InputType.TYPE_CLASS_TEXT)
			return TextKeyListener.getInstance();
		boolean autoText = (type & InputType.TYPE_TEXT_FLAG_AUTO_CORRECT) != 0;
		TextKeyListener.Capitalize cap;
		if ((type & InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0)
			cap = TextKeyListener.Capitalize.CHARACTERS;
		else if ((type & InputType.TYPE_TEXT_FLAG_CAP_WORDS) != 0)
			cap = TextKeyListener.Capitalize.WORDS;
		else if ((type & InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0)
			cap = TextKeyListener.Capitalize.SENTENCES;
		else
			cap = TextKeyListener.Capitalize.NONE;
		return TextKeyListener.getInstance(autoText, cap);
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);
	private native void native_setInputKind(long widget, boolean visible, int inputType);

	@Override
	public void setInputType(int type) {
		super.setInputType(type);
		setKeyListenerOnly(keyListenerForInputType(type));
		updateInputKind();
	}

	@Override
	void onInputTypeChanged() {
		updateInputKind();
	}

	@Override
	void onTransformationMethodChanged() {
		updateInputKind();
	}

	private void updateInputKind() {
		native_setInputKind(widget, !(getTransformationMethod() instanceof PasswordTransformationMethod), getInputType());
	}
	protected native String native_getText(long widget);
	protected native void native_setText(long widget, String text);
	protected native void native_setHint(long widget, CharSequence s);
	protected native CharSequence native_getHint(long widget); // gtk_entry_set_placeholder_text

	@Override
	public boolean onTouchEvent(MotionEvent event) {
		return native_gtkEventPropagation();
	}

	public Editable getText() {
		return new SpannableStringBuilder(native_getText(widget));
	}

	public Editable getEditableText() {
		return new SpannableStringBuilder(native_getText(widget));
	}

	@Override
	public void setText(CharSequence text) {
		String s = text == null ? "" : filterNewText(text).toString();
		replacingText = true;
		try {
			native_setText(widget, s);
		} finally {
			replacingText = false;
		}
		dispatchTextReplaced(new SpannableStringBuilder(native_getText(widget)));
	}
	@Override
	void applyTextSize(float size) {
		native_setTextSize(widget, size);
	}
	private native void native_setTextSize(long widget, float size);

	@Override
	public void setCompoundDrawables(Drawable left, Drawable top, Drawable right, Drawable bottom) {}

	@Override
	public void setHint(CharSequence s) {
		native_setHint(widget, s == null ? "" : s.toString());
	}

	@Override
	public CharSequence getHint() {
		return native_getHint(widget);
	}

	private native void native_setSelection(long widget, int start, int end);
	private native int native_getSelectionBound(long widget, boolean end);
	private boolean selectAllOnFocus;

	@Override
	public void setSelection(int start, int stop) {
		int length = native_getText(widget).length();
		if (start < 0 || stop < 0 || start > length || stop > length)
			throw new IndexOutOfBoundsException("setSelection (" + start + " ... " + stop + ") ends beyond length " + length);
		native_setSelection(widget, start, stop);
	}

	@Override
	public void setSelection(int index) {
		setSelection(index, index);
	}

	public void selectAll() {
		native_setSelection(widget, 0, native_getText(widget).length());
	}

	public void extendSelection(int index) {
		setSelection(getSelectionStart(), index);
	}

	/* QUIRK: the smaller and the larger end; Android reports the anchor as the start when the
	 * selection was made backwards */
	@Override
	public int getSelectionStart() {
		return native_getSelectionBound(widget, false);
	}

	@Override
	public int getSelectionEnd() {
		return native_getSelectionBound(widget, true);
	}

	@Override
	public void setSelectAllOnFocus(boolean selectAllOnFocus) {
		this.selectAllOnFocus = selectAllOnFocus;
	}

	@Override
	public boolean requestFocus(int direction, android.graphics.Rect previouslyFocusedRect) {
		boolean had = hasFocus();
		boolean ret = super.requestFocus(direction, previouslyFocusedRect);
		if (ret && !had && selectAllOnFocus)
			selectAll();
		return ret;
	}
}
