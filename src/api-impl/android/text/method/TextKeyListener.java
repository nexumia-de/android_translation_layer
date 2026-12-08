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
import android.text.NoCopySpan;
import android.text.Selection;
import android.text.SpanWatcher;
import android.text.Spannable;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;

/**
 * Key listener for typing text. ATL has full keyboards only, so it hands
 * every key to a QwertyKeyListener with the same settings.
 */
public class TextKeyListener extends BaseKeyListener implements SpanWatcher {
	private static TextKeyListener[] sInstance = new TextKeyListener[Capitalize.values().length * 2];

	/* package */ static final Object ACTIVE = new NoCopySpan.Concrete();
	/* package */ static final Object CAPPED = new NoCopySpan.Concrete();
	/* package */ static final Object INHIBIT_REPLACEMENT = new NoCopySpan.Concrete();
	/* package */ static final Object LAST_TYPED = new NoCopySpan.Concrete();

	private Capitalize mAutoCap;
	private boolean mAutoText;

	/**
	 * Creates a new TextKeyListener.
	 * @param cap when, if ever, to automatically capitalize.
	 * @param autotext whether to automatically do spelling corrections.
	 */
	public TextKeyListener(Capitalize cap, boolean autotext) {
		mAutoCap = cap;
		mAutoText = autotext;
	}

	/**
	 * Returns a new or existing instance with the specified capitalization
	 * and correction properties.
	 */
	public static TextKeyListener getInstance(boolean autotext, Capitalize cap) {
		int off = cap.ordinal() * 2 + (autotext ? 1 : 0);
		if (sInstance[off] == null)
			sInstance[off] = new TextKeyListener(cap, autotext);
		return sInstance[off];
	}

	/**
	 * Returns a new or existing instance with no automatic capitalization
	 * or correction.
	 */
	public static TextKeyListener getInstance() {
		return getInstance(false, Capitalize.NONE);
	}

	/**
	 * Returns whether it makes sense to automatically capitalize at the
	 * specified position in the specified text, with the specified rules.
	 */
	public static boolean shouldCap(Capitalize cap, CharSequence cs, int off) {
		if (cap == Capitalize.NONE)
			return false;
		if (cap == Capitalize.CHARACTERS)
			return true;
		return TextUtils.getCapsMode(cs, off, cap == Capitalize.WORDS ? TextUtils.CAP_MODE_WORDS : TextUtils.CAP_MODE_SENTENCES) != 0;
	}

	public int getInputType() {
		return makeTextContentType(mAutoCap, mAutoText);
	}

	private KeyListener getKeyListener(KeyEvent event) {
		return QwertyKeyListener.getInstance(mAutoText, mAutoCap);
	}

	@Override
	public boolean onKeyDown(View view, Editable content, int keyCode, KeyEvent event) {
		return getKeyListener(event).onKeyDown(view, content, keyCode, event);
	}

	@Override
	public boolean onKeyUp(View view, Editable content, int keyCode, KeyEvent event) {
		return getKeyListener(event).onKeyUp(view, content, keyCode, event);
	}

	@Override
	public boolean onKeyOther(View view, Editable content, KeyEvent event) {
		return getKeyListener(event).onKeyOther(view, content, event);
	}

	/**
	 * Clear all the input state (autotext, autocap, multitap, undo)
	 * from the specified Editable, going beyond Editable.clear(), which
	 * just clears the text but not the input state.
	 */
	public static void clear(Editable e) {
		e.clear();
		e.removeSpan(ACTIVE);
		e.removeSpan(CAPPED);
		e.removeSpan(INHIBIT_REPLACEMENT);
		e.removeSpan(LAST_TYPED);
	}

	public void onSpanAdded(Spannable s, Object what, int start, int end) {}

	public void onSpanRemoved(Spannable s, Object what, int start, int end) {}

	public void onSpanChanged(Spannable s, Object what, int start, int end, int st, int en) {
		if (what == Selection.SELECTION_END)
			s.removeSpan(ACTIVE);
	}

	public enum Capitalize {
		NONE,
		SENTENCES,
		WORDS,
		CHARACTERS,
	}
}
