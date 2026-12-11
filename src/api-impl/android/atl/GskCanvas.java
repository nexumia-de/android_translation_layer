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

	/* DEBUG ONLY (not for merge): every call until this time (System.nanoTime) is logged; ViewDump sets it when $ATL_VIEWDUMP.draw appears */
	public static volatile long atlTraceUntil;
	void atlTrace(String what, Object... args) {
		if (atlTraceUntil == 0 || System.nanoTime() > atlTraceUntil)
			return;
		StringBuilder sb = new StringBuilder("GSKCANVAS " + Integer.toHexString(System.identityHashCode(this)) + " " + what + "(");
		for (Object a : args)
			sb.append(a instanceof Matrix ? ((Matrix)a).toShortString() : android.graphics.Canvas.atlDescribe(a)).append(", ");
		System.out.println(sb.append(")").toString());
	}

	@Override

	public int save() {
		atlTrace("save");
		native_save(snapshot);
		state_stack.push(new Matrix(state_stack.peek()));
		return getSaveCount() - 1;
	}

	@Override
	public void restore() {
		atlTrace("restore");
		int save_count = getSaveCount();
		if (save_count <= 1)
			throw new IllegalStateException("No more saves to restore");
		if (push_history != null && push_history.length > save_count && push_history[save_count] > 0) {
			native_pop(snapshot, push_history[save_count]);
			push_history[save_count] = 0;
		}
		if (layer_saves.get(save_count)) {
			layer_saves.clear(save_count);
			layer_depth--;
		}
		state_stack.pop();
		native_restore(snapshot);
	}

	private void addPushes(int count) {
		int save_count = getSaveCount();
		if (push_history == null)
			push_history = new int[save_count + 1];
		else if (push_history.length <= save_count)
			push_history = Arrays.copyOf(push_history, save_count + 1);
		push_history[save_count] += count;
	}

	/* A layer: what is drawn until the matching restore() is put together on its own (a mode
	 * that erases only erases in the layer) and then drawn as one, with the paint's alpha and
	 * transfer mode. Lottie cuts shapes out of each other this way (mattes and masks); as a plain
	 * save() the cut-out shapes were dropped, e.g. the frame of Bumble's People tab icon. */
	private java.util.BitSet layer_saves = new java.util.BitSet();
	private int layer_depth;

	@Override
	public int saveLayer(float left, float top, float right, float bottom, Paint paint, int flags) {
		int count = save();
		int pushes = native_pushLayer(snapshot, paint != null ? paint.atlPorterDuffMode() : -1, paint != null ? paint.getAlpha() / 255f : 1, left, top, right, bottom);
		if (pushes > 0) {
			addPushes(pushes);
			layer_saves.set(getSaveCount());
			layer_depth++;
		}
		return count;
	}

	@Override
	public int getSaveCount() {
		return state_stack.size();
	}

	@Override
	public void translate(float dx, float dy) {
		atlTrace("translate", dx, dy);
		native_translate(snapshot, dx, dy);
		state_stack.peek().preTranslate(dx, dy);
	}

	@Override
	public void rotate(float degrees) {
		atlTrace("rotate", degrees);
		native_rotate(snapshot, degrees);
		state_stack.peek().preRotate(degrees);
	}

	@Override
	public void scale(float sx, float sy) {
		atlTrace("scale", sx, sy);
		native_scale(snapshot, sx, sy);
		state_stack.peek().preScale(sx, sy);
	}

	@Override
	public void concat(Matrix matrix) {
		atlTrace("concat", matrix);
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
		atlTrace("clipRect", left, top, right, bottom);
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
		atlTrace("clipPath", path);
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
		atlTrace("drawBitmap", bitmap, src, dst, paint);
		if (android.graphics.Canvas.ATL_TRACE && bitmap.getWidth() <= 150)
			System.out.println("SMALLBITMAP drawn " + bitmap.getWidth() + "x" + bitmap.getHeight() + " " + bitmap.getConfig() + " @" + Integer.toHexString(System.identityHashCode(bitmap)) + " src=" + src + " dst=" + dst + " cf=" + (paint == null || paint.getColorFilter() == null ? null : paint.getColorFilter().getClass().getSimpleName()) + " x=" + (paint == null ? -1 : paint.atlPorterDuffMode()));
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

	@Override
	public void drawPath(Path path, Paint paint) {
		atlTrace("drawPath", path, paint);
		if (path == null)
			return;
		/* a path that erases (CLEAR, DST_OUT) does so inside a layer; without one it is left out:
		 * drawn plainly, ShapeableImageView's DST_OUT mask (white, to erase the corners) covered
		 * its image */
		if (paint != null && paint.atlXfermodeErases()) {
			if (layer_depth == 0 || !native_pushCompositePath(snapshot, paint.atlPorterDuffMode(), path.getGskPath(), path.getFillType().fill_rule, paint.paint))
				return;
			drawPathPlain(path, paint);
			native_pop(snapshot, 1);
			return;
		}
		drawPathPlain(path, paint);
	}

	private void drawPathPlain(Path path, Paint paint) {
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
		atlTrace("drawRect", left, top, right, bottom, paint);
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
		atlTrace("drawText", text, x, y, paint);
		if (text == null) {
			new Exception("drawText: text is null; stack trace:").printStackTrace();
			return;
		}
		native_drawText(snapshot, text, x, y, paint != null ? paint.paint : default_paint.paint);
	}

	@Override
	public void drawLine(float startX, float startY, float stopX, float stopY, Paint paint) {
		atlTrace("drawLine", startX, startY, stopX, stopY, paint);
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
		atlTrace("drawRoundRect", left, top, right, bottom, rx, ry, paint);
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
		atlTrace("drawCircle", cx, cy, radius, paint);
		drawRoundRect(cx - radius, cy - radius, cx + radius, cy + radius, radius, radius, paint);
	}

	@Override
	public void drawOval(float left, float top, float right, float bottom, Paint paint) {
		atlTrace("drawOval", left, top, right, bottom, paint);
		drawRoundRect(left, top, right, bottom, (right - left) / 2, (bottom - top) / 2, paint);
	}

	@Override
	public void drawRenderNode(RenderNode node) {
		atlTrace("drawRenderNode", node);
		native_drawRenderNode(snapshot, node.getGskNode());
	}

	@Override
	public void drawRenderNode(android.graphics.RenderNode node) {
		atlTrace("drawRenderNode", node);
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
	protected static native boolean native_pushComposite(long snapshot, int mode, float left, float top, float right, float bottom);
	protected static native boolean native_pushCompositePath(long snapshot, int mode, long path, int fill_rule, long paint);
	protected static native int native_pushLayer(long snapshot, int mode, float alpha, float left, float top, float right, float bottom);
	protected native void native_drawRenderNode(long snapshot, long render_node);
}
