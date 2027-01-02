package android.util;

public class Size {

	private int width;
	private int height;

	public Size(int width, int height) {
		this.width = width;
		this.height = height;
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Size && ((Size)other).width == width && ((Size)other).height == height;
	}

	@Override
	public int hashCode() {
		return height ^ ((width << (Integer.SIZE / 2)) | (width >>> (Integer.SIZE / 2)));
	}

	@Override
	public String toString() {
		return width + "x" + height;
	}

	public static Size parseSize(String string) {
		int separator = string.indexOf('*');
		if (separator < 0)
			separator = string.indexOf('x');
		if (separator < 0)
			throw new NumberFormatException("invalid Size: " + string);
		return new Size(Integer.parseInt(string.substring(0, separator)), Integer.parseInt(string.substring(separator + 1)));
	}
}
