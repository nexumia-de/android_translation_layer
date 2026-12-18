package android.atl;

import android.atl.annotation.Export;
import android.graphics.*;
import android.view.RenderNode;
import java.util.Arrays;
import java.util.Stack;

/**
 * GskCanvas:
 *   - implements Canvas for onscreen rendering inside GTKs snapshot function
 */
public class GskCanvas extends RecordingCanvas {
	public long snapshot;
	private int[] push_history = null;
	private Stack<Matrix> state_stack = new Stack<>();

	private static Paint default_paint = new Paint();

	@Export
	public GskCanvas(long snapshot) {
		this.snapshot = snapshot;
		state_stack.push(new Matrix());
	}

	@Override
	public int save() {
		native_save(snapshot);
		state_stack.push(new Matrix(state_stack.peek()));
		return getSaveCount() - 1;
	}

	@Override
	public void restore() {
		int save_count = getSaveCount();
		if (save_count <= 1)
			throw new IllegalStateException("No more saves to restore");
		if (push_history != null && push_history.length > save_count && push_history[save_count] > 0) {
			native_pop(snapshot, push_history[save_count]);
			push_history[save_count] = 0;
		}
		state_stack.pop();
		native_restore(snapshot);
	}

	private void recordPush() {
		int save_count = getSaveCount();
		if (push_history == null)
			push_history = new int[save_count + 1];
		else if (push_history.length <= save_count)
			push_history = Arrays.copyOf(push_history, save_count + 1);
		push_history[save_count]++;
	}

	/* A layer is drawn on its own and put onto what is below at restore(), with the paint's
	 * alpha and transfer mode. React Native rounds images that way: the content, then a layer
	 * with DST_IN that holds a black rounded rectangle. As a plain save() the black shape
	 * covered the picture. */
	private int saveLayerImpl(float left, float top, float right, float bottom, Paint paint) {
		trace("saveLayer", left, top, right, bottom, paint);
		int count = save();
		int mode = paint != null ? paint.atlPorterDuffMode() : -1;
		if (mode >= 0 && mode != PorterDuff.Mode.SRC_OVER.nativeInt) {
			if (!native_pushComposite(snapshot, mode, left, top, right, bottom)) {
				/* no composite nodes (GTK < 4.22): leave the layer out rather than draw a mask as paint */
				clipRect(0, 0, 0, 0);
				return count;
			}
			recordPush();
		}
		int alpha = paint != null ? paint.getAlpha() : 255;
		if (alpha < 255) {
			native_pushOpacity(snapshot, alpha / 255f);
			recordPush();
		}
		if (native_pushIsolation(snapshot))
			recordPush();
		return count;
	}

	private static final float UNBOUNDED = 1e6f;

	@Override
	public int saveLayer(RectF bounds, Paint paint, int flags) {
		return saveLayer(bounds, paint);
	}

	@Override
	public int saveLayer(RectF bounds, Paint paint) {
		if (bounds == null)
			return saveLayerImpl(-UNBOUNDED, -UNBOUNDED, UNBOUNDED, UNBOUNDED, paint);
		return saveLayerImpl(bounds.left, bounds.top, bounds.right, bounds.bottom, paint);
	}

	@Override
	public int saveLayer(float left, float top, float right, float bottom, Paint paint) {
		return saveLayerImpl(left, top, right, bottom, paint);
	}

	@Override
	public int saveLayer(float left, float top, float right, float bottom, Paint paint, int flags) {
		return saveLayerImpl(left, top, right, bottom, paint);
	}

	private int saveLayerAlphaImpl(float left, float top, float right, float bottom, int alpha) {
		Paint paint = new Paint();
		paint.setAlpha(alpha);
		return saveLayerImpl(left, top, right, bottom, paint);
	}

	@Override
	public int saveLayerAlpha(RectF bounds, int alpha, int flags) {
		return saveLayerAlpha(bounds, alpha);
	}

	@Override
	public int saveLayerAlpha(RectF bounds, int alpha) {
		if (bounds == null)
			return saveLayerAlphaImpl(-UNBOUNDED, -UNBOUNDED, UNBOUNDED, UNBOUNDED, alpha);
		return saveLayerAlphaImpl(bounds.left, bounds.top, bounds.right, bounds.bottom, alpha);
	}

	@Override
	public int saveLayerAlpha(float left, float top, float right, float bottom, int alpha) {
		return saveLayerAlphaImpl(left, top, right, bottom, alpha);
	}

	@Override
	public int saveLayerAlpha(float left, float top, float right, float bottom, int alpha, int flags) {
		return saveLayerAlphaImpl(left, top, right, bottom, alpha);
	}

