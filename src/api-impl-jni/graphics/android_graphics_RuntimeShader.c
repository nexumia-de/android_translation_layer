/*
 * AGSL shaders (android.graphics.RuntimeShader), translated to GLSL in RuntimeShader.java, run
 * with OpenGL in a GDK context of the app's display, and RenderEffect's other effects as GSK nodes.
 *
 * A shader is drawn into a GL texture, which a texture node shows: the node's rect in the shader's
 * coordinates, at the scale of the app's window. The content a runtime shader effect works on
 * (its `uniform shader`) is drawn into a texture by the off-screen GPU renderer first. All of it
 * runs on the main thread, where GTK draws the app's views; elsewhere nothing is drawn (0).
 */

#define GL_GLEXT_PROTOTYPES
#include <GL/gl.h>
#include <GL/glext.h>
#include <math.h>
#include <string.h>

#include <gtk/gtk.h>

#include "../defines.h"
#include "ColorFilter.h"
#include "off_screen_renderer.h"

#include "../generated_headers/android_graphics_RenderEffect.h"
#include "../generated_headers/android_graphics_RuntimeShader.h"

extern GThread *main_thread_id;

/* larger shader outputs are drawn at a lower scale */
#define MAX_TEXTURE_SIDE 8192

struct uniform {
	GLint location;
	GLenum type;
	GLint size;
};

struct program {
	GLuint id; /* 0: did not compile */
	GHashTable *uniforms; /* name (without [0]) -> struct uniform */
};

static GdkGLContext *context;
static gboolean context_failed;
static GHashTable *programs; /* GLSL body -> struct program */
static GLuint vertex_array;

static GdkGLContext *shader_context(void)
{
	if (!context && !context_failed) {
		GError *error = NULL;
		context = gdk_display_create_gl_context(gdk_display_get_default(), &error);
		if (context && !gdk_gl_context_realize(context, &error))
			g_clear_object(&context);
		if (!context) {
			g_warning("RuntimeShader: no OpenGL context, AGSL shaders are not drawn: %s", error ? error->message : "");
			g_clear_error(&error);
			context_failed = TRUE;
		}
	}
	return context;
}

/* desktop GLSL converts int to float implicitly like AGSL (smoothstep(0, edge, x)); for GLSL ES,
 * RuntimeShader.java makes the integer literals float literals where a float is meant */
static const char *glsl_header(void)
{
	if (gdk_gl_context_get_api(context) == GDK_GL_API_GLES)
		return "#version 300 es\nprecision highp float;\nprecision highp int;\n";
	int major, minor;
	gdk_gl_context_get_version(context, &major, &minor);
	return major >= 4 ? "#version 400 core\n" : "#version 330 core\n";
}

static GLuint compile(GLenum type, const char *source, const char *glsl_body)
{
	GLuint shader = glCreateShader(type);
	glShaderSource(shader, 1, &source, NULL);
	glCompileShader(shader);
	GLint ok = 0;
	glGetShaderiv(shader, GL_COMPILE_STATUS, &ok);
	if (!ok) {
		char log[4096] = "";
		glGetShaderInfoLog(shader, sizeof(log), NULL, log);
		g_warning("RuntimeShader: the AGSL shader does not compile as GLSL, not drawn:\n%s\n%s", log, glsl_body ? glsl_body : source);
		glDeleteShader(shader);
		return 0;
	}
	return shader;
}

static struct program *get_program(const char *glsl_body)
{
	if (!programs)
		programs = g_hash_table_new(g_str_hash, g_str_equal);
	struct program *program = g_hash_table_lookup(programs, glsl_body);
	if (program)
		return program;
	program = g_new0(struct program, 1);
	program->uniforms = g_hash_table_new_full(g_str_hash, g_str_equal, g_free, g_free);
	g_hash_table_insert(programs, g_strdup(glsl_body), program);

