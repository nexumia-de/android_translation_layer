package android.media;

public class ExifInterface {

	public static final int ORIENTATION_UNDEFINED = 0;
	public static final int ORIENTATION_NORMAL = 1;
	public static final String TAG_ORIENTATION = "Orientation";

	public ExifInterface(String filename) {}

	public ExifInterface(java.io.InputStream inputStream) {}

	public ExifInterface(java.io.FileDescriptor fileDescriptor) {}

	public String getAttribute(String tag) {
		return null;
	}

	public int getAttributeInt(String tag, int defaultValue) {
		return defaultValue;
	}

	public double getAttributeDouble(String tag, double defaultValue) {
		return defaultValue;
	}

	public boolean hasThumbnail() {
		return false;
	}
}
