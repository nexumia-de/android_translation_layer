package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.test.AndroidTestCase;
import android.widget.ImageView;

/** ImageView.setImageBitmap: the bitmap is the view's drawable. */
public class ImageViewBitmapTest extends AndroidTestCase {

	public void testBitmapBecomesDrawable() {
		ImageView view = new ImageView(getContext());
		assertNull(view.getDrawable());
		Bitmap bitmap = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888);
		bitmap.setDensity(getContext().getResources().getDisplayMetrics().densityDpi);
		view.setImageBitmap(bitmap);
		assertTrue(view.getDrawable() instanceof BitmapDrawable);
		assertSame(bitmap, ((BitmapDrawable)view.getDrawable()).getBitmap());
		assertEquals(8, view.getDrawable().getIntrinsicWidth());
		assertEquals(4, view.getDrawable().getIntrinsicHeight());
	}
}
