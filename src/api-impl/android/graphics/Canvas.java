package android.graphics;

import android.atl.GskCanvas;
import android.atl.annotation.Export;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public class Canvas {
	private static final float CLIP_OUT_LIMIT = 32768.0f;


	public static enum EdgeType {
		BW;
	}
	public static final int HAS_ALPHA_LAYER_SAVE_FLAG = (1 << 2);

	private Bitmap bitmap;
	private GskCanvas gsk_canvas;

	public Canvas() {
		if (!(this instanceof GskCanvas)) {
			gsk_canvas = new GskCanvas(0);
		}
	}

	public Canvas(Bitmap bmp) {
		this.bitmap = bmp;
		gsk_canvas = new GskCanvas(bmp.getSnapshot());
	}

	/**
	 * For View.draw: the view's widgets drawn into this canvas's bitmap at the canvas's current
	 * matrix and clip. GTK calls belong on the main thread; apps may draw a detached view on any.
	 * @return false if this canvas has no bitmap or the view could not be drawn
	 */
	public boolean atlDrawView(final View view) {
		if (bitmap == null || view.widget == 0)
			return false;
		if (Looper.myLooper() != Looper.getMainLooper()) {
			FutureTask<Boolean> task = new FutureTask<>(new Callable<Boolean>() {
				@Override
				public Boolean call() {
					return atlDrawView(view);
				}
			});
			new Handler(Looper.getMainLooper()).post(task);
			try {
				return task.get(5, TimeUnit.SECONDS);
			} catch (Exception e) {
				Log.w("Canvas", "could not draw " + view + " into a bitmap: " + e);
				return false;
			}
		}
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			return View.nativeDrawToSnapshot(view.widget, gsk_canvas.snapshot, view.getWidth(), view.getHeight());
		}
	}


	/* DEBUG ONLY (not for merge): ATL_DEBUG_SMALLCANVAS=1 logs the calls on canvases of small bitmaps */
	public static final boolean ATL_TRACE = System.getenv("ATL_DEBUG_SMALLCANVAS") != null;
	public static String atlDescribe(Object o) {
		if (o instanceof Paint) {
			Paint p = (Paint)o;
			return "Paint{c=" + Integer.toHexString(p.getColor()) + " " + p.getStyle() + " x=" + p.atlPorterDuffMode() + " cf=" + (p.getColorFilter() == null ? null : p.getColorFilter().getClass().getSimpleName()) + " sh=" + (p.getShader() == null ? null : p.getShader().getClass().getSimpleName()) + "}";
		}
		if (o instanceof Path) {
			RectF b = new RectF();
			((Path)o).computeBounds(b, true);
			return "Path{" + b.toShortString() + " " + ((Path)o).getFillType() + " @" + Integer.toHexString(System.identityHashCode(o)) + "}";
		}
		if (o instanceof Bitmap)
			return "Bitmap{" + ((Bitmap)o).getWidth() + "x" + ((Bitmap)o).getHeight() + " " + ((Bitmap)o).getConfig() + " @" + Integer.toHexString(System.identityHashCode(o)) + "}";
		return String.valueOf(o);
	}
	void atlTrace(String what, Object... args) {
		if (!ATL_TRACE || bitmap == null || bitmap.getWidth() > 150)
			return;
		StringBuilder sb = new StringBuilder("SMALLCANVAS " + Integer.toHexString(System.identityHashCode(bitmap)) + " " + bitmap.getWidth() + "x" + bitmap.getHeight() + " " + bitmap.getConfig() + " " + what + "(");
		for (Object a : args)
			sb.append(atlDescribe(a)).append(", ");
		System.out.println(sb.append(")").toString());
	}

	public int save() {
		atlTrace("save");
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			return gsk_canvas.save();
		}
	}
	public void restore() {
		atlTrace("restore");
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.restore();
		}
	}

	public int getSaveCount() {
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			return gsk_canvas.getSaveCount();
		}
	}

	// ---

	/**
	 * Draw the specified Rect using the specified paint. The rectangle will
	 * be filled or framed based on the Style in the paint.
	 *
	 * @param rect  The rect to be drawn
	 * @param paint The paint used to draw the rect
	 */
	public void drawRect(RectF r, Paint paint) {
		atlTrace("drawRect", r, paint);
		drawRect(r.left, r.top, r.right, r.bottom, paint);
	}

	/**
	 * Draw the specified Rect using the specified Paint. The rectangle
	 * will be filled or framed based on the Style in the paint.
	 *
	 * @param r        The rectangle to be drawn.
	 * @param paint    The paint used to draw the rectangle
	 */
	public void drawRect(Rect r, Paint paint) {
		atlTrace("drawRect", r, paint);
		drawRect(r.left, r.top, r.right, r.bottom, paint);
	}

	/**
	 * Draw the specified Rect using the specified paint. The rectangle will
	 * be filled or framed based on the Style in the paint.
	 *
	 * @param left   The left side of the rectangle to be drawn
	 * @param top    The top side of the rectangle to be drawn
	 * @param right  The right side of the rectangle to be drawn
	 * @param bottom The bottom side of the rectangle to be drawn
	 * @param paint  The paint used to draw the rect
	 */
	public void drawRect(float left, float top, float right, float bottom, Paint paint) {
		atlTrace("drawRect", left, top, right, bottom, paint);
		synchronized (bitmap) {
			if (paint != null && paint.getXfermode() instanceof PorterDuffXfermode && ((PorterDuffXfermode)paint.getXfermode()).porterDuffMode == PorterDuff.Mode.CLEAR.nativeInt) {
				int oldSaveCount = gsk_canvas.getSaveCount();
				gsk_canvas.restoreToCount(1);
				bitmap.eraseColor(0);
				gsk_canvas.snapshot = bitmap.getSnapshot();
				while (gsk_canvas.getSaveCount() < oldSaveCount)
					gsk_canvas.save();
				return;
			}
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.drawRect(left, top, right, bottom, paint);
		}
	}

	// ---
	/**
	 * Preconcat the current matrix with the specified rotation.
	 *
	 * @param degrees The amount to rotate, in degrees
	 */
	public void rotate(float degrees) {
		atlTrace("rotate", degrees);
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.rotate(degrees);
		}
	}

	/**
	 * Preconcat the current matrix with the specified rotation.
	 *
	 * @param degrees The amount to rotate, in degrees
	 * @param px The x-coord for the pivot point (unchanged by the rotation)
	 * @param py The y-coord for the pivot point (unchanged by the rotation)
	 */
	public void rotate(float degrees, float px, float py) {
		atlTrace("rotate", degrees, px, py);
		translate(px, py);
		rotate(degrees);
		translate(-px, -py);
	}
	// ---
	/**
	 * Draw the text, with origin at (x,y), using the specified paint. The
	 * origin is interpreted based on the Align setting in the paint.
	 *
	 * @param text  The text to be drawn
	 * @param x     The x-coordinate of the origin of the text being drawn
	 * @param y     The y-coordinate of the origin of the text being drawn
	 * @param paint The paint used for the text (e.g. color, size, style)
	 */
	public void drawText(String text, float x, float y, Paint paint) {
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.drawText(text, x, y, paint);
		}
	}

	/**
	 * Draw the text, with origin at (x,y), using the specified paint.
	 * The origin is interpreted based on the Align setting in the paint.
	 *
	 * @param text  The text to be drawn
	 * @param start The index of the first character in text to draw
	 * @param end   (end - 1) is the index of the last character in text to draw
	 * @param x     The x-coordinate of the origin of the text being drawn
	 * @param y     The y-coordinate of the origin of the text being drawn
	 * @param paint The paint used for the text (e.g. color, size, style)
	 */
	public void drawText(String text, int start, int end, float x, float y, Paint paint) {
		drawText(text.substring(start, end), x, y, paint);
	}

	/**
	 * Draw the specified range of text, specified by start/end, with its
	 * origin at (x,y), in the specified Paint. The origin is interpreted
	 * based on the Align setting in the Paint.
	 *
	 * @param text     The text to be drawn
	 * @param start    The index of the first character in text to draw
	 * @param end      (end - 1) is the index of the last character in text
	 *                 to draw
	 * @param x        The x-coordinate of origin for where to draw the text
	 * @param y        The y-coordinate of origin for where to draw the text
	 * @param paint The paint used for the text (e.g. color, size, style)
	 */
	@Export
	public void drawText(CharSequence text, int start, int end, float x, float y, Paint paint) {
		drawText(text.toString().substring(start, end), x, y, paint);
		/*if (text instanceof String || text instanceof SpannedString
		      || text instanceof SpannableString) {
		    native_drawText(mNativeCanvas, text.toString(), start, end, x, y,
			    paint.mBidiFlags, paint.mNativePaint);
		} else if (text instanceof GraphicsOperations) {
		    ((GraphicsOperations) text).drawText(this, start, end, x, y,
			    paint);
		} else {
		    char[] buf = TemporaryBuffer.obtain(end - start);
		    TextUtils.getChars(text, start, end, buf, 0);
		    native_drawText(mNativeCanvas, buf, 0, end - start, x, y,
			    paint.mBidiFlags, paint.mNativePaint);
		    TemporaryBuffer.recycle(buf);
		}*/
	}

	/* as on Android: index and count, not start and end */
	public void drawText(char text[], int index, int count, float x, float y, Paint paint) {
		drawText(new String(text, index, count), x, y, paint);
	}

	public void drawTextOnPath(String text, Path path, float x_offset, float y_offset, Paint paint) {
		Log.w("Canvas", "STUB: drawTextOnPath");
	}

	// ---
	/**
	 * <p>Draw the specified arc, which will be scaled to fit inside the
	 * specified oval.</p>
	 *
	 * <p>If the start angle is negative or >= 360, the start angle is treated
	 * as start angle modulo 360.</p>
	 *
	 * <p>If the sweep angle is >= 360, then the oval is drawn
	 * completely. Note that this differs slightly from SkPath::arcTo, which
	 * treats the sweep angle modulo 360. If the sweep angle is negative,
	 * the sweep angle is treated as sweep angle modulo 360</p>
	 *
	 * <p>The arc is drawn clockwise. An angle of 0 degrees correspond to the
	 * geometric angle of 0 degrees (3 o'clock on a watch.)</p>
	 *
	 * @param oval       The bounds of oval used to define the shape and size
	 *                   of the arc
	 * @param startAngle Starting angle (in degrees) where the arc begins
	 * @param sweepAngle Sweep angle (in degrees) measured clockwise
	 * @param useCenter If true, include the center of the oval in the arc, and
			    close it if it is being stroked. This will draw a wedge
	 * @param paint      The paint used to draw the arc
	 */
	public void drawArc(RectF oval, float startAngle, float sweepAngle, boolean useCenter,
	                    Paint paint) {
		if (oval == null) {
			throw new NullPointerException();
		}
		drawArc(oval.left, oval.top, oval.right, oval.bottom, startAngle, sweepAngle, useCenter, paint);
	}
	// ---
	/**
	 * Preconcat the current matrix with the specified scale.
	 *
	 * @param sx The amount to scale in X
	 * @param sy The amount to scale in Y
	 */
	public /*native*/ void scale(float sx, float sy) {
		atlTrace("scale", sx, sy);
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.scale(sx, sy);
		}
	}

	/**
	 * Preconcat the current matrix with the specified scale.
	 *
	 * @param sx The amount to scale in X
	 * @param sy The amount to scale in Y
	 * @param px The x-coord for the pivot point (unchanged by the scale)
	 * @param py The y-coord for the pivot point (unchanged by the scale)
	 */
	public final void scale(float sx, float sy, float px, float py) {
		atlTrace("scale", sx, sy, px, py);
		translate(px, py);
		scale(sx, sy);
		translate(-px, -py);
	}
	// ---
	/**
	 * Draw the specified bitmap, with its top/left corner at (x,y), using
	 * the specified paint, transformed by the current matrix.
	 *
	 * <p>Note: if the paint contains a maskfilter that generates a mask which
	 * extends beyond the bitmap's original width/height (e.g. BlurMaskFilter),
	 * then the bitmap will be drawn as if it were in a Shader with CLAMP mode.
	 * Thus the color outside of the original width/height will be the edge
	 * color replicated.
	 *
	 * <p>If the bitmap and canvas have different densities, this function
	 * will take care of automatically scaling the bitmap to draw at the
	 * same density as the canvas.
	 *
	 * @param bitmap The bitmap to be drawn
	 * @param left   The position of the left side of the bitmap being drawn
	 * @param top    The position of the top side of the bitmap being drawn
	 * @param paint  The paint used to draw the bitmap (may be null)
	 */
	public void drawBitmap(Bitmap bitmap, float left, float top, Paint paint) {
		atlTrace("drawBitmap", bitmap, left, top, paint);
		Rect dst = new Rect((int)left, (int)top, (int)left + bitmap.getWidth(), (int)top + bitmap.getHeight());
		drawBitmap(bitmap, null, dst, paint);
	}

	/**
	 * Draw the specified bitmap, scaling/translating automatically to fill
	 * the destination rectangle. If the source rectangle is not null, it
	 * specifies the subset of the bitmap to draw.
	 *
	 * <p>Note: if the paint contains a maskfilter that generates a mask which
	 * extends beyond the bitmap's original width/height (e.g. BlurMaskFilter),
	 * then the bitmap will be drawn as if it were in a Shader with CLAMP mode.
	 * Thus the color outside of the original width/height will be the edge
	 * color replicated.
	 *
	 * <p>This function <em>ignores the density associated with the bitmap</em>.
	 * This is because the source and destination rectangle coordinate
	 * spaces are in their respective densities, so must already have the
	 * appropriate scaling factor applied.
	 *
	 * @param bitmap The bitmap to be drawn
	 * @param src    May be null. The subset of the bitmap to be drawn
	 * @param dst    The rectangle that the bitmap will be scaled/translated
	 *               to fit into
	 * @param paint  May be null. The paint used to draw the bitmap
	 */
	public void drawBitmap(Bitmap bitmap, Rect src, RectF dst, Paint paint) {
		atlTrace("drawBitmap", bitmap, src, dst, paint);
		drawBitmap(bitmap, src, new Rect((int)dst.left, (int)dst.top, (int)dst.right, (int)dst.bottom), paint);
	}

	/**
	 * Draw the specified bitmap, scaling/translating automatically to fill
	 * the destination rectangle. If the source rectangle is not null, it
	 * specifies the subset of the bitmap to draw.
	 *
	 * <p>Note: if the paint contains a maskfilter that generates a mask which
	 * extends beyond the bitmap's original width/height (e.g. BlurMaskFilter),
	 * then the bitmap will be drawn as if it were in a Shader with CLAMP mode.
	 * Thus the color outside of the original width/height will be the edge
	 * color replicated.
	 *
	 * <p>This function <em>ignores the density associated with the bitmap</em>.
	 * This is because the source and destination rectangle coordinate
	 * spaces are in their respective densities, so must already have the
	 * appropriate scaling factor applied.
	 *
	 * @param bitmap The bitmap to be drawn
	 * @param src    May be null. The subset of the bitmap to be drawn
	 * @param dst    The rectangle that the bitmap will be scaled/translated
	 *               to fit into
	 * @param paint  May be null. The paint used to draw the bitmap
	 */
	public void drawBitmap(Bitmap bitmap, Rect src, Rect dst, Paint paint) {
		atlTrace("drawBitmap", bitmap, src, dst, paint);
		synchronized (bitmap) {
			gsk_canvas.snapshot = this.bitmap.getSnapshot();
			gsk_canvas.drawBitmap(bitmap, src, dst, paint);
		}
	}

	/**
	 * Treat the specified array of colors as a bitmap, and draw it. This gives
	 * the same result as first creating a bitmap from the array, and then
	 * drawing it, but this method avoids explicitly creating a bitmap object
	 * which can be more efficient if the colors are changing often.
	 *
	 * @param colors Array of colors representing the pixels of the bitmap
	 * @param offset Offset into the array of colors for the first pixel
	 * @param stride The number of colors in the array between rows (must be
	 *               >= width or <= -width).
	 * @param x The X coordinate for where to draw the bitmap
	 * @param y The Y coordinate for where to draw the bitmap
	 * @param width The width of the bitmap
	 * @param height The height of the bitmap
	 * @param hasAlpha True if the alpha channel of the colors contains valid
	 *                 values. If false, the alpha byte is ignored (assumed to
	 *                 be 0xFF for every pixel).
	 * @param paint  May be null. The paint used to draw the bitmap
	 */
	public void drawBitmap(int[] colors, int offset, int stride, float x, float y,
	                       int width, int height, boolean hasAlpha, Paint paint) {
		Log.w("Canvas", "STUB: drawBitmap(colors, offset, ...)");
		/*        // check for valid input
			if (width < 0) {
			    throw new IllegalArgumentException("width must be >= 0");
			}
			if (height < 0) {
			    throw new IllegalArgumentException("height must be >= 0");
			}
			if (Math.abs(stride) < width) {
			    throw new IllegalArgumentException("abs(stride) must be >= width");
			}
			int lastScanline = offset + (height - 1) * stride;
			int length = colors.length;
			if (offset < 0 || (offset + width > length) || lastScanline < 0
				|| (lastScanline + width > length)) {
			    throw new ArrayIndexOutOfBoundsException();
			}
			// quick escape if there's nothing to draw
			if (width == 0 || height == 0) {
			    return;
			}
			// punch down to native for the actual draw
			native_drawBitmap(mNativeCanvas, colors, offset, stride, x, y, width, height, hasAlpha,
				paint != null ? paint.mNativePaint : 0);*/
	}

	/**
	 * Legacy version of drawBitmap(int[] colors, ...) that took ints for x,y
	 */
	public void drawBitmap(int[] colors, int offset, int stride, int x, int y,
	                       int width, int height, boolean hasAlpha, Paint paint) {
		// call through to the common float version
		drawBitmap(colors, offset, stride, (float)x, (float)y, width, height,
		           hasAlpha, paint);
	}

	/**
	 * Draw the bitmap using the specified matrix.
	 *
	 * @param bitmap The bitmap to draw
	 * @param matrix The matrix used to transform the bitmap when it is drawn
	 * @param paint  May be null. The paint used to draw the bitmap
	 */
	public void drawBitmap(Bitmap bitmap, Matrix matrix, Paint paint) {
		atlTrace("drawBitmap", bitmap, matrix, paint);
		save();
		concat(matrix);
		drawBitmap(bitmap, 0, 0, paint);
		restore();
	}
	// ---
	/**
	 * Draw a line segment with the specified start and stop x,y coordinates,
	 * using the specified paint.
	 *
	 * <p>Note that since a line is always "framed", the Style is ignored in the paint.</p>
	 *
	 * <p>Degenerate lines (length is 0) will not be drawn.</p>
	 *
	 * @param startX The x-coordinate of the start point of the line
	 * @param startY The y-coordinate of the start point of the line
	 * @param paint  The paint used to draw the line
	 */
	public void drawLine(float startX, float startY, float stopX, float stopY, Paint paint) {
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.drawLine(startX, startY, stopX, stopY, paint);
		}
	}

	public void drawLines(float[] points, Paint paint) {
		drawLines(points, 0, points.length, paint);
	}

	public void drawLines(float[] points, int offset, int count, Paint paint) {
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.drawLines(points, offset, count, paint);
		}
	}

	public void setBitmap(Bitmap bitmap) {
		if (bitmap != null && !bitmap.isMutable()) {
			throw new IllegalStateException("Bitmap must be mutable");
		}
		this.bitmap = bitmap;
		gsk_canvas.snapshot = bitmap == null ? 0 : bitmap.getSnapshot();
	}

	public void drawPath(Path path, Paint paint) {
		atlTrace("drawPath", path, paint);
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.drawPath(path, paint);
		}
	}

	public void restoreToCount(int count) {
		atlTrace("restoreToCount", count);
		if (count < 1)
			throw new IllegalArgumentException("count must be >= 1");
		while (getSaveCount() > count)
			restore();
	}

	public void drawRoundRect(float left, float top, float right, float bottom, float rx, float ry, Paint paint) {
		atlTrace("drawRoundRect", left, top, right, bottom, rx, ry, paint);
		synchronized (bitmap) {
			if (paint.getShader() instanceof BitmapShader) {
				BitmapShader shader = (BitmapShader)paint.getShader();
				drawBitmap(shader.bitmap, 0, 0, paint);
			} else if (paint.getXfermode() instanceof PorterDuffXfermode && ((PorterDuffXfermode)paint.getXfermode()).porterDuffMode == PorterDuff.Mode.CLEAR.nativeInt) {
				int oldSaveCount = gsk_canvas.getSaveCount();
				gsk_canvas.restoreToCount(1);
				bitmap.eraseColor(0);
				gsk_canvas.snapshot = bitmap.getSnapshot();
				while (gsk_canvas.getSaveCount() < oldSaveCount)
					gsk_canvas.save();
			} else {
				gsk_canvas.snapshot = bitmap.getSnapshot();
				gsk_canvas.drawRoundRect(left, top, right, bottom, rx, ry, paint);
			}
		}
	}

	public void drawRoundRect(RectF rect, float rx, float ry, Paint paint) {
		atlTrace("drawRoundRect", rect, rx, ry, paint);
		drawRoundRect(rect.left, rect.top, rect.right, rect.bottom, rx, ry, paint);
	}

	public void getMatrix(Matrix matrix) {
		if (bitmap == null) { // AOSP resets the matrix in setBitmap
			matrix.reset();
			return;
		}
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.getMatrix(matrix);
		}
	}

	public Matrix getMatrix() {
		Matrix matrix = new Matrix();
		getMatrix(matrix);
		return matrix;
	}

	public void translate(float dx, float dy) {
		atlTrace("translate", dx, dy);
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.translate(dx, dy);
		}
	}

	public void drawCircle(float cx, float cy, float radius, Paint paint) {
		atlTrace("drawCircle", cx, cy, radius, paint);
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.drawCircle(cx, cy, radius, paint);
		}
	}

	public void drawOval(float left, float top, float right, float bottom, Paint paint) {
		atlTrace("drawOval", left, top, right, bottom, paint);
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.drawOval(left, top, right, bottom, paint);
		}
	}

	public Rect getClipBounds() {
		Rect rect = new Rect();
		getClipBounds(rect);
		return rect;
	}

	public void concat(Matrix matrix) {
		atlTrace("concat", matrix);
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			gsk_canvas.concat(matrix);
		}
	}

	public void setMatrix(Matrix matrix) {
		atlTrace("setMatrix", matrix);
		if (bitmap == null)
			return;
		if (matrix == null)
			matrix = new Matrix();
		Matrix transform = getMatrix();
		if (transform.isIdentity()) {
			transform = matrix;
		} else {
			getMatrix().invert(transform); // revert the current matrix
			transform.preConcat(matrix);   // apply the new matrix
		}
		concat(transform);
	}

	public int getWidth() {
		return (bitmap == null) ? 0 : bitmap.getWidth();
	}

	public int getHeight() {
		return (bitmap == null) ? 0 : bitmap.getHeight();
	}

	public void drawColor(int color) {
		atlTrace("drawColor", color);
		Paint paint = new Paint();
		paint.setColor(color);
		drawPaint(paint);
	}

	public void drawARGB(int a, int r, int g, int b) {
		Log.w("Canvas", "STUB: drawARGB(" + a + ", " + r + ", " + g + ", " + b + ")");
	}

	public int saveLayer(RectF bounds, Paint paint, int flags) {
		if (bounds == null)
			return saveLayer(-1e6f, -1e6f, 1e6f, 1e6f, paint, flags);
		return saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, paint, flags);
	}

	public int saveLayer(RectF bounds, Paint paint) {
		return saveLayer(bounds, paint, 0x1f /*ALL_SAVE_FLAG*/);
	}

	public int saveLayer(float left, float top, float right, float bottom, Paint paint) {
		return saveLayer(left, top, right, bottom, paint, 0x1f /*ALL_SAVE_FLAG*/);
	}

	/* see GskCanvas.saveLayer() */
	public int saveLayer(float left, float top, float right, float bottom, Paint paint, int flags) {
		atlTrace("saveLayer", left, top, right, bottom, paint, flags);
		if (bitmap == null)
			return save();
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			return gsk_canvas.saveLayer(left, top, right, bottom, paint, flags);
		}
	}

	public void enableZ() {}

	public void disableZ() {}

	public void drawRenderNode(RenderNode node) {}

	public void drawOval(RectF oval, Paint paint) {
		atlTrace("drawOval", oval, paint);
		drawRoundRect(oval, oval.width() / 2, oval.height() / 2, paint);
	}

	public void drawColor(int color, PorterDuff.Mode mode) {
		atlTrace("drawColor", color, mode);
		Log.w("Canvas", "STUB: drawColor(" + String.format("0x%08x", color) + ", " + mode + ")");
	}

	public boolean clipRect(int left, int top, int right, int bottom) {
		atlTrace("clipRect", left, top, right, bottom);
		return clipRect((float)left, top, right, bottom);
	}

	public boolean clipRect(float left, float top, float right, float bottom) {
		atlTrace("clipRect", left, top, right, bottom);
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			return gsk_canvas.clipRect(left, top, right, bottom);
		}
	}

	public boolean clipRect(Rect rect) {
		atlTrace("clipRect", rect);
		return clipRect((float)rect.left, rect.top, rect.right, rect.bottom);
	}

	public boolean clipRect(Rect rect, Region.Op op) {
		atlTrace("clipRect", rect, op);
		return clipRect((float)rect.left, rect.top, rect.right, rect.bottom);
	}

	public boolean clipPath(Path path) {
		atlTrace("clipPath", path);
		synchronized (bitmap) {
			gsk_canvas.snapshot = bitmap.getSnapshot();
			return gsk_canvas.clipPath(path);
		}
	}

	public boolean clipPath(Path path, Region.Op op) {
		atlTrace("clipPath", path, op);
		return clipPath(path);
	}

	/* the area outside: a rectangle around everything with the path as a hole */
	public boolean clipOutPath(Path path) {
		Path outside = new Path(path);
		outside.addRect(-CLIP_OUT_LIMIT, -CLIP_OUT_LIMIT, CLIP_OUT_LIMIT, CLIP_OUT_LIMIT, Path.Direction.CW);
		outside.setFillType(Path.FillType.EVEN_ODD);
		return clipPath(outside);
	}

	public boolean clipOutRect(float left, float top, float right, float bottom) {
		Path path = new Path();
		path.addRect(left, top, right, bottom, Path.Direction.CW);
		return clipOutPath(path);
	}

	public boolean clipOutRect(int left, int top, int right, int bottom) {
		return clipOutRect((float)left, top, right, bottom);
	}

	public boolean clipOutRect(Rect rect) {
		return clipOutRect((float)rect.left, rect.top, rect.right, rect.bottom);
	}

	public boolean clipOutRect(RectF rect) {
		return clipOutRect(rect.left, rect.top, rect.right, rect.bottom);
	}

	public boolean isHardwareAccelerated() {
		return false;
	}

	public boolean clipRect(RectF rect) {
		atlTrace("clipRect", rect);
		return clipRect(rect.left, rect.top, rect.right, rect.bottom);
	}

	public boolean clipRect(float left, float top, float right, float bottom, Region.Op op) {
		atlTrace("clipRect", left, top, right, bottom, op);
		return clipRect(left, top, right, bottom);
	}

	public boolean clipRect(RectF rect, Region.Op op) {
		atlTrace("clipRect", rect, op);
		return clipRect(rect.left, rect.top, rect.right, rect.bottom);
	}

	public void drawArc(float left, float top, float right, float bottom, float startAngle, float sweepAngle, boolean includeCenter, Paint paint) {
		Path path = new Path();
		path.addArc(left, top, right, bottom, startAngle, sweepAngle);
		drawPath(path, paint);
		path.reset();
	}

	public boolean getClipBounds(Rect outRect) {
		/* UGLY HACK */
		outRect.set(0, 0, Resources.getSystem().getDisplayMetrics().widthPixels, Resources.getSystem().getDisplayMetrics().heightPixels);
		return true;
	}

	public void drawPaint(Paint paint) {
		atlTrace("drawPaint", paint);
		// GskColorNode needs a fixed size. Draw a large rectangle to fill the whole viewport.
		// Values should not be near MAXINT to avoid overflow in the renderer.
		drawRect(-100000, -100000, 100000, 100000, paint);
	}

	public void drawPicture(Picture picture) {
		picture.draw(this);
	}

	public void drawPicture(Picture picture, RectF dst) {
		save();
		translate(dst.left, dst.top);
		if (picture.getWidth() > 0 && picture.getHeight() > 0)
			scale(dst.width() / picture.getWidth(), dst.height() / picture.getHeight());
		drawPicture(picture);
		restore();
	}

	public void drawPicture(Picture picture, Rect dst) {
		drawPicture(picture, new RectF(dst));
	}

	public void drawPoint(float x, float y, Paint paint) {
		Log.w("Canvas", "STUB: drawPoint");
	}

	public void drawPoints(float[] pts, Paint paint) {
		drawPoints(pts, 0, pts.length / 2, paint);
	}

	public void drawPoints(float[] pts, int offset, int count, Paint paint) {
		for (int i = offset; i < count; i++) {
			drawPoint(pts[i * 2], pts[i * 2 + 1], paint);
		}
	}

	public boolean quickReject(float left, float top, float right, float bottom, EdgeType edgeType) {
		return false;
	}

	/* complex text shaping is done by pango anyway */
	public void drawTextRun(CharSequence text, int start, int end, int contextStart, int contextEnd, float x, float y, boolean isRtl, Paint paint) {
		drawText(text, start, end, x, y, paint);
	}

	public void drawTextRun(char[] text, int index, int count, int contextIndex, int contextCount, float x, float y, boolean isRtl, Paint paint) {
		drawText(text, index, index + count, x, y, paint);
	}
	/* layers are not composited separately: the alpha is ignored */
	public int saveLayerAlpha(RectF bounds, int alpha, int flags) {
		Paint paint = new Paint();
		paint.setAlpha(alpha);
		return saveLayer(bounds, paint, flags);
	}

	public int saveLayerAlpha(RectF bounds, int alpha) {
		return saveLayerAlpha(bounds, alpha, 0x1f /*ALL_SAVE_FLAG*/);
	}

	public int saveLayerAlpha(float left, float top, float right, float bottom, int alpha) {
		return saveLayerAlpha(left, top, right, bottom, alpha, 0x1f /*ALL_SAVE_FLAG*/);
	}

	public int saveLayerAlpha(float left, float top, float right, float bottom, int alpha, int flags) {
		Paint paint = new Paint();
		paint.setAlpha(alpha);
		return saveLayer(left, top, right, bottom, paint, flags);
	}

	public void drawRGB(int r, int g, int b) {
		drawColor(Color.rgb(r, g, b));
	}

	public void drawColor(long color) {
		atlTrace("drawColor", color);
		drawColor(Color.toArgb(color));
	}

	public void drawColor(int color, BlendMode mode) {
		atlTrace("drawColor", color, mode);
		if (mode == null || mode == BlendMode.SRC_OVER || mode == BlendMode.SRC)
			drawColor(color);
		else
			Log.w("Canvas", "STUB: drawColor(" + String.format("0x%08x", color) + ", " + mode + ")");
	}

	public void drawColor(long color, BlendMode mode) {
		atlTrace("drawColor", color, mode);
		drawColor(Color.toArgb(color), mode);
	}

	public void skew(float sx, float sy) {
		Matrix matrix = new Matrix();
		matrix.setSkew(sx, sy);
		concat(matrix);
	}

	public boolean quickReject(float left, float top, float right, float bottom) {
		return false;
	}

	public boolean quickReject(RectF rect) {
		return false;
	}

	public boolean quickReject(RectF rect, EdgeType type) {
		return false;
	}

	public boolean quickReject(Path path) {
		return false;
	}

	public boolean quickReject(Path path, EdgeType type) {
		return false;
	}

	private int density = 0; // Bitmap.DENSITY_NONE
	private DrawFilter drawFilter;

	public int getDensity() {
		return density;
	}

	public void setDensity(int density) {
		this.density = density;
	}

	public DrawFilter getDrawFilter() {
		return drawFilter;
	}

	public void setDrawFilter(DrawFilter filter) {
		drawFilter = filter;
	}

	public boolean isOpaque() {
		return bitmap != null && !bitmap.hasAlpha();
	}

	public int getMaximumBitmapWidth() {
		return 32766;
	}

	public int getMaximumBitmapHeight() {
		return 32766;
	}
}
