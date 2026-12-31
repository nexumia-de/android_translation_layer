package android.text.util;

import android.text.Spannable;
import android.text.Spanned;
import android.text.style.URLSpan;
import android.util.Patterns;
import android.widget.TextView;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Linkify {

	public static final int WEB_URLS = 0x01;
	public static final int EMAIL_ADDRESSES = 0x02;
	public static final int PHONE_NUMBERS = 0x04;
	public static final int MAP_ADDRESSES = 0x08;
	public static final int ALL = WEB_URLS | EMAIL_ADDRESSES | PHONE_NUMBERS | MAP_ADDRESSES;

	/* a phone number has at least this many digits (AOSP Linkify.PHONE_NUMBER_MINIMUM_DIGITS) */
	private static final int PHONE_NUMBER_MINIMUM_DIGITS = 5;

	/** Rejects a web address that directly follows an '@' (the domain of an e-mail address). */
	public static final MatchFilter sUrlMatchFilter = new MatchFilter() {
		@Override
		public final boolean acceptMatch(CharSequence s, int start, int end) {
			if (start == 0)
				return true;
			return s.charAt(start - 1) != '@';
		}
	};

	/** Rejects a match with fewer than 5 digits. */
	public static final MatchFilter sPhoneNumberMatchFilter = new MatchFilter() {
		@Override
		public final boolean acceptMatch(CharSequence s, int start, int end) {
			int digitCount = 0;
			for (int i = start; i < end; i++) {
				if (Character.isDigit(s.charAt(i))) {
					digitCount++;
					if (digitCount >= PHONE_NUMBER_MINIMUM_DIGITS)
						return true;
				}
			}
			return false;
		}
	};

	/** Keeps the digits and '+' of the match. */
	public static final TransformFilter sPhoneNumberTransformFilter = new TransformFilter() {
		@Override
		public final String transformUrl(final Matcher match, String url) {
			return Patterns.digitsAndPlusOnly(match);
		}
	};

	public interface MatchFilter {
		boolean acceptMatch(CharSequence s, int start, int end);
	}

	public interface TransformFilter {
		String transformUrl(final Matcher match, String url);
	}

	public static final boolean addLinks(Spannable text, int mask) { return true; }
	public static final boolean addLinks(TextView text, int mask) { return true; }

	public static final void addLinks(TextView text, Pattern pattern, String scheme) {
		addLinks(text, pattern, scheme, null, null, null);
	}

	public static final void addLinks(TextView text, Pattern pattern, String scheme, MatchFilter matchFilter, TransformFilter transformFilter) {
		addLinks(text, pattern, scheme, null, matchFilter, transformFilter);
	}

	public static final void addLinks(TextView text, Pattern pattern, String defaultScheme, String[] schemes, MatchFilter matchFilter, TransformFilter transformFilter) {
		CharSequence t = text.getText();
		/* a text that is no Spannable cannot take the spans; Android copies it into a SpannableString
		 * and sets it again, which is left out here */
		if (t instanceof Spannable)
			addLinks((Spannable)t, pattern, defaultScheme, schemes, matchFilter, transformFilter);
	}

	public static final boolean addLinks(Spannable text, Pattern pattern, String scheme) {
		return addLinks(text, pattern, scheme, null, null, null);
	}

	public static final boolean addLinks(Spannable spannable, Pattern pattern, String scheme, MatchFilter matchFilter, TransformFilter transformFilter) {
		return addLinks(spannable, pattern, scheme, null, matchFilter, transformFilter);
	}

	public static final boolean addLinks(Spannable spannable, Pattern pattern, String defaultScheme, String[] schemes, MatchFilter matchFilter, TransformFilter transformFilter) {
		if (defaultScheme == null)
			defaultScheme = "";
		if (schemes == null)
			schemes = new String[0];
		String[] prefixes = new String[schemes.length + 1];
		prefixes[0] = defaultScheme.toLowerCase(Locale.ROOT);
		for (int i = 0; i < schemes.length; i++)
			prefixes[i + 1] = (schemes[i] == null) ? "" : schemes[i].toLowerCase(Locale.ROOT);

		boolean hasMatches = false;
		Matcher m = pattern.matcher(spannable);
		while (m.find()) {
			int start = m.start();
			int end = m.end();
			if (matchFilter != null && !matchFilter.acceptMatch(spannable, start, end))
				continue;
			String url = makeUrl(m.group(0), prefixes, m, transformFilter);
			spannable.setSpan(new URLSpan(url), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			hasMatches = true;
		}
		return hasMatches;
	}

	/* the transformed match, with the first scheme in front unless it starts with one of the
	 * schemes; a scheme in other capitals is replaced by its lower-case form */
	private static String makeUrl(String url, String[] prefixes, Matcher matcher, TransformFilter filter) {
		if (filter != null)
			url = filter.transformUrl(matcher, url);

		for (String prefix : prefixes) {
			if (url.regionMatches(true, 0, prefix, 0, prefix.length())) {
				if (!url.regionMatches(false, 0, prefix, 0, prefix.length()))
					url = prefix + url.substring(prefix.length());
				return url;
			}
		}
		return prefixes[0] + url;
	}
}