	const char *header = glsl_header();
	char *vertex_source = g_strconcat(header,
	                                  "void main() {\n"
	                                  "  vec2 corner = vec2(float((gl_VertexID & 1) * 4 - 1), float((gl_VertexID & 2) * 2 - 1));\n"
	                                  "  gl_Position = vec4(corner, 0.0, 1.0);\n"
	                                  "}\n", NULL);
	/* gl_FragCoord counts rows from the texture's first row, which GTK shows at the top */
	char *fragment_source = g_strconcat(header,
	                                    "uniform float atl_scale;\nuniform vec2 atl_origin;\nout vec4 atl_frag_color;\n",
	                                    glsl_body,
	                                    "\nvoid main() {\n"
	                                    "  atl_frag_color = vec4(atl_main(atl_origin + gl_FragCoord.xy / atl_scale));\n"
	                                    "}\n", NULL);
	GLuint vertex = compile(GL_VERTEX_SHADER, vertex_source, NULL);
	GLuint fragment = vertex ? compile(GL_FRAGMENT_SHADER, fragment_source, glsl_body) : 0;
	g_free(vertex_source);
	g_free(fragment_source);
	if (vertex && fragment) {
		GLuint id = glCreateProgram();
		glAttachShader(id, vertex);
		glAttachShader(id, fragment);
		glLinkProgram(id);
		GLint ok = 0;
		glGetProgramiv(id, GL_LINK_STATUS, &ok);
		if (ok) {
			program->id = id;
		} else {
			char log[4096] = "";
			glGetProgramInfoLog(id, sizeof(log), NULL, log);
			g_warning("RuntimeShader: the AGSL shader does not link as GLSL, not drawn:\n%s", log);
			glDeleteProgram(id);
		}
	}
	if (vertex)
		glDeleteShader(vertex);
	if (fragment)
		glDeleteShader(fragment);
	if (program->id) {
		GLint count = 0;
		glGetProgramiv(program->id, GL_ACTIVE_UNIFORMS, &count);
		for (GLint i = 0; i < count; i++) {
			char name[256];
			GLsizei length = 0;
			struct uniform *uniform = g_new0(struct uniform, 1);
			glGetActiveUniform(program->id, i, sizeof(name), &length, &uniform->size, &uniform->type, name);
			uniform->location = glGetUniformLocation(program->id, name);
			char *bracket = strchr(name, '[');
			if (bracket)
				*bracket = '\0';
			g_hash_table_insert(program->uniforms, g_strdup(name), uniform);
		}
	}
	return program;
}

static void set_uniform(struct uniform *uniform, const float *v, int n)
{
	int components;
	switch (uniform->type) {
		case GL_FLOAT: case GL_INT: case GL_BOOL: components = 1; break;
		case GL_FLOAT_VEC2: case GL_INT_VEC2: case GL_BOOL_VEC2: components = 2; break;
		case GL_FLOAT_VEC3: case GL_INT_VEC3: case GL_BOOL_VEC3: components = 3; break;
		case GL_FLOAT_VEC4: case GL_INT_VEC4: case GL_BOOL_VEC4: case GL_FLOAT_MAT2: components = 4; break;
		case GL_FLOAT_MAT3: components = 9; break;
		case GL_FLOAT_MAT4: components = 16; break;
		default: return;
	}
	int count = MIN(n / components, uniform->size);
	if (count <= 0)
		return;
	switch (uniform->type) {
		case GL_FLOAT: glUniform1fv(uniform->location, count, v); return;
		case GL_FLOAT_VEC2: glUniform2fv(uniform->location, count, v); return;
		case GL_FLOAT_VEC3: glUniform3fv(uniform->location, count, v); return;
		case GL_FLOAT_VEC4: glUniform4fv(uniform->location, count, v); return;
		case GL_FLOAT_MAT2: glUniformMatrix2fv(uniform->location, count, GL_FALSE, v); return;
		case GL_FLOAT_MAT3: glUniformMatrix3fv(uniform->location, count, GL_FALSE, v); return;
		case GL_FLOAT_MAT4: glUniformMatrix4fv(uniform->location, count, GL_FALSE, v); return;
	}
	GLint *ints = g_new(GLint, count * components);
	for (int i = 0; i < count * components; i++)
		ints[i] = (GLint)lrintf(v[i]);
	switch (components) {
		case 1: glUniform1iv(uniform->location, count, ints); break;
		case 2: glUniform2iv(uniform->location, count, ints); break;
		case 3: glUniform3iv(uniform->location, count, ints); break;
		case 4: glUniform4iv(uniform->location, count, ints); break;
	}
	g_free(ints);
}

