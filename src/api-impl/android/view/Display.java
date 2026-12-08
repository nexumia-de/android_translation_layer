package android.view;

import android.atl.annotation.Export;
import android.graphics.Point;
import android.graphics.Rect;
import android.util.DisplayMetrics;

@Export
public final class Display {

	/* the app window's size in logical pixels: -w/-h, or the monitor's size; follows the window when it is resized */
	public static int window_width = 960;
	public static int window_height = 540;
	/* the density scale (DisplayMetrics.density), set by main from the output's scale: the window's
	 * size in the app's pixels is window_width/height times this */
	public static float scale = 1;

	public static int pixelWidth() {
		return Math.round(window_width * scale);
	}

	public static int pixelHeight() {
		return Math.round(window_height * scale);
	}

	/* whether -w/-h gave the size; only then do apps this one installs get it */
	public static boolean window_size_explicit = false;

	/* -w/-h for apps this one installs, 0 when the size only followed the monitor */
	public static int explicitWidth() {
		return window_size_explicit ? window_width : 0;
	}

	public static int explicitHeight() {
		return window_size_explicit ? window_height : 0;
	}

	// FIXME: what do we return here?
	// we don't want to hardcode this stuff, but at the same time the apps can cache it
	public void getMetrics(DisplayMetrics outMetrics) {
		outMetrics.setToDefaults();
	}

	public void getRealMetrics(DisplayMetrics outMetrics) {
		getMetrics(outMetrics); // probably?
	}

	public int getWidth() {
		return pixelWidth();
	}

	public int getHeight() {
		return pixelHeight();
	}

	public int getRawWidth() {
		return pixelWidth(); // what's the difference?
	}

	public int getRawHeight() {
		return pixelHeight(); // what's the difference?
	}

	/* ROTATION_90 while ATL shows the app turned for landscape (Activity.setRequestedOrientation) */
	public static int rotation = 0;

	public int getRotation() {
		return rotation;
	}

	public float getRefreshRate() {
		return 60; // FIXME
	}

	public long getAppVsyncOffsetNanos() {
		return 0; // what else would we return here?
	}

	public int getDisplayId() {
		return 0;
	}

	public long getPresentationDeadlineNanos() {
		return 0; // what else...
	}

	public void getSize(Point size) {
		size.set(getWidth(), getHeight());
	}

	public void getRealSize(Point size) {
		getSize(size);
	}

	public void getRectSize(Rect rect) {
		rect.set(0, 0, getWidth(), getHeight());
	}

	public RoundedCorner getRoundedCorner(int position) {
		return null;
	}

	public static final int STATE_UNKNOWN = 0;
	public static final int STATE_OFF = 1;
	public static final int STATE_ON = 2;

	public int getState() {
		return STATE_ON;
	}

	public boolean isHdr() {
		return false;
	}

	public DisplayCutout getCutout() {
		return DisplayCutout.NO_CUTOUT;
	}

	public Display.Mode getMode() {
		return new Display.Mode();
	}

	public static final class Mode {

		public int getPhysicalWidth() {
			return pixelWidth();
		}

		public int getPhysicalHeight() {
			return pixelHeight();
		}

		public int getModeId() {
			return 1;
		}

		public float getRefreshRate() {
			return 60;
		}

		public float[] getAlternativeRefreshRates() {
			return new float[0];
		}
	}

	public static final int DEFAULT_DISPLAY = 0;

	public boolean isValid() {
		return true;
	}

	public String getName() {
		return "Built-in Screen";
	}

	public int getFlags() {
		return 0;
	}

	public float[] getSupportedRefreshRates() {
		return new float[] {getRefreshRate()};
	}

	public HdrCapabilities getHdrCapabilities() {
		return new HdrCapabilities();
	}

	public static final class HdrCapabilities {
		public static final int HDR_TYPE_DOLBY_VISION = 1;
		public static final int HDR_TYPE_HDR10 = 2;
		public static final int HDR_TYPE_HLG = 3;
		public static final int HDR_TYPE_HDR10_PLUS = 4;
		public static final float INVALID_LUMINANCE = -1;

		public int[] getSupportedHdrTypes() {
			return new int[0];
		}

		public float getDesiredMaxLuminance() {
			return INVALID_LUMINANCE;
		}

		public float getDesiredMaxAverageLuminance() {
			return INVALID_LUMINANCE;
		}

		public float getDesiredMinLuminance() {
			return INVALID_LUMINANCE;
		}
	}

	public Mode[] getSupportedModes() {
		return new Mode[] {getMode()};
	}

	/* an SDR display without a wide colour gamut */
	public boolean isWideColorGamut() { return false; }

	public android.graphics.ColorSpace getPreferredWideGamutColorSpace() { return null; }

	public boolean isHdrSdrRatioAvailable() { return false; }

	public float getHdrSdrRatio() { return 1.0f; }

	public void registerHdrSdrRatioChangedListener(java.util.concurrent.Executor executor, java.util.function.Consumer<Display> listener) {}

	public void unregisterHdrSdrRatioChangedListener(java.util.function.Consumer<Display> listener) {}
}
