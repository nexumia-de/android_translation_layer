package android.view;

import android.graphics.SurfaceTexture;
import android.media.ImageReader;
import android.util.Size;

public class Surface {
	public long widget;
	private SurfaceTexture surfaceTexture;
	private ImageReader imageReader;
	/* SurfaceHolder.setFixedSize() */
	private Size fixedSize;

	public Surface() {}

	public Surface(SurfaceTexture surfaceTexture) {
		widget = surfaceTexture.widget;
		this.surfaceTexture = surfaceTexture;
	}

	/** ATL: ImageReader.getSurface() */
	public Surface(ImageReader imageReader) {
		this.imageReader = imageReader;
	}

	public boolean isValid() {
		if (imageReader != null)
			return !imageReader.atlClosed();
		if (surfaceTexture != null)
			return !surfaceTexture.isReleased();
		return widget != 0;
	}

	public void release() {
		widget = 0;
		surfaceTexture = null;
		imageReader = null;
	}

	/** ATL */
	public ImageReader atlImageReader() {
		return imageReader;
	}

	/** ATL: the size the app asked buffers of, null: the view's */
	public Size atlBufferSize() {
		return surfaceTexture != null ? surfaceTexture.atlBufferSize() : fixedSize;
	}

	void atlSetFixedSize(Size size) {
		fixedSize = size;
	}

	public void setFrameRate(float frameRate, int compatibility) {}

	public void setFrameRate(float frameRate, int compatibility, int changeFrameRateStrategy) {}
}
