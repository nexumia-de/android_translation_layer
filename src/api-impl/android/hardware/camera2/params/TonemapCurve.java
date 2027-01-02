package android.hardware.camera2.params;

public final class TonemapCurve {
	public static final int CHANNEL_RED = 0;
	public static final int CHANNEL_GREEN = 1;
	public static final int CHANNEL_BLUE = 2;

	private final float[][] curves;

	public TonemapCurve(float[] red, float[] green, float[] blue) {
		curves = new float[][] {red.clone(), green.clone(), blue.clone()};
	}

	public int getPointCount(int colorChannel) {
		return curves[colorChannel].length / 2;
	}
}
