package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.test.AndroidTestCase;
import android.util.DisplayMetrics;

/** The density of bitmaps an app makes, and the size a BitmapDrawable gives them. */
public class BitmapDensityTest extends AndroidTestCase {

	private int screenDensity() {
		return getContext().getResources().getDisplayMetrics().densityDpi;
	}

	public void testNewBitmapHasScreenDensity() {
		Bitmap bitmap = Bitmap.createBitmap(48, 24, Bitmap.Config.ARGB_8888);
		assertEquals(screenDensity(), bitmap.getDensity());
	}

	public void testDrawableOfNewBitmapHasItsPixelSize() {
		Bitmap bitmap = Bitmap.createBitmap(48, 24, Bitmap.Config.ARGB_8888);
		BitmapDrawable drawable = new BitmapDrawable(getContext().getResources(), bitmap);
		assertEquals(48, drawable.getIntrinsicWidth());
		assertEquals(24, drawable.getIntrinsicHeight());
	}

	public void testMetricsGiveDensity() {
		DisplayMetrics metrics = new DisplayMetrics();
		metrics.densityDpi = 320;
		assertEquals(320, Bitmap.createBitmap(metrics, 8, 8, Bitmap.Config.ARGB_8888).getDensity());
	}

	public void testDerivedBitmapsKeepDensity() {
		Bitmap bitmap = Bitmap.createBitmap(48, 24, Bitmap.Config.ARGB_8888);
		bitmap.setDensity(240);
		assertEquals(240, Bitmap.createScaledBitmap(bitmap, 12, 6, true).getDensity());
		assertEquals(240, Bitmap.createBitmap(bitmap, 0, 0, 10, 10).getDensity());
		assertEquals(240, bitmap.copy(Bitmap.Config.ARGB_8888, true).getDensity());
	}

	public void testDrawableScalesToScreenDensity() {
		Bitmap bitmap = Bitmap.createBitmap(48, 24, Bitmap.Config.ARGB_8888);
		bitmap.setDensity(screenDensity() * 2);
		BitmapDrawable drawable = new BitmapDrawable(getContext().getResources(), bitmap);
		assertEquals(24, drawable.getIntrinsicWidth());
		assertEquals(12, drawable.getIntrinsicHeight());
	}
}
