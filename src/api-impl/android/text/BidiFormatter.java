package android.text;

public class BidiFormatter {

	public static BidiFormatter getInstance() {
		return new BidiFormatter();
	}

	public static BidiFormatter getInstance(boolean rtlContext) {
		return new BidiFormatter();
	}

	public static BidiFormatter getInstance(java.util.Locale locale) {
		return new BidiFormatter();
	}

	public String unicodeWrap(String source) {
		return source;
	}
}