/* the scale of the app's window: the shader's output is drawn at the screen's resolution */
static double window_scale(void)
{
	double scale = 1.0;
	GListModel *toplevels = gtk_window_get_toplevels();
	guint n = g_list_model_get_n_items(toplevels);
	for (guint i = 0; i < n; i++) {
		GtkWidget *window = g_list_model_get_item(toplevels, i);
		GdkSurface *surface = gtk_widget_get_realized(window) ? gtk_native_get_surface(GTK_NATIVE(window)) : NULL;
		if (surface)
			scale = MAX(scale, gdk_surface_get_scale(surface));
		g_object_unref(window);
	}
	return scale;
}

static GLuint new_texture(int width, int height, const void *pixels, int row_length)
{
	GLuint texture;
	glGenTextures(1, &texture);
	glBindTexture(GL_TEXTURE_2D, texture);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
	glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
	glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
	glPixelStorei(GL_UNPACK_ROW_LENGTH, row_length);
	glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
	glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
	return texture;
}

/* the content node's rect in the shader's coordinates, at the scale, as a GL texture (0 if none) */
static GLuint content_texture(GskRenderNode *content, float x, float y, double scale, int width, int height)
{
	GskRenderer *renderer = atl_off_screen_renderer();
	if (!renderer)
		return 0;
	GskTransform *transform = gsk_transform_scale(NULL, scale, scale);
	transform = gsk_transform_translate(transform, &GRAPHENE_POINT_INIT(-x, -y));
	GskRenderNode *scaled = gsk_transform_node_new(content, transform);
	gsk_transform_unref(transform);
	GdkTexture *texture = gsk_renderer_render_texture(renderer, scaled, &GRAPHENE_RECT_INIT(0, 0, width, height));
	gsk_render_node_unref(scaled);
	if (!texture) {
		gdk_gl_context_make_current(context);
		return 0;
	}
	GdkTextureDownloader *downloader = gdk_texture_downloader_new(texture);
	gdk_texture_downloader_set_format(downloader, GDK_MEMORY_R8G8B8A8_PREMULTIPLIED);
	gsize stride;
	GBytes *bytes = gdk_texture_downloader_download_bytes(downloader, &stride);
	gdk_texture_downloader_free(downloader);
	/* GTK draws and downloads with the display's own GL context and may leave it current */
	gdk_gl_context_make_current(context);
	GLuint id = new_texture(gdk_texture_get_width(texture), gdk_texture_get_height(texture), g_bytes_get_data(bytes, NULL), stride / 4);
	g_bytes_unref(bytes);
	g_object_unref(texture);
	return id;
}

struct output {
	GLuint texture;
	GLsync sync;
};

static void output_free(gpointer data)
{
	struct output *output = data;
	gdk_gl_context_make_current(context);
	glDeleteTextures(1, &output->texture);
	glDeleteSync(output->sync);
	gdk_gl_context_clear_current();
	g_free(output);
}

