package de.nexumia.atl.conformance;

import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.RectF;
import android.test.AndroidTestCase;

/** android.graphics.Matrix against the arithmetic it stands for, and Path.transform(). */
public class MatrixTest extends AndroidTestCase {
	/* reference: row-major 3x3 affine {a, b, tx, c, d, ty} */
	static double[] mul(double[] m, double[] n) { // m * n (n applied first)
		return new double[] {m[0] * n[0] + m[1] * n[3], m[0] * n[1] + m[1] * n[4], m[0] * n[2] + m[1] * n[5] + m[2],
		                     m[3] * n[0] + m[4] * n[3], m[3] * n[1] + m[4] * n[4], m[3] * n[2] + m[4] * n[5] + m[5]};
	}
	static double[] tr(double x, double y) { return new double[] {1, 0, x, 0, 1, y}; }
	static double[] sc(double x, double y) { return new double[] {x, 0, 0, 0, y, 0}; }
	static double[] rot(double deg) { double r = Math.toRadians(deg); return new double[] {Math.cos(r), -Math.sin(r), 0, Math.sin(r), Math.cos(r), 0}; }
	static double[] about(double[] m, double px, double py) { return mul(tr(px, py), mul(m, tr(-px, -py))); }
	static double[] skew(double kx, double ky) { return new double[] {1, kx, 0, ky, 1, 0}; }
	private final StringBuilder out = new StringBuilder();
	private void check(String name, Matrix m, double[] ref) {
		float[] p = {7, 11};
		m.mapPoints(p);
		double x = ref[0] * 7 + ref[1] * 11 + ref[2], y = ref[3] * 7 + ref[4] * 11 + ref[5];
		float[] v = new float[9];
		m.getValues(v);
		boolean okPoint = Math.abs(p[0] - x) < 0.01 && Math.abs(p[1] - y) < 0.01;
		boolean okValues = Math.abs(v[0] - ref[0]) < 0.01 && Math.abs(v[1] - ref[1]) < 0.01 && Math.abs(v[2] - ref[2]) < 0.01 && Math.abs(v[3] - ref[3]) < 0.01 && Math.abs(v[4] - ref[4]) < 0.01 && Math.abs(v[5] - ref[5]) < 0.01;
		RectF r = new RectF(-5.5f, -11, 5.5f, 0);
		m.mapRect(r);
		Path path = new Path();
		path.addRect(-5.5f, -11, 5.5f, 0, Path.Direction.CW);
		path.transform(m);
		RectF pb = new RectF();
		path.computeBounds(pb, true);
		boolean okPath = Math.abs(pb.left - r.left) < 0.01 && Math.abs(pb.top - r.top) < 0.01;
		if (!okPoint || !okValues || !okPath)
			out.append("MISMATCH " + name + ": point " + p[0] + "," + p[1] + " expected " + x + "," + y + " values " + java.util.Arrays.toString(v) + " mapRect " + r + " path " + pb + "\n");
	}

