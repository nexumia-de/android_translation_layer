package android.text;

public interface InputFilter {

	public CharSequence filter(CharSequence source, int start, int end, Spanned dest, int dstart, int dend);

	public static class LengthFilter extends Object implements InputFilter {
		private final int mMax;

		public LengthFilter(int max) {
			mMax = max;
		}

		/* AOSP: keep what fits into max, null keeps the whole input */
		public CharSequence filter(CharSequence source, int start, int end, Spanned dest, int dstart, int dend) {
			int keep = mMax - (dest.length() - (dend - dstart));
			if (keep <= 0) {
				return "";
			} else if (keep >= end - start) {
				return null; // keep original
			} else {
				keep += start;
				if (Character.isHighSurrogate(source.charAt(keep - 1))) {
					--keep;
					if (keep == start)
						return "";
				}
				return source.subSequence(start, keep);
			}
		}

		public int getMax() {
			return mMax;
		}
	}

	/* upper case for every lower case character typed (ING's field for an IBAN) */
	public static class AllCaps implements InputFilter {
		private final java.util.Locale mLocale;

		public AllCaps() {
			mLocale = null;
		}

		public AllCaps(java.util.Locale locale) {
			mLocale = locale;
		}

		public CharSequence filter(CharSequence source, int start, int end, Spanned dest, int dstart, int dend) {
			boolean lower = false;
			for (int i = start; i < end; i++) {
				char c = source.charAt(i);
				if (Character.isLowerCase(c) || Character.isTitleCase(c)) {
					lower = true;
					break;
				}
			}
			if (!lower)
				return null; // keep original
			String part = source.subSequence(start, end).toString();
			String upper = mLocale != null ? part.toUpperCase(mLocale) : part.toUpperCase();
			return upper;
		}
	}
}