JNIEXPORT jlong JNICALL Java_android_graphics_RuntimeShader_nativeRender(JNIEnv *env, jclass class, jstring glsl_jstr, jstring glsl_es_jstr, jobjectArray uniform_names, jobjectArray uniform_values,
                                                                         jstring child_name_jstr, jlong child_node_ptr, jfloat x, jfloat y, jfloat width, jfloat height)
{
	if (g_thread_self() != main_thread_id) {
		static gboolean warned;
		if (!warned)
			g_warning("RuntimeShader: drawn off the main thread, not drawn");
		warned = TRUE;
		return 0;
	}
	if (!shader_context())
		return 0;
	double scale = window_scale();
	scale = MIN(scale, MAX_TEXTURE_SIDE / MAX(width, height));
	int pixel_width = MAX(1, (int)ceil(width * scale));
	int pixel_height = MAX(1, (int)ceil(height * scale));

	gdk_gl_context_make_current(context);
	jstring body_jstr = gdk_gl_context_get_api(context) == GDK_GL_API_GLES ? glsl_es_jstr : glsl_jstr;
	const char *glsl = (*env)->GetStringUTFChars(env, body_jstr, NULL);
	struct program *program = get_program(glsl);
	(*env)->ReleaseStringUTFChars(env, body_jstr, glsl);
	if (!program->id) {
		gdk_gl_context_clear_current();
		return 0;
	}

	GLuint input = 0;
	if (child_node_ptr && child_name_jstr) {
		input = content_texture(_PTR(child_node_ptr), x, y, scale, pixel_width, pixel_height);
		if (!input) {
			gdk_gl_context_clear_current();
			return 0;
		}
	}
	GLuint output = new_texture(pixel_width, pixel_height, NULL, 0);
	GLuint framebuffer;
	glGenFramebuffers(1, &framebuffer);
	glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
	glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, output, 0);
	if (!vertex_array)
		glGenVertexArrays(1, &vertex_array);
	glBindVertexArray(vertex_array);
	glViewport(0, 0, pixel_width, pixel_height);
	glDisable(GL_BLEND);
	glDisable(GL_SCISSOR_TEST);
	glDisable(GL_DEPTH_TEST);
	glUseProgram(program->id);

	struct uniform *uniform;
	if ((uniform = g_hash_table_lookup(program->uniforms, "atl_scale")))
		glUniform1f(uniform->location, scale);
	if ((uniform = g_hash_table_lookup(program->uniforms, "atl_origin")))
		glUniform2f(uniform->location, x, y);
	if (input) {
		const char *child_name = (*env)->GetStringUTFChars(env, child_name_jstr, NULL);
		char *tex_name = g_strconcat("atl_tex_", child_name, NULL);
		char *rect_name = g_strconcat("atl_rect_", child_name, NULL);
		(*env)->ReleaseStringUTFChars(env, child_name_jstr, child_name);
		glActiveTexture(GL_TEXTURE0);
		glBindTexture(GL_TEXTURE_2D, input);
		if ((uniform = g_hash_table_lookup(program->uniforms, tex_name)))
			glUniform1i(uniform->location, 0);
		/* the texture covers whole pixels, a bit more than the rect */
		if ((uniform = g_hash_table_lookup(program->uniforms, rect_name)))
			glUniform4f(uniform->location, x, y, pixel_width / scale, pixel_height / scale);
		g_free(tex_name);
		g_free(rect_name);
	}
	jsize n = uniform_names ? (*env)->GetArrayLength(env, uniform_names) : 0;
	for (jsize i = 0; i < n; i++) {
		jstring name_jstr = (*env)->GetObjectArrayElement(env, uniform_names, i);
		jfloatArray values = (*env)->GetObjectArrayElement(env, uniform_values, i);
		const char *name = (*env)->GetStringUTFChars(env, name_jstr, NULL);
		uniform = g_hash_table_lookup(program->uniforms, name);
		if (uniform && values) {
			jfloat *v = (*env)->GetFloatArrayElements(env, values, NULL);
			set_uniform(uniform, v, (*env)->GetArrayLength(env, values));
			(*env)->ReleaseFloatArrayElements(env, values, v, JNI_ABORT);
		}
		(*env)->ReleaseStringUTFChars(env, name_jstr, name);
		(*env)->DeleteLocalRef(env, name_jstr);
		if (values)
			(*env)->DeleteLocalRef(env, values);
	}

	glDrawArrays(GL_TRIANGLES, 0, 3);
	struct output *out = g_new0(struct output, 1);
	out->texture = output;
	out->sync = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
	glFlush();
	glBindFramebuffer(GL_FRAMEBUFFER, 0);
	glDeleteFramebuffers(1, &framebuffer);
	if (input)
		glDeleteTextures(1, &input);
	glUseProgram(0);
	gdk_gl_context_clear_current();

	GdkGLTextureBuilder *builder = gdk_gl_texture_builder_new();
	gdk_gl_texture_builder_set_context(builder, context);
	gdk_gl_texture_builder_set_id(builder, output);
	gdk_gl_texture_builder_set_format(builder, GDK_MEMORY_R8G8B8A8_PREMULTIPLIED);
	gdk_gl_texture_builder_set_width(builder, pixel_width);
	gdk_gl_texture_builder_set_height(builder, pixel_height);
	gdk_gl_texture_builder_set_sync(builder, out->sync);
	GdkTexture *texture = gdk_gl_texture_builder_build(builder, output_free, out);
	g_object_unref(builder);
	static gboolean reported;
	if (!reported)
		g_message("RuntimeShader: first AGSL shader drawn with %s, %dx%d pixels at scale %.2f%s", gdk_gl_context_get_api(context) == GDK_GL_API_GLES ? "GLES" : "GL",
		          pixel_width, pixel_height, scale, input ? ", with content" : "");
	reported = TRUE;
	GskRenderNode *node = gsk_texture_node_new(texture, &GRAPHENE_RECT_INIT(x, y, pixel_width / scale, pixel_height / scale));
	g_object_unref(texture);
	return _INTPTR(node);
}

