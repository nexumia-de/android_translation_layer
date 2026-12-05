package android.text;

/**
 * AndroidCharacter exposes some text properties that are not easily accessed in java.lang.Character.
 * Implemented with ICU (java.lang.Character / android.icu) instead of AOSP's native code.
 */
public class AndroidCharacter {
	public static final int EAST_ASIAN_WIDTH_NEUTRAL = 0;
	public static final int EAST_ASIAN_WIDTH_AMBIGUOUS = 1;
	public static final int EAST_ASIAN_WIDTH_HALF_WIDTH = 2;
	public static final int EAST_ASIAN_WIDTH_FULL_WIDTH = 3;
	public static final int EAST_ASIAN_WIDTH_NARROW = 4;
	public static final int EAST_ASIAN_WIDTH_WIDE = 5;

	public static void getDirectionalities(char[] src, byte[] dest, int count) {
		for (int i = 0; i < count; i++) {
			if (Character.isHighSurrogate(src[i]) && i + 1 < count && Character.isLowSurrogate(src[i + 1])) {
				int cp = Character.toCodePoint(src[i], src[i + 1]);
				dest[i] = dest[i + 1] = Character.getDirectionality(cp);
				i++;
			} else {
				dest[i] = Character.getDirectionality(src[i]);
			}
		}
	}

	public static int getEastAsianWidth(char input) {
		int w = android.icu.lang.UCharacter.getIntPropertyValue(input, android.icu.lang.UProperty.EAST_ASIAN_WIDTH);
		switch (w) {
			case android.icu.lang.UCharacter.EastAsianWidth.AMBIGUOUS:
				return EAST_ASIAN_WIDTH_AMBIGUOUS;
			case android.icu.lang.UCharacter.EastAsianWidth.HALFWIDTH:
				return EAST_ASIAN_WIDTH_HALF_WIDTH;
			case android.icu.lang.UCharacter.EastAsianWidth.FULLWIDTH:
				return EAST_ASIAN_WIDTH_FULL_WIDTH;
			case android.icu.lang.UCharacter.EastAsianWidth.NARROW:
				return EAST_ASIAN_WIDTH_NARROW;
			case android.icu.lang.UCharacter.EastAsianWidth.WIDE:
				return EAST_ASIAN_WIDTH_WIDE;
			default:
				return EAST_ASIAN_WIDTH_NEUTRAL;
		}
	}

	public static void getEastAsianWidths(char[] src, int start, int count, byte[] dest) {
		for (int i = 0; i < count; i++)
			dest[i] = (byte)getEastAsianWidth(src[start + i]);
	}

	public static boolean mirror(char[] text, int start, int count) {
		boolean changed = false;
		for (int i = start; i < start + count; i++) {
			char m = getMirror(text[i]);
			if (m != text[i]) {
				text[i] = m;
				changed = true;
			}
		}
		return changed;
	}

	public static char getMirror(char ch) {
		int m = android.icu.lang.UCharacter.getMirror(ch);
		return m <= 0xffff ? (char)m : ch;
	}
}
