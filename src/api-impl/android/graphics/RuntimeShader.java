package android.graphics;

import android.util.Log;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* An AGSL shader (API 33). AGSL is close to GLSL: ATL translates the source to GLSL (types,
 * main(), `uniform shader` inputs) and runs it with OpenGL in android_graphics_RuntimeShader.c,
 * for RenderEffect.createRuntimeShaderEffect() and as the shader of a Paint (filled paths and
 * rects). A shader that does not compile after the translation is logged once; such an effect
 * passes its input through unchanged and such a paint draws nothing. Inputs other than the
 * content of a runtime shader effect (setInputShader) are not supported yet. */
public class RuntimeShader extends Shader {

	private static final String TAG = "RuntimeShader";

	private final String sksl;
	private final String glsl;
	private final String glslEs; /* for GLSL ES, which converts no int to float */
	private final String[] childShaders;
	private final String[] glslChildShaders; /* their names in the GLSL */
	/* uniform name -> values; ints are kept as floats, android_graphics_RuntimeShader.c converts by the GLSL type */
	private final LinkedHashMap<String, float[]> uniforms = new LinkedHashMap<>();
	private final HashMap<String, Shader> inputs = new HashMap<>();

	private static final HashMap<String, Object[]> translations = new HashMap<>();

	public RuntimeShader(String sksl) {
		if (sksl == null)
			throw new NullPointerException("RuntimeShader requires a non-null AGSL string");
		this.sksl = sksl;
		Object[] t;
		synchronized (translations) {
			t = translations.get(sksl);
			if (t == null) {
				t = translate(sksl);
				translations.put(sksl, t);
			}
		}
		glsl = (String)t[0];
		childShaders = (String[])t[1];
		glslEs = (String)t[2];
		glslChildShaders = (String[])t[3];
	}

	public RuntimeShader(String sksl, boolean forceOpaque) {
		this(sksl);
	}

	/* @hide the GLSL fragment shader body; the header with #version comes from the native side */
	public String atlGetGlsl() {
		return glsl;
	}

	/* @hide */
	public String[] atlGetChildShaders() {
		return childShaders;
	}

	/* @hide */
	public String[] atlGetUniformNames() {
		return uniforms.keySet().toArray(new String[0]);
	}

	/* @hide */
	public float[][] atlGetUniformValues() {
		return uniforms.values().toArray(new float[0][]);
	}

	public void setFloatUniform(String uniformName, float value) {
		setUniform(uniformName, new float[] {value});
	}

	public void setFloatUniform(String uniformName, float value1, float value2) {
		setUniform(uniformName, new float[] {value1, value2});
	}

	public void setFloatUniform(String uniformName, float value1, float value2, float value3) {
		setUniform(uniformName, new float[] {value1, value2, value3});
	}

	public void setFloatUniform(String uniformName, float value1, float value2, float value3, float value4) {
		setUniform(uniformName, new float[] {value1, value2, value3, value4});
	}

	public void setFloatUniform(String uniformName, float[] values) {
		if (values == null)
			throw new NullPointerException("The uniform values parameter must not be null");
		setUniform(uniformName, values.clone());
	}

	public void setIntUniform(String uniformName, int value) {
		setUniform(uniformName, new float[] {value});
	}

	public void setIntUniform(String uniformName, int value1, int value2) {
		setUniform(uniformName, new float[] {value1, value2});
	}

	public void setIntUniform(String uniformName, int value1, int value2, int value3) {
		setUniform(uniformName, new float[] {value1, value2, value3});
	}

	public void setIntUniform(String uniformName, int value1, int value2, int value3, int value4) {
		setUniform(uniformName, new float[] {value1, value2, value3, value4});
	}

	public void setIntUniform(String uniformName, int[] values) {
		if (values == null)
			throw new NullPointerException("The uniform values parameter must not be null");
		float[] f = new float[values.length];
		for (int i = 0; i < values.length; i++)
			f[i] = values[i];
		setUniform(uniformName, f);
	}

	/* layout(color) uniforms: unpremultiplied sRGB, the color space ATL draws in */
	public void setColorUniform(String uniformName, int color) {
		setUniform(uniformName, new float[] {Color.red(color) / 255.f, Color.green(color) / 255.f, Color.blue(color) / 255.f, Color.alpha(color) / 255.f});
	}

