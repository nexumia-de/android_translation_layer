package de.nexumia.atl.conformance;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.test.AndroidTestCase;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/** Bitmap pixels from colour arrays and buffers keep their colours; a compressed bitmap can be read back. */
public class BitmapPixelsTest extends AndroidTestCase {

	private static final int[] COLORS = {Color.RED, Color.GREEN, Color.BLUE, Color.WHITE};

	public void testCreateFromColors() {
		Bitmap bitmap = Bitmap.createBitmap(COLORS, 2, 2, Bitmap.Config.ARGB_8888);
		assertEquals(Color.RED, bitmap.getPixel(0, 0));
		assertEquals(Color.GREEN, bitmap.getPixel(1, 0));
		assertEquals(Color.BLUE, bitmap.getPixel(0, 1));
		assertEquals(Color.WHITE, bitmap.getPixel(1, 1));
	}

	public void testSetPixels() {
		Bitmap bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
		bitmap.setPixels(COLORS, 0, 2, 0, 0, 2, 2);
		int[] pixels = new int[4];
		bitmap.getPixels(pixels, 0, 2, 0, 0, 2, 2);
		for (int i = 0; i < 4; i++)
			assertEquals("pixel " + i, COLORS[i], pixels[i]);
	}

	public void testCopyPixelsFromBuffer() {
		Bitmap bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
		bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(new byte[] {(byte)255, 0, 0, (byte)255}));
		assertEquals(Color.RED, bitmap.getPixel(0, 0));
	}

	public void testCompressJpegReadsBack() throws Exception {
		Bitmap bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
		bitmap.eraseColor(Color.RED);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out));
		byte[] data = out.toByteArray();
		assertEquals((byte)0xff, data[0]);
		assertEquals((byte)0xd8, data[1]);
		Bitmap decoded = BitmapFactory.decodeByteArray(data, 0, data.length);
		assertNotNull(decoded);
		assertEquals(16, decoded.getWidth());
		assertEquals(16, decoded.getHeight());
		int pixel = decoded.getPixel(8, 8);
		assertTrue("red " + Integer.toHexString(pixel), Color.red(pixel) > 200 && Color.blue(pixel) < 60 && Color.green(pixel) < 60);
	}

	public void testCompressWebpReadsBack() throws Exception {
		Bitmap bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
		bitmap.eraseColor(Color.BLUE);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		assertTrue(bitmap.compress(Bitmap.CompressFormat.WEBP, 100, out));
		byte[] data = out.toByteArray();
		Bitmap decoded = BitmapFactory.decodeByteArray(data, 0, data.length);
		assertNotNull(decoded);
		assertEquals(16, decoded.getWidth());
		int pixel = decoded.getPixel(8, 8);
		assertTrue("blue " + Integer.toHexString(pixel), Color.blue(pixel) > 200 && Color.red(pixel) < 60);
	}
}