	@Override
	public int getSaveCount() {
		return state_stack.size();
	}

	@Override
	public void translate(float dx, float dy) {
		native_translate(snapshot, dx, dy);
		state_stack.peek().preTranslate(dx, dy);
	}

	@Override
	public void rotate(float degrees) {
		native_rotate(snapshot, degrees);
		state_stack.peek().preRotate(degrees);
	}

	@Override
	public void scale(float sx, float sy) {
		native_scale(snapshot, sx, sy);
		state_stack.peek().preScale(sx, sy);
	}

	@Override
	public void concat(Matrix matrix) {
		if (matrix != null) {
			float[] v = new float[9];
			matrix.getValues(v);
			if (v[Matrix.MPERSP_0] != 0 || v[Matrix.MPERSP_1] != 0 || v[Matrix.MPERSP_2] != 1) {
				native_concat(snapshot, matrix.native_instance);
			} else {
				/* GTK gives a transform from a matrix the category "unknown", and GSK's cairo renderer
				 * (used for bitmaps drawn off the main thread) fills such a node with pink. An affine
				 * matrix is a translation, rotation, scale and rotation (singular value decomposition). */
				float a = v[Matrix.MSCALE_X], b = v[Matrix.MSKEW_X], c = v[Matrix.MSKEW_Y], d = v[Matrix.MSCALE_Y];
				if (v[Matrix.MTRANS_X] != 0 || v[Matrix.MTRANS_Y] != 0)
					native_translate(snapshot, v[Matrix.MTRANS_X], v[Matrix.MTRANS_Y]);
				if (b == 0 && c == 0) {
					if (a != 1 || d != 1)
						native_scale(snapshot, a, d);
				} else {
					double e = (a + d) / 2, f = (a - d) / 2, g = (c + b) / 2, h = (c - b) / 2;
					double q = Math.hypot(e, h), r = Math.hypot(f, g);
					double a1 = Math.atan2(g, f), a2 = Math.atan2(h, e);
					native_rotate(snapshot, (float)Math.toDegrees((a2 + a1) / 2));
					native_scale(snapshot, (float)(q + r), (float)(q - r));
					native_rotate(snapshot, (float)Math.toDegrees((a2 - a1) / 2));
				}
			}
			state_stack.peek().preConcat(matrix);
		}
	}

	@Override
	public void getMatrix(Matrix matrix) {
		matrix.set(state_stack.peek());
	}

	@Override
	public boolean clipRect(float left, float top, float right, float bottom) {
		native_clipRect(snapshot, left, top, right, bottom);
		int save_count = getSaveCount();
		if (push_history == null)
			push_history = new int[save_count + 1];
		else if (push_history.length <= save_count)
			push_history = Arrays.copyOf(push_history, save_count + 1);
		push_history[save_count]++;
		return right > left && bottom > top;
	}

	@Override
	public boolean clipPath(Path path) {
		native_clipPath(snapshot, path.getGskPath(), path.getFillType().fill_rule);
		int save_count = getSaveCount();
		if (push_history == null)
			push_history = new int[save_count + 1];
		else if (push_history.length <= save_count)
			push_history = Arrays.copyOf(push_history, save_count + 1);
		push_history[save_count]++;
		RectF bounds = new RectF();
		path.computeBounds(bounds, true);
		return !bounds.isEmpty();
	}

	@Override
	public void drawBitmap(Bitmap bitmap, Rect src, Rect dst, Paint paint) {
		/* transfer modes, such as Glide's circleCrop drawing the picture SRC_IN over a circle */
		int mode = paint != null ? paint.atlPorterDuffMode() : -1;
		if (mode >= 0 && mode != PorterDuff.Mode.SRC_OVER.nativeInt) {
			if (native_pushComposite(snapshot, mode, dst.left, dst.top, dst.right, dst.bottom)) {
				drawBitmapPlain(bitmap, src, dst, paint);
				native_pop(snapshot, 1);
				return;
			}
			if (paint.atlXfermodeErases())
				return;
		}
		drawBitmapPlain(bitmap, src, dst, paint);
	}

	private void drawBitmapPlain(Bitmap bitmap, Rect src, Rect dst, Paint paint) {
		if (src == null)
			native_drawBitmap(snapshot, bitmap.getTexture(), dst.left, dst.top, dst.width(), dst.height(), paint != null ? paint.paint : default_paint.paint);
		else
			native_drawBitmap(snapshot, bitmap.getTexture(), dst.left, dst.top, dst.width(), dst.height(), src.left, src.top, src.width(), src.height(), paint != null ? paint.paint : default_paint.paint);
	}

