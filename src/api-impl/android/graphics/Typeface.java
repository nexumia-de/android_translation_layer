package android.graphics;

import android.atl.ATLPaths;
import android.content.res.AssetManager;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

public class Typeface {

	// Style
	public static final int NORMAL = 0;
	public static final int BOLD = 1;
	public static final int ITALIC = 2;
	public static final int BOLD_ITALIC = 3;

	/**
	 * The default NORMAL typeface object
	 */
	public static final Typeface DEFAULT = new Typeface(null, NORMAL);
	/**
	 * The default BOLD typeface object. Note: this may be not actually be
	 * bold, depending on what fonts are installed. Call getStyle() to know
	 * for sure.
	 */
	public static final Typeface DEFAULT_BOLD = new Typeface(null, BOLD);
	/**
	 * The NORMAL style of the default sans serif typeface.
	 */
	public static final Typeface SANS_SERIF = new Typeface(null, NORMAL);
	/**
	 * The NORMAL style of the default serif typeface.
	 */
	public static final Typeface SERIF = new Typeface("serif", NORMAL);
	/**
	 * The NORMAL style of the default monospace typeface.
	 */
	public static final Typeface MONOSPACE = new Typeface("monospace", NORMAL);

	public long native_instance = 0; // directly accessed by androidx

	final String family; // fontconfig family, null for the default font
	private final int style;
	/* What fontconfig is asked for. Font files of one family ("Foo" regular, medium, bold) share
	 * the family name, so a typeface made from a file has to ask for that file's weight and slant. */
	final int weight;
	final boolean italic;
	/* weight and slant of the font the typeface started from; bold adds 300 to it, as on Android */
	private final int baseWeight;
	private final boolean baseItalic;

	public Typeface() {
		this(null, NORMAL);
	}

	private Typeface(String family, int style) {
		this(family, style, (style & BOLD) != 0 ? 700 : 400, (style & ITALIC) != 0, 400, false);
	}

	private Typeface(String family, int style, int weight, boolean italic, int baseWeight, boolean baseItalic) {
		StackTraceElement[] st = new Throwable().getStackTrace(); System.out.println("FONTDBG new@" + System.identityHashCode(this) + " " + family + " style=" + style + " w=" + weight + " by " + (st.length > 3 ? st[2] + " < " + st[3] + (st.length > 4 ? " < " + st[4] : "") : ""));
		this.family = family;
		this.style = style;
		this.weight = weight;
		this.italic = italic;
		this.baseWeight = baseWeight;
		this.baseItalic = baseItalic;
	}

	/* fills weightAndItalic with the file's OpenType weight and 1 for an italic or oblique font */
	private static native String nativeAddFontFile(String path, boolean onMainThread, int[] weightAndItalic);

