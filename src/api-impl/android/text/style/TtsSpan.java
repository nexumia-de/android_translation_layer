package android.text.style;

import android.os.PersistableBundle;
import android.text.ParcelableSpan;

/* Text-to-speech hints; ATL has no screen reader, so the span only carries its data. */
public class TtsSpan implements ParcelableSpan {
	public static final String TYPE_TEXT = "android.type.text";
	public static final String TYPE_CARDINAL = "android.type.cardinal";
	public static final String TYPE_ORDINAL = "android.type.ordinal";
	public static final String TYPE_DECIMAL = "android.type.decimal";
	public static final String TYPE_FRACTION = "android.type.fraction";
	public static final String TYPE_MEASURE = "android.type.measure";
	public static final String TYPE_TIME = "android.type.time";
	public static final String TYPE_DATE = "android.type.date";
	public static final String TYPE_TELEPHONE = "android.type.telephone";
	public static final String TYPE_ELECTRONIC = "android.type.electronic";
	public static final String TYPE_MONEY = "android.type.money";
	public static final String TYPE_DIGITS = "android.type.digits";
	public static final String TYPE_VERBATIM = "android.type.verbatim";
	public static final String ARG_TEXT = "android.arg.text";
	public static final String ARG_NUMBER = "android.arg.number";
	public static final String ARG_VERBATIM = "android.arg.verbatim";

	private final String type;
	private final PersistableBundle args;

	public TtsSpan(String type, PersistableBundle args) {
		this.type = type;
		this.args = args != null ? args : new PersistableBundle();
	}

	public String getType() {
		return type;
	}

	public PersistableBundle getArgs() {
		return args;
	}

	public static class Builder<C extends Builder<?>> {
		private final String type;
		private final PersistableBundle args = new PersistableBundle();

		public Builder(String type) {
			this.type = type;
		}

		public TtsSpan build() {
			return new TtsSpan(type, args);
		}

		@SuppressWarnings("unchecked")
		public C setStringArgument(String arg, String value) {
			args.putString(arg, value);
			return (C)this;
		}

		@SuppressWarnings("unchecked")
		public C setIntArgument(String arg, int value) {
			args.putInt(arg, value);
			return (C)this;
		}

		@SuppressWarnings("unchecked")
		public C setLongArgument(String arg, long value) {
			args.putLong(arg, value);
			return (C)this;
		}
	}

	public static class SemioticClassBuilder<C extends SemioticClassBuilder<?>> extends Builder<C> {
		public SemioticClassBuilder(String type) {
			super(type);
		}
	}

	public static class TextBuilder extends SemioticClassBuilder<TextBuilder> {
		public TextBuilder() {
			super(TYPE_TEXT);
		}

		public TextBuilder(String text) {
			this();
			setText(text);
		}

		public TextBuilder setText(String text) {
			return setStringArgument(ARG_TEXT, text);
		}
	}

	public static class VerbatimBuilder extends SemioticClassBuilder<VerbatimBuilder> {
		public VerbatimBuilder() {
			super(TYPE_VERBATIM);
		}

		public VerbatimBuilder(String verbatim) {
			this();
			setVerbatim(verbatim);
		}

		public VerbatimBuilder setVerbatim(String verbatim) {
			return setStringArgument(ARG_VERBATIM, verbatim);
		}
	}
}
