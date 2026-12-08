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

import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;

/**
 * For digits-only text entry, optionally with a sign and a decimal point.
 * ATL accepts the ASCII digits, '-', '+' and '.', as AOSP does for the
 * locale-less instances.
 */
public class DigitsKeyListener extends NumberKeyListener {
	private char[] mAccepted;
	private boolean mNeedsAdvancedInput;
	private final boolean mSign;
	private final boolean mDecimal;

	private static final int SIGN = 1;
	private static final int DECIMAL = 2;

	/* The characters that are used, indexed by SIGN | DECIMAL */
	private static final char[][] COMPATIBILITY_CHARACTERS = {
	    {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9'},
	    {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '-', '+'},
	    {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '.'},
	    {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '-', '+', '.'},
	};

	private static DigitsKeyListener[] sInstance = new DigitsKeyListener[4];

	@Override
	protected char[] getAcceptedChars() {
		return mAccepted;
	}

	/**
	 * Allocates a DigitsKeyListener that accepts the ASCII digits 0 through 9.
	 */
	public DigitsKeyListener() {
		this(false, false);
	}

	/**
	 * Allocates a DigitsKeyListener that accepts the ASCII digits 0 through 9,
	 * plus the ASCII plus or minus sign (only at the beginning) and/or the
	 * ASCII period ('.') as the decimal point (only one per field) if
	 * specified.
	 */
	public DigitsKeyListener(boolean sign, boolean decimal) {
		mSign = sign;
		mDecimal = decimal;
		mAccepted = COMPATIBILITY_CHARACTERS[(sign ? SIGN : 0) | (decimal ? DECIMAL : 0)];
		mNeedsAdvancedInput = false;
	}

	private DigitsKeyListener(String accepted) {
		mSign = false;
		mDecimal = false;
		mAccepted = new char[accepted.length()];
		accepted.getChars(0, accepted.length(), mAccepted, 0);
		mNeedsAdvancedInput = false;
		for (char c : mAccepted) {
			if (!ok(COMPATIBILITY_CHARACTERS[SIGN | DECIMAL], c)) {
				mNeedsAdvancedInput = true;
				break;
			}
		}
	}

	/**
	 * Returns a DigitsKeyListener that accepts the ASCII digits 0 through 9.
	 */
	public static DigitsKeyListener getInstance() {
		return getInstance(false, false);
	}

	/**
	 * Returns a DigitsKeyListener that accepts the ASCII digits 0 through 9,
	 * plus the ASCII plus or minus sign (only at the beginning) and/or the
	 * ASCII period ('.') as the decimal point (only one per field) if
	 * specified.
	 */
	public static DigitsKeyListener getInstance(boolean sign, boolean decimal) {
		int kind = (sign ? SIGN : 0) | (decimal ? DECIMAL : 0);
		if (sInstance[kind] == null)
			sInstance[kind] = new DigitsKeyListener(sign, decimal);
		return sInstance[kind];
	}

	/**
	 * Returns a DigitsKeyListener that accepts only the characters
	 * that appear in the specified String.
	 */
	public static DigitsKeyListener getInstance(String accepted) {
		return new DigitsKeyListener(accepted);
	}

	public int getInputType() {
		int contentType;
		if (mNeedsAdvancedInput) {
			contentType = InputType.TYPE_CLASS_TEXT;
		} else {
			contentType = InputType.TYPE_CLASS_NUMBER;
			if (mSign)
				contentType |= InputType.TYPE_NUMBER_FLAG_SIGNED;
			if (mDecimal)
				contentType |= InputType.TYPE_NUMBER_FLAG_DECIMAL;
		}
		return contentType;
	}

	private static boolean isSignChar(char c) {
		return c == '-' || c == '+';
	}

	private static boolean isDecimalPointChar(char c) {
		return c == '.';
	}

	@Override
	public CharSequence filter(CharSequence source, int start, int end, Spanned dest, int dstart, int dend) {
		CharSequence out = super.filter(source, start, end, dest, dstart, dend);

		if (!mSign && !mDecimal)
			return out;

		if (out != null) {
			source = out;
			start = 0;
			end = out.length();
		}

		int sign = -1;
		int decimal = -1;
		int dlen = dest.length();

		// Find out if the existing text has a sign or decimal point characters.
		for (int i = 0; i < dstart; i++) {
			char c = dest.charAt(i);
			if (isSignChar(c))
				sign = i;
			else if (isDecimalPointChar(c))
				decimal = i;
		}
		for (int i = dend; i < dlen; i++) {
			char c = dest.charAt(i);
			if (isSignChar(c))
				return ""; // Nothing can be inserted in front of a sign character.
			else if (isDecimalPointChar(c))
				decimal = i;
		}

		// If it does, we must strip them out from the source.
		// In addition, a sign character must be the very first character,
		// and nothing can be inserted before an existing sign character.
		// Go in reverse order so the offsets are stable.
		SpannableStringBuilder stripped = null;

		for (int i = end - 1; i >= start; i--) {
			char c = source.charAt(i);
			boolean strip = false;

			if (isSignChar(c)) {
				if (i != start || dstart != 0)
					strip = true;
				else if (sign >= 0)
					strip = true;
				else
					sign = i;
			} else if (isDecimalPointChar(c)) {
				if (decimal >= 0)
					strip = true;
				else
					decimal = i;
			}

			if (strip) {
				if (end == start + 1)
					return ""; // Only one character, and it was stripped.

				if (stripped == null)
					stripped = new SpannableStringBuilder(source, start, end);

				stripped.delete(i - start, i + 1 - start);
			}
		}

		if (stripped != null)
			return stripped;
		else if (out != null)
			return out;
		else
			return null;
	}
}