	/* fontconfig needs a file, and the bytes of an app's font are often not one */
	static Typeface fromStream(InputStream stream) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		byte[] buffer = new byte[16384];
		int count;
		while ((count = stream.read(buffer)) > 0)
			bytes.write(buffer, 0, count);
		stream.close();
		return fromBytes(bytes.toByteArray());
	}

	static Typeface fromBytes(byte[] font) throws IOException {
		File dir = new File(ATLPaths.app_data_dir_base, "_fonts_");
		dir.mkdirs();
		File file = new File(dir, font.length + "-" + Integer.toHexString(Arrays.hashCode(font)) + ".font");
		if (!file.isFile()) {
			File part = File.createTempFile("font", null, dir);
			try (FileOutputStream out = new FileOutputStream(part)) {
				out.write(font);
			}
			part.renameTo(file);
		}
		return fromFile(file.getPath());
	}

	/** @hide for Resources.getFont */
	public static Typeface createFromResourceStream(InputStream stream) throws IOException {
		return fromStream(stream);
	}

	private static Typeface fromFile(String path) {
		int[] weightAndItalic = {400, 0};
		String family = nativeAddFontFile(path, Looper.myLooper() == Looper.getMainLooper(), weightAndItalic);
		if (family == null)
			return DEFAULT;
		int weight = weightAndItalic[0];
		boolean italic = weightAndItalic[1] != 0;
		System.out.println("FONTDBG fromFile " + path + " " + family + " w=" + weight + " i=" + italic);
		return new Typeface(family, (weight >= 600 ? BOLD : NORMAL) | (italic ? ITALIC : NORMAL), weight, italic, weight, italic);
	}

	public static Typeface createFromAsset(AssetManager mgr, String path) {
		try {
			return fromStream(mgr.open(path));
		} catch (IOException e) {
			e.printStackTrace();
			return DEFAULT;
		}
	}

	public static Typeface create(String family_name, int style) {
		boolean known = "serif".equals(family_name) || "monospace".equals(family_name);
		return new Typeface(known ? family_name : null, style);
	}

	public static Typeface create(Typeface typeface, int style) {
		if (typeface == null)
			typeface = DEFAULT;
		if (typeface.style == style)
			return typeface;
		int weight = (style & BOLD) != 0 ? Math.min(typeface.baseWeight + 300, 1000) : typeface.baseWeight;
		return new Typeface(typeface.family, style, weight, typeface.baseItalic || (style & ITALIC) != 0, typeface.baseWeight, typeface.baseItalic);
	}

	/* fontconfig picks the family's font closest to the weight */
	public static Typeface create(Typeface family, int weight, boolean italic) {
		if (family == null)
			family = DEFAULT;
		weight = Math.max(1, Math.min(weight, 1000));
		italic |= family.baseItalic;
		if (family.weight == weight && family.italic == italic)
			return family;
		return new Typeface(family.family, (weight >= 600 ? BOLD : NORMAL) | (italic ? ITALIC : NORMAL), weight, italic, family.baseWeight, family.baseItalic);
	}

	public int getWeight() {
		return weight;
	}

	/* fontconfig reads the file later, but AndroidX deletes its temporary font file right after this */
	public static Typeface createFromFile(String path) {
		try {
			return fromStream(new FileInputStream(path));
		} catch (IOException e) {
			e.printStackTrace();
			return DEFAULT;
		}
	}

	public static Typeface createFromFile(File file) {
		return createFromFile(file.getPath());
	}

	public String getFamily() {
		return family;
	}

	public int getStyle() {
		return style;
	}

	public final boolean isBold() {
		return (style & BOLD) != 0;
	}

	public final boolean isItalic() {
		return (style & ITALIC) != 0;
	}

	/** @hide whether an italic font is drawn: the style, or a font file that is italic itself */
	public boolean isItalicFont() {
		return italic;
	}

	public static Typeface defaultFromStyle(int style) {
		return create((String)null, style);
	}

	public static Typeface createFromFamiliesWithDefault(FontFamily[] families) {
		for (FontFamily family : families) {
			if (family.typeface != null)
				return family.typeface;
		}
		return DEFAULT;
	}

	public static Typeface createFromFamiliesWithDefault(FontFamily[] families, int dummy1, int dummy2) {
		return createFromFamiliesWithDefault(families);
	}

	/* AndroidX's TypefaceCompatApi26Impl needs this signature of API 28, or it copies every font
	 * to a temporary file; weight and italic are -1 to take them from the font */
	public static Typeface createFromFamiliesWithDefault(FontFamily[] families, String fallbackName, int weight, int italic) {
		Typeface typeface = createFromFamiliesWithDefault(families);
		if (weight == -1 && italic == -1)
			return typeface;
		return create(typeface, weight != -1 ? weight : typeface.weight, italic != -1 ? italic == 1 : typeface.italic);
	}

	/* API 29: the family's font closest to the style; fallbacks are left to fontconfig */
	public static final class CustomFallbackBuilder {
		private final android.graphics.fonts.FontFamily family;
		private android.graphics.fonts.FontStyle style = new android.graphics.fonts.FontStyle();

		public CustomFallbackBuilder(android.graphics.fonts.FontFamily family) {
			this.family = family;
		}

		public CustomFallbackBuilder setStyle(android.graphics.fonts.FontStyle style) {
			this.style = style;
			return this;
		}

		public CustomFallbackBuilder setSystemFallback(String familyName) {
			return this;
		}

		public CustomFallbackBuilder addCustomFallback(android.graphics.fonts.FontFamily family) {
			return this;
		}

		public Typeface build() {
			android.graphics.fonts.Font best = null;
			int bestDistance = Integer.MAX_VALUE;
			for (int i = 0; i < family.getSize(); i++) {
				android.graphics.fonts.FontStyle fontStyle = family.getFont(i).getStyle();
				int distance = Math.abs(fontStyle.getWeight() - style.getWeight()) / 100 + (fontStyle.getSlant() != style.getSlant() ? 10 : 0);
				if (distance < bestDistance) {
					best = family.getFont(i);
					bestDistance = distance;
				}
			}
			return create(best.getTypeface(), style.getWeight(), style.getSlant() == android.graphics.fonts.FontStyle.FONT_SLANT_ITALIC);
		}
	}

	public static class Builder {
		private final Typeface typeface;
		private int weight = -1;
		private int italic = -1;

		public Builder(AssetManager mgr, String path) {
			typeface = createFromAsset(mgr, path);
		}

		public Builder(File path) {
			typeface = createFromFile(path);
		}

		public Builder(String path) {
			typeface = createFromFile(path);
		}

		public Builder(java.io.FileDescriptor fd) {
			typeface = createFromFile("/proc/self/fd/" + fd.getInt$());
		}

		// variable font axes are not applied; the font's default instance is used
		public Builder setFontVariationSettings(String settings) {
			return this;
		}

		public Builder setFontVariationSettings(android.graphics.fonts.FontVariationAxis[] axes) {
			return this;
		}

		public Builder setWeight(int weight) {
			this.weight = weight;
			return this;
		}

		public Builder setItalic(boolean italic) {
			this.italic = italic ? 1 : 0;
			return this;
		}

		public Builder setTtcIndex(int ttcIndex) {
			return this;
		}

		public Builder setFallback(String familyName) {
			return this;
		}

		public Typeface build() {
			if (typeface == null || (weight < 0 && italic < 0))
				return typeface;
			return create(typeface, weight < 0 ? typeface.weight : weight, italic < 0 ? typeface.italic : italic == 1);
		}
	}
}