	public void testMatrix() {
		double[] base = mul(tr(36, 36), sc(3, 3));
		Matrix m;
		try { m = new Matrix(); m.setScale(3, 3); m.postTranslate(36, 36); check("setScale+postTranslate", m, base); } catch (Throwable t) { out.append("ERROR setScale+postTranslate: " + t + "\n"); }
		try { m = new Matrix(); m.setTranslate(36, 36); m.preScale(3, 3); check("setTranslate+preScale", m, base); } catch (Throwable t) { out.append("ERROR setTranslate+preScale: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); check("setValues", m, base); } catch (Throwable t) { out.append("ERROR setValues: " + t + "\n"); }
		try { m = new Matrix(); m.setScale(2, 3, 10, 20); check("setScale pivot", m, about(sc(2, 3), 10, 20)); } catch (Throwable t) { out.append("ERROR setScale pivot: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.preScale(2, 3, 10, 20); check("preScale pivot", m, mul(base, about(sc(2, 3), 10, 20))); } catch (Throwable t) { out.append("ERROR preScale pivot: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.postScale(2, 3, 10, 20); check("postScale pivot", m, mul(about(sc(2, 3), 10, 20), base)); } catch (Throwable t) { out.append("ERROR postScale pivot: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.preScale(2, 3); check("preScale", m, mul(base, sc(2, 3))); } catch (Throwable t) { out.append("ERROR preScale: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.postScale(2, 3); check("postScale", m, mul(sc(2, 3), base)); } catch (Throwable t) { out.append("ERROR postScale: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.preTranslate(5, 6); check("preTranslate", m, mul(base, tr(5, 6))); } catch (Throwable t) { out.append("ERROR preTranslate: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.postTranslate(5, 6); check("postTranslate", m, mul(tr(5, 6), base)); } catch (Throwable t) { out.append("ERROR postTranslate: " + t + "\n"); }
		try { m = new Matrix(); m.setRotate(30, 10, 20); check("setRotate pivot", m, about(rot(30), 10, 20)); } catch (Throwable t) { out.append("ERROR setRotate pivot: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.preRotate(30, 10, 20); check("preRotate pivot", m, mul(base, about(rot(30), 10, 20))); } catch (Throwable t) { out.append("ERROR preRotate pivot: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.postRotate(30, 10, 20); check("postRotate pivot", m, mul(about(rot(30), 10, 20), base)); } catch (Throwable t) { out.append("ERROR postRotate pivot: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.preRotate(30); check("preRotate", m, mul(base, rot(30))); } catch (Throwable t) { out.append("ERROR preRotate: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.postRotate(30); check("postRotate", m, mul(rot(30), base)); } catch (Throwable t) { out.append("ERROR postRotate: " + t + "\n"); }
		Matrix a = new Matrix(); a.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1});
		Matrix b = new Matrix(); b.setValues(new float[] {2, 0, 5, 0, 4, 6, 0, 0, 1});
		double[] rb = {2, 0, 5, 0, 4, 6};
		try { m = new Matrix(); m.setConcat(a, b); check("setConcat", m, mul(base, rb)); } catch (Throwable t) { out.append("ERROR setConcat: " + t + "\n"); }
		try { m = new Matrix(a); m.preConcat(b); check("preConcat", m, mul(base, rb)); } catch (Throwable t) { out.append("ERROR preConcat: " + t + "\n"); }
		try { m = new Matrix(a); m.postConcat(b); check("postConcat", m, mul(rb, base)); } catch (Throwable t) { out.append("ERROR postConcat: " + t + "\n"); }
		try { m = new Matrix(); m.set(a); check("set", m, base); } catch (Throwable t) { out.append("ERROR set: " + t + "\n"); }
		try { m = new Matrix(); m.setRectToRect(new RectF(0, 0, 24, 24), new RectF(10, 20, 82, 92), Matrix.ScaleToFit.FILL); check("setRectToRect", m, mul(tr(10, 20), sc(3, 3))); } catch (Throwable t) { out.append("ERROR setRectToRect: " + t + "\n"); }
		try { m = new Matrix(); a.invert(m); check("invert", m, new double[] {1 / 3.0, 0, -12, 0, 1 / 3.0, -12}); } catch (Throwable t) { out.append("ERROR invert: " + t + "\n"); }
		try { m = new Matrix(); m.setSinCos(0.5f, 0.8660254f, 10, 20); check("setSinCos pivot", m, about(rot(30), 10, 20)); } catch (Throwable t) { out.append("ERROR setSinCos pivot: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.reset(); m.postScale(3, 3); m.postTranslate(36, 36); check("reset+post", m, base); } catch (Throwable t) { out.append("ERROR reset+post: " + t + "\n"); }
		try { m = new Matrix(); m.setValues(new float[] {3, 0, 36, 0, 3, 36, 0, 0, 1}); m.setRotate(30); check("setRotate", m, rot(30)); } catch (Throwable t) { out.append("ERROR setRotate: " + t + "\n"); }
		try { m = new Matrix(); m.setSinCos(0.5f, 0.8660254f); check("setSinCos", m, rot(30)); } catch (Throwable t) { out.append("ERROR setSinCos: " + t + "\n"); }
		try { m = new Matrix(); m.setSkew(0.5f, 0.25f); check("setSkew", m, skew(0.5, 0.25)); } catch (Throwable t) { out.append("ERROR setSkew: " + t + "\n"); }
		try { m = new Matrix(); m.setSkew(0.5f, 0.25f, 10, 20); check("setSkew pivot", m, about(skew(0.5, 0.25), 10, 20)); } catch (Throwable t) { out.append("ERROR setSkew pivot: " + t + "\n"); }
		try { m = new Matrix(a); m.preSkew(0.5f, 0.25f); check("preSkew", m, mul(base, skew(0.5, 0.25))); } catch (Throwable t) { out.append("ERROR preSkew: " + t + "\n"); }
		try { m = new Matrix(a); m.postSkew(0.5f, 0.25f, 10, 20); check("postSkew pivot", m, mul(about(skew(0.5, 0.25), 10, 20), base)); } catch (Throwable t) { out.append("ERROR postSkew pivot: " + t + "\n"); }
		try { m = new Matrix(a); check("copy constructor", m, base); } catch (Throwable t) { out.append("ERROR copy constructor: " + t + "\n"); }
		try { m = new Matrix(a); m.setConcat(m, b); check("setConcat into an operand", m, mul(base, rb)); } catch (Throwable t) { out.append("ERROR setConcat into an operand: " + t + "\n"); }
		/* a path with curves, transformed, and added with a matrix */
		Path src = new Path();
		src.moveTo(0, 0); src.rCubicTo(3, 0, 5.5f, -2.5f, 5.5f, -5.5f); src.cubicTo(5.5f, -8.5f, 3, -11, 0, -11); src.close();
		Path dst = new Path();
		try {
		dst.addRect(100, 100, 200, 200, Path.Direction.CW); // replaced by the result
		src.transform(a, dst);
		RectF sb = new RectF(); src.computeBounds(sb, true);
		if (Math.abs(sb.left) > 0.01 || Math.abs(sb.top + 11) > 0.01) out.append("MISMATCH transform(m, dst) changed the source: " + sb + "\n");
		RectF pb = new RectF(); dst.computeBounds(pb, true);
		if (Math.abs(pb.left - 36) > 0.01 || Math.abs(pb.bottom - 36) > 0.01 || Math.abs(pb.right - 52.5) > 0.01) out.append("MISMATCH transform(m, dst): " + pb + "\n");
		Path added = new Path();
		added.addPath(src, a);
		added.computeBounds(pb, true);
		if (Math.abs(pb.left - 36) > 0.01 || Math.abs(pb.bottom - 36) > 0.01) out.append("MISMATCH addPath(src, m): " + pb + "\n");
		Path off = new Path(src);
		off.offset(36, 36);
		off.computeBounds(pb, true);
		if (Math.abs(pb.left - 36) > 0.01 || Math.abs(pb.bottom - 36) > 0.01) out.append("MISMATCH offset: " + pb + "\n");
		} catch (Throwable t) { out.append("ERROR path: " + t + "\n"); }
		assertEquals("", out.toString());
	}
}