JNIEXPORT void JNICALL Java_android_graphics_RuntimeShader_nativeUnref(JNIEnv *env, jclass class, jlong node_ptr)
{
	if (node_ptr)
		gsk_render_node_unref(_PTR(node_ptr));
}

JNIEXPORT void JNICALL Java_android_graphics_RenderEffect_nativeUnref(JNIEnv *env, jclass class, jlong node_ptr)
{
	if (node_ptr)
		gsk_render_node_unref(_PTR(node_ptr));
}

/* Skia's blur radius to sigma (SkBlurMask::ConvertRadiusToSigma); GSK blurs with sigma = radius / 2 */
JNIEXPORT jlong JNICALL Java_android_graphics_RenderEffect_nativeBlur(JNIEnv *env, jclass class, jlong node_ptr, jfloat width, jfloat height, jfloat radius)
{
	GskRenderNode *node = _PTR(node_ptr);
	if (radius <= 0)
		return node_ptr;
	GskRenderNode *clipped = gsk_clip_node_new(node, &GRAPHENE_RECT_INIT(0, 0, width, height));
	gsk_render_node_unref(node);
	float sigma = 0.57735f * radius + 0.5f;
	GskRenderNode *blurred = gsk_blur_node_new(clipped, 2 * sigma);
	gsk_render_node_unref(clipped);
	return _INTPTR(blurred);
}

JNIEXPORT jlong JNICALL Java_android_graphics_RenderEffect_nativeColorMatrix(JNIEnv *env, jclass class, jlong node_ptr, jfloatArray matrix_array)
{
	graphene_matrix_t matrix;
	graphene_vec4_t offset;
	if (!color_filter_from_java(env, matrix_array, &matrix, &offset))
		return node_ptr;
	GskRenderNode *node = _PTR(node_ptr);
	GskRenderNode *filtered = gsk_color_matrix_node_new(node, &matrix, &offset);
	gsk_render_node_unref(node);
	return _INTPTR(filtered);
}

JNIEXPORT jlong JNICALL Java_android_graphics_RenderEffect_nativeOffset(JNIEnv *env, jclass class, jlong node_ptr, jfloat dx, jfloat dy)
{
	GskRenderNode *node = _PTR(node_ptr);
	GskTransform *transform = gsk_transform_translate(NULL, &GRAPHENE_POINT_INIT(dx, dy));
	GskRenderNode *moved = gsk_transform_node_new(node, transform);
	gsk_transform_unref(transform);
	gsk_render_node_unref(node);
	return _INTPTR(moved);
}
