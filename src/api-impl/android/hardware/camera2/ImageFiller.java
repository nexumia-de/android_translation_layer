package android.hardware.camera2;

import android.graphics.ImageFormat;
import android.graphics.PixelFormat;
import android.media.ImageReader;
import java.nio.ByteBuffer;

/* a frame as an image of an ImageReader */
final class ImageFiller {
	private ImageFiller() {}

	static boolean fill(ImageReader reader, long frame, long timestamp) {
		int width = reader.getWidth();
		int height = reader.getHeight();
		int format = reader.getImageFormat();
		if (format == ImageFormat.YUV_420_888) {
			int chromaWidth = (width + 1) / 2;
			int chromaHeight = (height + 1) / 2;
			ImageReader.AtlImage image = reader.atlDequeue(new int[] {width * height, chromaWidth * chromaHeight, chromaWidth * chromaHeight},
			                                               new int[] {width, chromaWidth, chromaWidth}, new int[] {1, 1, 1});
			if (image == null)
				return false;
			ByteBuffer[] planes = image.atlBuffers();
			if (!AtlCameraNative.nativeYuv(frame, width, height, planes[0], planes[1], planes[2]))
				return false;
			reader.atlQueue(image, timestamp);
			return true;
		}
		if (format == PixelFormat.RGBA_8888) {
			ImageReader.AtlImage image = reader.atlDequeue(new int[] {width * height * 4}, new int[] {width * 4}, new int[] {4});
			if (image == null || !AtlCameraNative.nativeRgba(frame, width, height, image.atlBuffers()[0]))
				return false;
			reader.atlQueue(image, timestamp);
			return true;
		}
		if (format == ImageFormat.PRIVATE) {
			ImageReader.AtlImage image = reader.atlDequeue(new int[0], new int[0], new int[0]);
			if (image == null)
				return false;
			reader.atlQueue(image, timestamp);
			return true;
		}
		return false;
	}
}