	/* DEBUG ONLY (branch claude/debug-draw-trace): ATL_TRACE_DRAW=1 logs wide, flat draws */
	private static final boolean TRACE = System.getenv("ATL_TRACE_DRAW") != null;
	private static final int DEPTH = System.getenv("ATL_TRACE_DEPTH") != null ? Integer.parseInt(System.getenv("ATL_TRACE_DEPTH")) : 9;
	public void atlTrace(String op, float l, float t, float r, float b, Paint p) { trace(op, l, t, r, b, p); }
	public static boolean atlTraceOn() { return TRACE; }
	private void trace(String op, float l, float t, float r, float b, Paint p) {
		if (!TRACE)
			return;
		boolean special = p != null && (p.getShader() != null || p.getXfermode() != null);
		if (!special && (r - l < 250 || b - t <= 0))
			return;
		float[] pts = {l, t, r, b};
		state_stack.peek().mapPoints(pts);
		StringBuilder sb = new StringBuilder();
		sb.append("ATLTRACE ").append(op).append(' ').append(java.util.Arrays.toString(pts));
		if (p != null) {
			sb.append(String.format(" color=%08x", p.getColor())).append(" style=").append(p.getStyle());
			sb.append(" mode=").append(p.atlPorterDuffMode());
			if (p.getXfermode() != null) sb.append(" xfer=").append(p.getXfermode().getClass().getSimpleName());
			if (p.getShader() != null) {
				sb.append(" shader=").append(p.getShader().getClass().getSimpleName());
				int[] c = p.getShader().getGradientColors();
				if (c != null) for (int x : c) sb.append(String.format(" %08x", x));
			}
			if (p.getColorFilter() != null) sb.append(" cf=").append(p.getColorFilter().getClass().getSimpleName());
		} else sb.append(" paint=null");
		StackTraceElement[] st = new Throwable().getStackTrace();
		for (int i = 2; i < Math.min(st.length, DEPTH); i++) sb.append(" < ").append(st[i].getClassName()).append('.').append(st[i].getMethodName());
		System.err.println(sb);
	}

	@Override
	public void drawPath(Path path, Paint paint) {
		if (TRACE && path != null) { RectF bb = new RectF(); path.computeBounds(bb, true); trace("path", bb.left, bb.top, bb.right, bb.bottom, paint); }
		drawPathImpl(path, paint);
	}

