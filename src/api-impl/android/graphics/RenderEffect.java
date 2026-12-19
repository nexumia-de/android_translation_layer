package android.graphics;

import android.util.Log;

/* Applied by android.view.RenderNode to the node's content (the rect 0, 0, width, height):
 * blur (GSK blur with one radius, the larger of x and y; the edge treatment is not used),
 * color filters that are a color matrix, offset, chains and runtime shaders (RuntimeShader).
 * Other effects (bitmap, shader, blend mode) pass the content through. */
public final class RenderEffect {

	private static final String TAG = "RenderEffect";

	private static final int BLUR = 1;
	private static final int COLOR_FILTER = 2;
	private static final int OFFSET = 3;
	private static final int CHAIN = 4;
	private static final int RUNTIME_SHADER = 5;
	private static final int UNSUPPORTED = 6;

	private final int type;
	private final RenderEffect input; // applied first; null: the node's content
	private RenderEffect outer;       // CHAIN
	private float x, y;               // BLUR radii, OFFSET
	private ColorFilter colorFilter;
	private RuntimeShader shader;
	private String uniformShaderName;
	private String[] uniformNames;     // RUNTIME_SHADER: the uniforms when the effect was made, as on Android
	private float[][] uniformValues;

	private static boolean warnedUnsupported;

	private RenderEffect(int type, RenderEffect input) {
		this.type = type;
		this.input = input;
	}

	public static RenderEffect createBlurEffect(float radiusX, float radiusY, Shader.TileMode edgeTreatment) {
		return createBlurEffect(radiusX, radiusY, null, edgeTreatment);
	}

	public static RenderEffect createBlurEffect(float radiusX, float radiusY, RenderEffect inputEffect, Shader.TileMode edgeTreatment) {
		RenderEffect effect = new RenderEffect(BLUR, inputEffect);
		effect.x = radiusX;
		effect.y = radiusY;
		return effect;
	}

	public static RenderEffect createColorFilterEffect(ColorFilter colorFilter) {
		return createColorFilterEffect(colorFilter, null);
	}

	public static RenderEffect createColorFilterEffect(ColorFilter colorFilter, RenderEffect renderEffect) {
		RenderEffect effect = new RenderEffect(COLOR_FILTER, renderEffect);
		effect.colorFilter = colorFilter;
		return effect;
	}

	public static RenderEffect createOffsetEffect(float offsetX, float offsetY) {
		return createOffsetEffect(offsetX, offsetY, null);
	}

	public static RenderEffect createOffsetEffect(float offsetX, float offsetY, RenderEffect input) {
		RenderEffect effect = new RenderEffect(OFFSET, input);
		effect.x = offsetX;
		effect.y = offsetY;
		return effect;
	}

	public static RenderEffect createChainEffect(RenderEffect outer, RenderEffect inner) {
		RenderEffect effect = new RenderEffect(CHAIN, inner);
		effect.outer = outer;
		return effect;
	}

	public static RenderEffect createRuntimeShaderEffect(RuntimeShader shader, String uniformShaderName) {
		RenderEffect effect = new RenderEffect(RUNTIME_SHADER, null);
		effect.shader = shader;
		effect.uniformShaderName = uniformShaderName;
		effect.uniformNames = shader.atlGetUniformNames();
		effect.uniformValues = shader.atlGetUniformValues();
		return effect;
	}

	public static RenderEffect createBitmapEffect(Bitmap bitmap) {
		return new RenderEffect(UNSUPPORTED, null);
	}

	public static RenderEffect createBitmapEffect(Bitmap bitmap, Rect src, Rect dst) {
		return new RenderEffect(UNSUPPORTED, null);
	}

	public static RenderEffect createShaderEffect(Shader shader) {
		return new RenderEffect(UNSUPPORTED, null);
	}

	public static RenderEffect createBlendModeEffect(RenderEffect dst, RenderEffect src, BlendMode blendMode) {
		return new RenderEffect(UNSUPPORTED, null);
	}

	/* @hide the GSK node with this effect applied to node (consumed), whose content is the rect 0, 0, width, height */
	public long atlApply(long node, float width, float height) {
		if (input != null)
			node = input.atlApply(node, width, height);
		switch (type) {
			case BLUR:
				return nativeBlur(node, width, height, Math.max(x, y));
			case COLOR_FILTER: {
				float[] matrix = colorFilter != null ? colorFilter.toColorMatrix() : null;
				return matrix != null ? nativeColorMatrix(node, matrix) : node;
			}
			case OFFSET:
				return nativeOffset(node, x, y);
			case CHAIN:
				return outer != null ? outer.atlApply(node, width, height) : node;
			case RUNTIME_SHADER: {
				long result = shader.atlRender(uniformNames, uniformValues, uniformShaderName, node, 0, 0, width, height);
				if (result == 0)
					return node;
				nativeUnref(node);
				return result;
			}
			default:
				if (!warnedUnsupported) {
					warnedUnsupported = true;
					Log.w(TAG, "bitmap, shader and blend mode effects are not supported, content drawn without them");
				}
				return node;
		}
	}

	private static native long nativeBlur(long node, float width, float height, float radius);
	private static native long nativeColorMatrix(long node, float[] matrix);
	private static native long nativeOffset(long node, float dx, float dy);
	private static native void nativeUnref(long node);
}