	public void setColorUniform(String uniformName, long color) {
		setColorUniform(uniformName, Color.toArgb(color));
	}

	public void setColorUniform(String uniformName, Color color) {
		if (color == null)
			throw new NullPointerException("The color parameter must not be null");
		setColorUniform(uniformName, color.toArgb());
	}

	public void setInputShader(String shaderName, Shader shader) {
		if (shaderName == null)
			throw new NullPointerException("The shaderName parameter must not be null");
		inputs.put(shaderName, shader);
	}

	public void setInputBuffer(String shaderName, BitmapShader shader) {
		setInputShader(shaderName, shader);
	}

	private void setUniform(String uniformName, float[] values) {
		if (uniformName == null)
			throw new NullPointerException("The uniformName parameter must not be null");
		uniforms.put(uniformName, values);
	}

	/* @hide a texture node with the shader's output for the rect (x, y, width, height) in the
	 * shader's coordinates, or 0; child_node (or 0) is the content for the input child_name */
	public long atlRender(String childName, long childNode, float x, float y, float width, float height) {
		return atlRender(atlGetUniformNames(), atlGetUniformValues(), childName, childNode, x, y, width, height);
	}

	/* @hide with the uniforms given, as a RenderEffect keeps them from its creation */
	public long atlRender(String[] uniformNames, float[][] uniformValues, String childName, long childNode, float x, float y, float width, float height) {
		if (glsl == null || width <= 0 || height <= 0)
			return 0;
		String glslChildName = null;
		for (int i = 0; i < childShaders.length; i++) {
			if (!childShaders[i].equals(childName)) {
				warnOnce("input shaders (setInputShader) are not supported, nothing drawn for input " + childShaders[i]);
				return 0;
			}
			glslChildName = glslChildShaders[i];
		}
		return nativeRender(glsl, glslEs, uniformNames, uniformValues, glslChildName, glslChildName != null ? childNode : 0, x, y, width, height);
	}

	private static final java.util.HashSet<String> warnings = new java.util.HashSet<>();

	private void warnOnce(String message) {
		synchronized (warnings) {
			if (warnings.add(sksl + message))
				Log.w(TAG, message);
		}
	}

	/* GLSL ES 3.0 / GLSL 4 keywords and built-in functions that AGSL code may use as names */
	private static final Pattern RESERVED = Pattern.compile("\\b(input|output|sample|filter|texture|smooth|flat|centroid|noperspective|patch|subroutine|invariant|precise|buffer|shared|coherent|volatile|restrict|readonly|writeonly|resource|common|partition|active|superp|atomic_uint|attribute|varying|double|long|unsigned|fixed|cast|namespace|using|sizeof|class|union|enum|typedef|template|this|goto|interface|extern|external|static|public|asm|noinline|packed|[iu]?(?:image|sampler)(?:[123]D|Cube|Buffer|2DRect|External)\\w*|dvec[234]|dmat[234](x[234])?|uvec[234]|uint)\\b");
	private static final Pattern MATRIX = Pattern.compile("\\b(?:half|float)([234])x([234])\\b");
	private static final Pattern VECTOR = Pattern.compile("\\b(half|float|int|bool|short|ushort)([234])\\b");
	private static final Pattern SHADER_UNIFORM = Pattern.compile("\\buniform\\s+shader\\s+(\\w+)\\s*;");
	private static final Pattern LAYOUT = Pattern.compile("\\blayout\\s*\\(\\s*color\\s*\\)\\s*");
	private static final Pattern MAIN = Pattern.compile("\\bvec4\\s+main\\s*\\(");
	private static final Pattern COMMENTS = Pattern.compile("//[^\\n]*|/\\*.*?\\*/", Pattern.DOTALL);

