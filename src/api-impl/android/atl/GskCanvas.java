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
	/*
	 * Translations not given to the snapshot (and to the level's matrix) yet, per save level.
	 * Compose draws each node between translate(x, y) and translate(-x, -y), most of them
	 * without drawing anything themselves, and each translation was two JNI calls and a
	 * transform in GTK (Duolingo's home screen: a quarter of a Compose pass). They are given
	 * to GTK, as one, when something is drawn, clipped or transformed otherwise. A level made
	 * by save() starts with its parent's pending translation; restore() drops the level's own.
	 */
	private float[] pending_dx = new float[8];
	private float[] pending_dy = new float[8];
	/* the snapshot the pending translations are for: a translation made before the snapshot
	 * was exchanged (the view's canvas drawn again, a bitmap's pixels converted) went to the old
	 * one, as it did before translations were deferred, and stays only in the matrices */
	private long pending_snapshot;

	private static Paint default_paint = new Paint();

	@Export
	public GskCanvas(long snapshot) {
		this.snapshot = snapshot;
		state_stack.push(new Matrix());
	}

	private void pendingForSnapshot() {
		if (snapshot == pending_snapshot)
			return;
		for (int i = 0; i < state_stack.size(); i++) {
			if (pending_dx[i] != 0 || pending_dy[i] != 0)
				state_stack.get(i).preTranslate(pending_dx[i], pending_dy[i]);
			pending_dx[i] = pending_dy[i] = 0;
		}
		pending_snapshot = snapshot;
	}

	/* gives the pending translation of the current level to the snapshot and the matrix */
	private void applyTranslation() {
		pendingForSnapshot();
		int level = state_stack.size() - 1;
		float dx = pending_dx[level], dy = pending_dy[level];
		if (dx == 0 && dy == 0)
			return;
		pending_dx[level] = pending_dy[level] = 0;
		native_translate(snapshot, dx, dy);
		state_stack.peek().preTranslate(dx, dy);
	}

	/** The snapshot to draw into at the canvas' current transform, for native drawing code. */
	public long atlSnapshot() {
		applyTranslation();
		return snapshot;
	}

	@Override
	public int save() {
		pendingForSnapshot();
		native_save(snapshot);
		int level = state_stack.size();
		state_stack.push(new Matrix(state_stack.peek()));
		if (level >= pending_dx.length) {
			pending_dx = Arrays.copyOf(pending_dx, level * 2);
			pending_dy = Arrays.copyOf(pending_dy, level * 2);
		}
		pending_dx[level] = pending_dx[level - 1];
		pending_dy[level] = pending_dy[level - 1];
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
		pending_dx[save_count - 1] = pending_dy[save_count - 1] = 0;
		state_stack.pop();
		native_restore(snapshot);
	}

	@Override
	public int getSaveCount() {
		return state_stack.size();
	}

	@Override
	public void translate(float dx, float dy) {
		pendingForSnapshot();
		int level = state_stack.size() - 1;
		pending_dx[level] += dx;
		pending_dy[level] += dy;
	}

	@Override
	public void rotate(float degrees) {
		applyTranslation();
		native_rotate(snapshot, degrees);
		state_stack.peek().preRotate(degrees);
	}

	@Override
	public void scale(float sx, float sy) {
		applyTranslation();
		native_scale(snapshot, sx, sy);
		state_stack.peek().preScale(sx, sy);
	}

	@Override
	public void concat(Matrix matrix) {
		if (matrix != null) {
			applyTranslation();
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
		pendingForSnapshot();
		matrix.set(state_stack.peek());
		int level = state_stack.size() - 1;
		if (pending_dx[level] != 0 || pending_dy[level] != 0)
			matrix.preTranslate(pending_dx[level], pending_dy[level]);
	}

	@Override
	public boolean clipRect(float left, float top, float right, float bottom) {
		applyTranslation();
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
		applyTranslation();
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
		applyTranslation();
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
		applyTranslation();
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
		applyTranslation();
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
		applyTranslation();
		if (text == null) {
			new Exception("drawText: text is null; stack trace:").printStackTrace();
			return;
		}
		native_drawText(snapshot, text, x, y, paint != null ? paint.paint : default_paint.paint);
	}

	@Override
	public void drawLine(float startX, float startY, float stopX, float stopY, Paint paint) {
		applyTranslation();
		native_drawLine(snapshot, startX, startY, stopX, stopY, paint != null ? paint.paint : default_paint.paint);
	}

	@Override
	public void drawLines(float[] points, int offset, int count, Paint paint) {
		applyTranslation();
		if (offset + count < 0 /* overflow */ || offset + count > points.length)
			throw new ArrayIndexOutOfBoundsException();
		native_drawLines(snapshot, points, offset, count, paint != null ? paint.paint : default_paint.paint);
	}

	@Override
	public void drawRoundRect(float left, float top, float right, float bottom, float rx, float ry, Paint paint) {
		applyTranslation();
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
		applyTranslation();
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
	protected static native boolean native_pushComposite(long snapshot, int mode, float left, float top, float right, float bottom);
	protected native void native_drawRenderNode(long snapshot, long render_node);
}
