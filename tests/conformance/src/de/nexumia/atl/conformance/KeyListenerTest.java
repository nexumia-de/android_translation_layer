package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.test.AndroidTestCase;
import android.text.InputType;
import android.text.Selection;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.method.DigitsKeyListener;
import android.text.method.KeyListener;
import android.text.method.QwertyKeyListener;
import android.text.method.TextKeyListener;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.widget.EditText;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Key listeners of android.text.method and how an EditText uses them. */
public class KeyListenerTest extends AndroidTestCase {
	/* React Native's ReactEditText keeps this instance in a static field */
	public void testQwertyFullKeyboard() {
		QwertyKeyListener listener = QwertyKeyListener.getInstanceForFullKeyboard();
		assertNotNull(listener);
		assertSame(listener, QwertyKeyListener.getInstanceForFullKeyboard());
		assertEquals(InputType.TYPE_CLASS_TEXT, listener.getInputType());
	}

	public void testTextInputType() {
		assertEquals(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT,
		             TextKeyListener.getInstance(true, TextKeyListener.Capitalize.SENTENCES).getInputType());
		assertEquals(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
		             QwertyKeyListener.getInstance(false, TextKeyListener.Capitalize.WORDS).getInputType());
	}

	public void testBackspace() {
		SpannableStringBuilder text = new SpannableStringBuilder("abc");
		Selection.setSelection(text, 3);
		KeyListener listener = TextKeyListener.getInstance();
		assertTrue(listener.onKeyDown(null, text, KeyEvent.KEYCODE_DEL, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)));
		assertEquals("ab", text.toString());

		Selection.setSelection(text, 0, 2);
		assertTrue(listener.onKeyDown(null, text, KeyEvent.KEYCODE_DEL, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)));
		assertEquals("", text.toString());
	}

	public void testForwardDelete() {
		SpannableStringBuilder text = new SpannableStringBuilder("abc");
		Selection.setSelection(text, 0);
		assertTrue(TextKeyListener.getInstance().onKeyDown(null, text, KeyEvent.KEYCODE_FORWARD_DEL,
		                                                   new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_FORWARD_DEL)));
		assertEquals("bc", text.toString());
	}

	public void testKeyOtherInsertsCharacters() {
		SpannableStringBuilder text = new SpannableStringBuilder("a-d");
		Selection.setSelection(text, 1, 2);
		KeyEvent event = new KeyEvent(SystemClock.uptimeMillis(), "bc", KeyCharacterMap.VIRTUAL_KEYBOARD, 0);
		assertTrue(QwertyKeyListener.getInstanceForFullKeyboard().onKeyOther(null, text, event));
		assertEquals("abcd", text.toString());
	}

	public void testDigitsFilter() {
		DigitsKeyListener digits = DigitsKeyListener.getInstance(true, true);
		assertEquals(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED | InputType.TYPE_NUMBER_FLAG_DECIMAL,
		             digits.getInputType());
		SpannableString empty = new SpannableString("");
		assertNull(digits.filter("-1.5", 0, 4, empty, 0, 0));
		assertEquals("12.3", digits.filter("a1-2.3", 0, 6, empty, 0, 0).toString());
		assertEquals("", digits.filter("x", 0, 1, empty, 0, 0).toString());
		/* only one decimal point */
		SpannableString dest = new SpannableString("1.5");
		assertEquals("", digits.filter(".", 0, 1, dest, 3, 3).toString());

		assertEquals(InputType.TYPE_CLASS_NUMBER, DigitsKeyListener.getInstance().getInputType());
		assertEquals(InputType.TYPE_CLASS_TEXT, DigitsKeyListener.getInstance("abc").getInputType());
		assertEquals("ab", DigitsKeyListener.getInstance("abc").filter("xaby", 0, 4, empty, 0, 0).toString());
	}

	public void testCapsMode() {
		assertEquals(TextUtils.CAP_MODE_SENTENCES,
		             TextUtils.getCapsMode("Hello. w", 7, TextUtils.CAP_MODE_SENTENCES) & TextUtils.CAP_MODE_SENTENCES);
		assertEquals(0, TextUtils.getCapsMode("Hello w", 6, TextUtils.CAP_MODE_SENTENCES));
		assertEquals(0, TextUtils.getCapsMode("e.g. w", 5, TextUtils.CAP_MODE_SENTENCES));
		assertEquals(TextUtils.CAP_MODE_WORDS, TextUtils.getCapsMode("Hello w", 6, TextUtils.CAP_MODE_WORDS));
		assertEquals(TextUtils.CAP_MODE_CHARACTERS, TextUtils.getCapsMode("Hello", 5, TextUtils.CAP_MODE_CHARACTERS));
		assertTrue(TextKeyListener.shouldCap(TextKeyListener.Capitalize.SENTENCES, "", 0));
		assertFalse(TextKeyListener.shouldCap(TextKeyListener.Capitalize.NONE, "", 0));
	}

	public void testEditTextKeyListener() throws Exception {
		final AtomicReference<Object[]> result = new AtomicReference<>();
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				EditText edit = new EditText(getContext());
				KeyListener initial = edit.getKeyListener();
				int initialType = edit.getInputType();
				/* AppCompatEditText calls this constructor */
				int styledType = new EditText(getContext(), null, android.R.attr.editTextStyle).getInputType();
				edit.setInputType(InputType.TYPE_CLASS_NUMBER);
				KeyListener number = edit.getKeyListener();
				KeyListener qwerty = QwertyKeyListener.getInstanceForFullKeyboard();
				edit.setKeyListener(qwerty);
				int typeAfterSet = edit.getInputType();
				edit.setRawInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
				EditText single = new EditText(getContext());
				single.setSingleLine(true);
				single.setKeyListener(qwerty);
				result.set(new Object[] {initial, number, edit.getKeyListener(), typeAfterSet, edit.getInputType(), qwerty, initialType, single.getInputType(), styledType});
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		Object[] r = result.get();
		assertNotNull(r[0]);
		assertTrue(r[1] instanceof DigitsKeyListener);
		assertSame(r[5], r[2]);
		/* a new EditText is multi-line text; React Native's secureTextEntry only adds
		 * TYPE_TEXT_VARIATION_PASSWORD to it */
		assertEquals(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, r[6]);
		/* the listener's type, with TYPE_TEXT_FLAG_MULTI_LINE unless single line */
		assertEquals(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, r[3]);
		assertEquals(InputType.TYPE_CLASS_TEXT, r[7]);
		assertEquals(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, r[8]);
		assertEquals(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, r[4]);
	}
}
