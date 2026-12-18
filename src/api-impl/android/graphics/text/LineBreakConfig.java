package android.graphics.text;

import java.util.Objects;

/* API 33; Pango breaks lines in ATL, the configuration is kept but not used */
public final class LineBreakConfig {
	public static final int LINE_BREAK_STYLE_NONE = 0;
	public static final int LINE_BREAK_STYLE_LOOSE = 1;
	public static final int LINE_BREAK_STYLE_NORMAL = 2;
	public static final int LINE_BREAK_STYLE_STRICT = 3;
	public static final int LINE_BREAK_STYLE_UNSPECIFIED = -1;
	public static final int LINE_BREAK_WORD_STYLE_NONE = 0;
	public static final int LINE_BREAK_WORD_STYLE_PHRASE = 1;
	public static final int LINE_BREAK_WORD_STYLE_AUTO = 2;
	public static final int LINE_BREAK_WORD_STYLE_UNSPECIFIED = -1;

	private final int lineBreakStyle;
	private final int lineBreakWordStyle;

	private LineBreakConfig(int lineBreakStyle, int lineBreakWordStyle) {
		this.lineBreakStyle = lineBreakStyle;
		this.lineBreakWordStyle = lineBreakWordStyle;
	}

	public int getLineBreakStyle() {
		return lineBreakStyle;
	}

	public int getLineBreakWordStyle() {
		return lineBreakWordStyle;
	}

	public static LineBreakConfig getLineBreakConfig(int lineBreakStyle, int lineBreakWordStyle) {
		return new LineBreakConfig(lineBreakStyle, lineBreakWordStyle);
	}

	@Override
	public boolean equals(Object o) {
		if (!(o instanceof LineBreakConfig))
			return false;
		LineBreakConfig other = (LineBreakConfig)o;
		return lineBreakStyle == other.lineBreakStyle && lineBreakWordStyle == other.lineBreakWordStyle;
	}

	@Override
	public int hashCode() {
		return Objects.hash(lineBreakStyle, lineBreakWordStyle);
	}

	public static final class Builder {
		private int lineBreakStyle = LINE_BREAK_STYLE_NONE;
		private int lineBreakWordStyle = LINE_BREAK_WORD_STYLE_NONE;

		public Builder() {}

		public Builder setLineBreakStyle(int lineBreakStyle) {
			this.lineBreakStyle = lineBreakStyle;
			return this;
		}

		public Builder setLineBreakWordStyle(int lineBreakWordStyle) {
			this.lineBreakWordStyle = lineBreakWordStyle;
			return this;
		}

		public LineBreakConfig build() {
			return new LineBreakConfig(lineBreakStyle, lineBreakWordStyle);
		}
	}
}