	/* AGSL -> the body of a GLSL fragment shader whose atl_main(vec2) gives the premultiplied color;
	 * returns {glsl or null, the names of the `uniform shader` inputs} */
	static Object[] translate(String sksl) {
		String s = COMMENTS.matcher(sksl).replaceAll(" ");
		s = RESERVED.matcher(s).replaceAll("atl_$1");
		s = LAYOUT.matcher(s).replaceAll("");
		s = MATRIX.matcher(s).replaceAll("mat$1x$2");
		Matcher m = VECTOR.matcher(s);
		StringBuffer sb = new StringBuffer();
		while (m.find()) {
			String base = m.group(1);
			String prefix = base.equals("int") || base.equals("short") || base.equals("ushort") ? "ivec" : base.equals("bool") ? "bvec" : "vec";
			m.appendReplacement(sb, prefix + m.group(2));
		}
		m.appendTail(sb);
		s = sb.toString();
		s = s.replaceAll("\\bhalf\\b", "float").replaceAll("\\b(short|ushort)\\b", "int");
		/* each `uniform shader` becomes a texture with the rect it covers in the shader's coordinates;
		 * outside the rect it is transparent, like the content of a RenderEffect */
		java.util.ArrayList<String> children = new java.util.ArrayList<>();
		java.util.ArrayList<String> glslChildren = new java.util.ArrayList<>();
		m = SHADER_UNIFORM.matcher(s);
		sb = new StringBuffer();
		while (m.find()) {
			String name = m.group(1);
			/* the app's name for setInputShader / createRuntimeShaderEffect, before renaming */
			children.add(name.startsWith("atl_") && RESERVED.matcher(name.substring(4)).matches() ? name.substring(4) : name);
			glslChildren.add(name);
			m.appendReplacement(sb, "uniform sampler2D atl_tex_" + name + "; uniform vec4 atl_rect_" + name + "; "
			                            + "vec4 atl_eval_" + name + "(vec2 p) { vec2 t = (p - atl_rect_" + name + ".xy) / atl_rect_" + name + ".zw; "
			                            + "if (any(lessThan(t, vec2(0.0))) || any(greaterThanEqual(t, vec2(1.0)))) return vec4(0.0); "
			                            + "return texture(atl_tex_" + name + ", t); }");
		}
		m.appendTail(sb);
		s = sb.toString();
		for (String name : glslChildren)
			s = s.replaceAll("\\b" + name + "\\s*\\.\\s*eval\\s*\\(", "atl_eval_" + name + "(");
		if (!MAIN.matcher(s).find()) {
			Log.w(TAG, "no half4/float4 main(float2) in the AGSL shader, not drawn");
			return new Object[] {null, new String[0], null, new String[0]};
		}
		s = MAIN.matcher(s).replaceFirst("vec4 atl_main(");
		return new Object[] {s, children.toArray(new String[0]), promoteIntLiterals(s), glslChildren.toArray(new String[0])};
	}

	private static final Pattern TOKEN = Pattern.compile("\\s+|[A-Za-z_]\\w*|0[xX][0-9a-fA-F]+[uU]?|(?:\\d+\\.\\d*|\\.\\d+|\\d+(?=[eE]))(?:[eE][+-]?\\d+)?[fF]?|\\d+[uU]?|<<=|>>=|\\+\\+|--|<=|>=|==|!=|&&|\\|\\||\\^\\^|[-+*/%&|^<>]=|<<|>>|.", Pattern.DOTALL);
	private static final Pattern INT_TYPE = Pattern.compile("int|ivec[234]");
	private static final Pattern OPERATOR = Pattern.compile("[-+*/%&|^<>!=]=?|<<=?|>>=?|&&|\\|\\||\\^\\^|==|!=|<=|>=|=");
	private static final Pattern INT_ONLY_OPERATOR = Pattern.compile("%=?|<<=?|>>=?|&=?|\\|=?|\\^=?");