	private void drawPathImpl(Path path, Paint paint) {
		if (path == null)
			return;
		/* no transfer modes yet; drawn plainly, ShapeableImageView's DST_OUT mask (white, to erase
		 * the corners) covered its image */
		if (paint != null && paint.atlXfermodeErases())
			return;
		Shader shader = paint != null ? paint.getShader() : null;
		float[] geometry = new float[4];
		int gradient = shader != null ? shader.getGradient(geometry) : Shader.GRADIENT_NONE;
		if (shader instanceof BitmapShader && ((BitmapShader)shader).getBitmap() != null && paint.getStyle() == Paint.Style.FILL) {
			/* the bitmap in the shader's coordinates, clipped to the path; CLAMP only draws the bitmap once */
			Bitmap bitmap = ((BitmapShader)shader).getBitmap();
			Matrix local = new Matrix();
			save();
			clipPath(path);
			if (shader.getLocalMatrix(local))
				concat(local);
			drawBitmap(bitmap, null, new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight()), paint);
			restore();
		} else if (gradient != Shader.GRADIENT_NONE)
			native_drawPathGradient(snapshot, path.getGskPath(), path.getFillType().fill_rule, paint.paint, gradient, geometry,
			                        shader.getGradientColors(), shader.getGradientOffsets(), shader.isGradientRepeating());
		else
			native_drawPath(snapshot, path.getGskPath(), path.getFillType().fill_rule, paint != null ? paint.paint : default_paint.paint);
	}

	@Override
	public void drawRect(float left, float top, float right, float bottom, Paint paint) {
		trace("rect", left, top, right, bottom, paint);
		/* SRC_OVER is plain drawing: Compose reuses its paints and sets SRC_OVER back after another
		 * blend mode, so skipping every paint with a transfer mode lost Claude's top bar background */
		int mode = paint != null ? paint.atlPorterDuffMode() : -1;
		if (mode >= 0 && mode != PorterDuff.Mode.SRC_OVER.nativeInt) {
			if (native_pushComposite(snapshot, mode, left, top, right, bottom)) {
				drawRectPlain(left, top, right, bottom, paint);
				native_pop(snapshot, 1);
			}
			return;
		}
		if (paint != null && paint.getXfermode() != null && mode < 0)
			return;
		drawRectPlain(left, top, right, bottom, paint);
	}

	private void drawRectPlain(float left, float top, float right, float bottom, Paint paint) {
		if (hasGradient(paint)) {
			Path path = new Path();
			path.addRect(left, top, right, bottom, Path.Direction.CW);
			drawPath(path, paint);
			return;
		}
		native_drawRect(snapshot, left, top, right, bottom, paint != null ? paint.paint : default_paint.paint);
	}

	/* the native rect calls only use the paint's colour; gradients and bitmaps go through drawPath */
	private static boolean hasGradient(Paint paint) {
		Shader shader = paint != null ? paint.getShader() : null;
		return shader != null && (shader instanceof BitmapShader || shader.getGradient(new float[4]) != Shader.GRADIENT_NONE);
	}

	@Override
	public void drawText(String text, float x, float y, Paint paint) {
		if (text == null) {
			new Exception("drawText: text is null; stack trace:").printStackTrace();
			return;
		}
		native_drawText(snapshot, text, x, y, paint != null ? paint.paint : default_paint.paint);
	}

	@Override
	public void drawLine(float startX, float startY, float stopX, float stopY, Paint paint) {
		native_drawLine(snapshot, startX, startY, stopX, stopY, paint != null ? paint.paint : default_paint.paint);
	}

	@Override
	public void drawLines(float[] points, int offset, int count, Paint paint) {
		if (offset + count < 0 /* overflow */ || offset + count > points.length)
			throw new ArrayIndexOutOfBoundsException();
		native_drawLines(snapshot, points, offset, count, paint != null ? paint.paint : default_paint.paint);
	}

	@Override
	public void drawRoundRect(float left, float top, float right, float bottom, float rx, float ry, Paint paint) {
		trace("rrect", left, top, right, bottom, paint);
		if (hasGradient(paint)) {
			Path path = new Path();
			path.addRoundRect(left, top, right, bottom, rx, ry, Path.Direction.CW);
			drawPath(path, paint);
			return;
		}
		native_drawRoundRect(snapshot, left, top, right, bottom, rx, ry, paint != null ? paint.paint : default_paint.paint);
	}

	@Override
	public void drawCircle(float cx, float cy, float radius, Paint paint) {
		drawRoundRect(cx - radius, cy - radius, cx + radius, cy + radius, radius, radius, paint);
	}

	@Override
	public void drawOval(float left, float top, float right, float bottom, Paint paint) {
		drawRoundRect(left, top, right, bottom, (right - left) / 2, (bottom - top) / 2, paint);
	}

	@Override
	public void drawRenderNode(RenderNode node) {
		native_drawRenderNode(snapshot, node.getGskNode());
	}

	@Override
	public void drawRenderNode(android.graphics.RenderNode node) {
		drawRenderNode((RenderNode)node);
	}

	protected native void native_drawBitmap(long snapshot, long texture, int x, int y, int width, int height, long paint);
	protected native void native_drawBitmap(long snapshot, long texture, int x, int y, int width, int height, int src_x, int src_y, int src_width, int src_height, long paint);
	protected native void native_drawRect(long snapshot, float left, float top, float right, float bottom, long paint);
	protected native void native_drawPath(long snapshot, long path, int fill_rule, long paint);
	protected native void native_drawPathGradient(long snapshot, long path, int fill_rule, long paint, int gradient, float[] geometry, int[] colors, float[] offsets, boolean repeating);
	protected native void native_translate(long snapshot, float dx, float dy);
	protected native void native_rotate(long snapshot, float degrees);
	protected native void native_save(long snapshot);
	protected native void native_restore(long snapshot);
	protected native void native_drawLine(long snapshot, float startX, float startY, float stopX, float stopY, long paint);
	protected native void native_drawLines(long snapshot, float[] points, int offset, int count, long paint);
	protected native void native_drawText(long snapshot, String text, float x, float y, long paint);
	protected native void native_drawRoundRect(long snapshot, float left, float top, float right, float bottom, float rx, float ry, long paint);
	protected native void native_scale(long snapshot, float sx, float sy);
	protected native void native_concat(long snapshot, long matrix);
	protected native void native_clipRect(long snapshot, float left, float top, float right, float bottom);
	protected native void native_clipPath(long snapshot, long path, int fill_rule);
	protected native void native_pop(long snapshot, int pop_count);
	protected static native boolean native_pushIsolation(long snapshot);
	protected static native void native_pushOpacity(long snapshot, float opacity);
	protected static native boolean native_pushComposite(long snapshot, int mode, float left, float top, float right, float bottom);
	protected native void native_drawRenderNode(long snapshot, long render_node);
}
