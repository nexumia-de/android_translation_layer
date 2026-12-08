/*
 * Copyright (C) 2006 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package android.text.method;

import android.text.Editable;
import android.text.Selection;
import android.text.Spannable;
import android.text.Spanned;
import android.text.method.TextKeyListener.Capitalize;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.View;

/**
 * Key listener for a full keyboard: types the character of a key, with
 * dead keys and auto capitalisation.
 */
public class QwertyKeyListener extends BaseKeyListener {
	private static QwertyKeyListener[] sInstance = new QwertyKeyListener[Capitalize.values().length * 2];
	private static QwertyKeyListener sFullKeyboardInstance;

	private Capitalize mAutoCap;
	private boolean mAutoText;
	private boolean mFullKeyboard;

	private QwertyKeyListener(Capitalize cap, boolean autoText, boolean fullKeyboard) {
		mAutoCap = cap;
		mAutoText = autoText;
		mFullKeyboard = fullKeyboard;
	}

	public QwertyKeyListener(Capitalize cap, boolean autoText) {
		this(cap, autoText, false);
	}

	/**
	 * Returns a new or existing instance with the specified capitalization
	 * and correction properties.
	 */
	public static QwertyKeyListener getInstance(boolean autoText, Capitalize cap) {
		int off = cap.ordinal() * 2 + (autoText ? 1 : 0);
		if (sInstance[off] == null)
			sInstance[off] = new QwertyKeyListener(cap, autoText);
		return sInstance[off];
	}

	/**
	 * Gets an instance of the listener suitable for use with full keyboards.
	 * Disables auto-capitalization, auto-text and long-press initiated on-screen
	 * character pickers.
	 */
	public static QwertyKeyListener getInstanceForFullKeyboard() {
		if (sFullKeyboardInstance == null)
			sFullKeyboardInstance = new QwertyKeyListener(Capitalize.NONE, false, true);
		return sFullKeyboardInstance;
	}

	public int getInputType() {
		return makeTextContentType(mAutoCap, mAutoText);
	}

	public boolean onKeyDown(View view, Editable content, int keyCode, KeyEvent event) {
		int selStart, selEnd;
		{
			int a = Selection.getSelectionStart(content);
			int b = Selection.getSelectionEnd(content);
			selStart = Math.min(a, b);
			selEnd = Math.max(a, b);
			if (selStart < 0 || selEnd < 0) {
				selStart = selEnd = 0;
				Selection.setSelection(content, 0, 0);
			}
		}

		int activeStart = content.getSpanStart(TextKeyListener.ACTIVE);
		int activeEnd = content.getSpanEnd(TextKeyListener.ACTIVE);

		int i = event.getUnicodeChar(getMetaState(content, event));

		if (i == KeyCharacterMap.PICKER_DIALOG_INPUT || i == KeyCharacterMap.HEX_INPUT) {
			/* ATL: no character picker and no hex input mode */
			return super.onKeyDown(view, content, keyCode, event);
		}

		if (i != 0) {
			boolean dead = false;

			if ((i & KeyCharacterMap.COMBINING_ACCENT) != 0) {
				dead = true;
				i = i & KeyCharacterMap.COMBINING_ACCENT_MASK;
			}

			if (activeStart == selStart && activeEnd == selEnd) {
				boolean replace = false;

				if (selEnd - selStart - 1 == 0) {
					char accent = content.charAt(selStart);
					int composed = KeyEvent.getDeadChar(accent, i);

					if (composed != 0) {
						i = composed;
						replace = true;
						dead = false;
					}
				}

				if (!replace) {
					Selection.setSelection(content, selEnd);
					content.removeSpan(TextKeyListener.ACTIVE);
					selStart = selEnd;
				}
			}

			if (Character.isLowerCase(i) && TextKeyListener.shouldCap(mAutoCap, content, selStart)) {
				int where = content.getSpanEnd(TextKeyListener.CAPPED);
				int flags = content.getSpanFlags(TextKeyListener.CAPPED);

				if (where == selStart && (((flags >> 16) & 0xFFFF) == i)) {
					content.removeSpan(TextKeyListener.CAPPED);
				} else {
					flags = i << 16;
					i = Character.toUpperCase(i);

					if (selStart == 0)
						content.setSpan(TextKeyListener.CAPPED, 0, 0, Spannable.SPAN_MARK_MARK | flags);
					else
						content.setSpan(TextKeyListener.CAPPED, selStart - 1, selStart, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE | flags);
				}
			}

			if (selStart != selEnd)
				Selection.setSelection(content, selEnd);

			content.setSpan(OLD_SEL_START, selStart, selStart, Spanned.SPAN_MARK_MARK);

			content.replace(selStart, selEnd, new String(Character.toChars(i)));

			int oldStart = content.getSpanStart(OLD_SEL_START);
			selEnd = Selection.getSelectionEnd(content);

			if (oldStart < selEnd) {
				content.setSpan(TextKeyListener.LAST_TYPED, oldStart, selEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

				if (dead) {
					Selection.setSelection(content, oldStart, selEnd);
					content.setSpan(TextKeyListener.ACTIVE, oldStart, selEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
				}
			}

			adjustMetaAfterKeypress(content);
			content.removeSpan(OLD_SEL_START);
			return true;
		}

		return super.onKeyDown(view, content, keyCode, event);
	}
}