	/* AGSL, like desktop GLSL, converts int to float where a float is needed (smoothstep(0, edge, x));
	 * GLSL ES does not. Integer literals become float literals except where an int is meant: array
	 * sizes and indices, statements declaring ints, the operand next to an int variable or to an
	 * int-only operator, case labels and the return of a function returning int. */
	static String promoteIntLiterals(String s) {
		java.util.ArrayList<String> tokens = new java.util.ArrayList<>();
		Matcher m = TOKEN.matcher(s);
		while (m.find())
			tokens.add(m.group());
		java.util.HashSet<String> intVars = new java.util.HashSet<>();
		for (int i = 0; i < tokens.size(); i++) {
			if (!INT_TYPE.matcher(tokens.get(i)).matches())
				continue;
			int j = next(tokens, i);
			if (j < tokens.size() && Character.isJavaIdentifierStart(tokens.get(j).charAt(0)))
				intVars.add(tokens.get(j));
		}
		java.util.HashSet<Integer> intLiterals = new java.util.HashSet<>(); // token indices of literals kept int
		StringBuilder out = new StringBuilder();
		int brackets = 0;
		int parens = 0;
		int braces = 0;
		boolean intStatement = false; // the statement declares ints
		boolean statementStart = true;
		boolean intFunction = false;  // the function being read returns int
		int functionBraces = -1;
		for (int i = 0; i < tokens.size(); i++) {
			String t = tokens.get(i);
			if (Character.isWhitespace(t.charAt(0))) {
				out.append(t);
				continue;
			}
			if (statementStart) {
				intStatement = INT_TYPE.matcher(t).matches() || (t.equals("const") && INT_TYPE.matcher(tokens.get(Math.min(next(tokens, i), tokens.size() - 1))).matches())
				            || (t.equals("return") && intFunction);
				if (braces == 0 && INT_TYPE.matcher(t).matches()) {
					int name = next(tokens, i);
					int paren = next(tokens, name);
					if (paren < tokens.size() && tokens.get(paren).equals("(")) {
						intFunction = true;
						functionBraces = -2;
					}
				}
				statementStart = false;
			}
			switch (t) {
				case "[": brackets++; break;
				case "]": brackets--; break;
				case "(": parens++; break;
				case ")": parens--; break;
				case "{":
					braces++;
					statementStart = true;
					if (functionBraces == -2)
						functionBraces = braces;
					break;
				case "}":
					if (braces == functionBraces) {
						intFunction = false;
						functionBraces = -1;
					}
					braces--;
					statementStart = true;
					break;
				case ";":
					statementStart = true; // also the parts of for (init; condition; step)
					break;
			}
			if (t.equals("return") && intFunction)
				intStatement = true;
			if (t.matches("\\d+")) {
				if (brackets == 0 && !intStatement && !intContext(tokens, i, intVars, intLiterals))
					t = t + ".0";
				else
					intLiterals.add(i);
			}
			out.append(t);
		}
		return out.toString();
	}

	private static int next(java.util.List<String> tokens, int i) {
		i++;
		while (i < tokens.size() && Character.isWhitespace(tokens.get(i).charAt(0)))
			i++;
		return i;
	}

	private static int previous(java.util.List<String> tokens, int i) {
		i--;
		while (i >= 0 && Character.isWhitespace(tokens.get(i).charAt(0)))
			i--;
		return i;
	}

	/* an int variable, an integer literal kept int, an int-only operator or `case` next to the literal at i */
	private static boolean intContext(java.util.List<String> tokens, int i, java.util.Set<String> intVars, java.util.Set<Integer> intLiterals) {
		int p = previous(tokens, i);
		/* a sign belongs to the literal when an operator, a bracket, a comma or return comes before it */
		if (p >= 0 && (tokens.get(p).equals("-") || tokens.get(p).equals("+"))) {
			int pp = previous(tokens, p);
			if (pp < 0 || OPERATOR.matcher(tokens.get(pp)).matches() || "(,[{?:".contains(tokens.get(pp)) || tokens.get(pp).equals("return"))
				p = pp;
		}
		if (p >= 0) {
			String op = tokens.get(p);
			if (op.equals("case") || INT_ONLY_OPERATOR.matcher(op).matches())
				return true;
			if (OPERATOR.matcher(op).matches()) {
				int q = previous(tokens, p);
				if (q >= 0 && (intVars.contains(tokens.get(q)) || intLiterals.contains(q)))
					return true;
			}
		}
		int n = next(tokens, i);
		if (n < tokens.size()) {
			String op = tokens.get(n);
			if (INT_ONLY_OPERATOR.matcher(op).matches())
				return true;
			if (OPERATOR.matcher(op).matches() && !op.equals("=")) {
				int q = next(tokens, n);
				if (q < tokens.size() && intVars.contains(tokens.get(q)))
					return true;
			}
		}
		return false;
	}

	/* @hide */
	public static void atlUnref(long node) {
		nativeUnref(node);
	}

	private static native void nativeUnref(long node);
	private static native long nativeRender(String glsl, String glslEs, String[] uniformNames, float[][] uniformValues, String childName, long childNode, float x, float y, float width, float height);
}
