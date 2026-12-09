#include <graphene.h>
#include <gtk/gtk.h>
#include <pango/pango.h>

#include "../defines.h"
#include "../util.h"
#include "AndroidPaint.h"

#include "../generated_headers/android_atl_GskCanvas.h"

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawBitmap__JJIIIIJ(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jlong texture_ptr, jint x, jint y, jint width, jint height, jlong paint_ptr)
{
	GdkSnapshot *snapshot = (GdkSnapshot *)_PTR(snapshot_ptr);
	GdkTexture *texture = GDK_TEXTURE(_PTR(texture_ptr));
	struct AndroidPaint *paint = _PTR(paint_ptr);
	if (paint->use_color_filter) {
		gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
	}
	gtk_snapshot_append_texture(snapshot, texture, &GRAPHENE_RECT_INIT(x, y, width, height));
	if (paint->use_color_filter)
		gtk_snapshot_pop(snapshot);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawBitmap__JJIIIIIIIIJ(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jlong texture_ptr, jint x, jint y, jint width, jint height, jint src_x, jint src_y, jint src_width, jint src_height, jlong paint_ptr)
{
	GdkSnapshot *snapshot = (GdkSnapshot *)_PTR(snapshot_ptr);
	GdkTexture *texture = GDK_TEXTURE(_PTR(texture_ptr));
	struct AndroidPaint *paint = _PTR(paint_ptr);
	if (paint->use_color_filter) {
		gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
	}
	gtk_snapshot_push_clip(snapshot, &GRAPHENE_RECT_INIT(x, y, width, height));
	float xscale = width / (float)src_width;
	float yscale = height / (float)src_height;
	float scaled_width = gdk_texture_get_width(texture) * xscale;
	float scaled_height = gdk_texture_get_height(texture) * yscale;
	gtk_snapshot_append_texture(snapshot, texture, &GRAPHENE_RECT_INIT(x - src_x * xscale, y - src_y * yscale, scaled_width, scaled_height));
	gtk_snapshot_pop(snapshot);
	if (paint->use_color_filter)
		gtk_snapshot_pop(snapshot);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawRect(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jfloat left, jfloat top, jfloat right, jfloat bottom, jlong paint_ptr)
{
	GdkSnapshot *snapshot = (GdkSnapshot *)_PTR(snapshot_ptr);
	struct AndroidPaint *paint = _PTR(paint_ptr);
	graphene_rect_t bounds = GRAPHENE_RECT_INIT(left, top, right - left, bottom - top);
	if (paint->use_color_filter)
		gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
	gtk_snapshot_append_color(snapshot, &paint->color, &bounds);
	if (paint->use_color_filter)
		gtk_snapshot_pop(snapshot);
}

/*
 * GTK's renderer keeps the rasterized fill or stroke of every path it draws in its
 * cache, in 4 MB atlases, for 15 to 60 seconds, and there is no limit and no way to
 * opt out. That is right for a shape drawn again in the next frame, and wrong for
 * vector animations, whose paths differ in every frame: Duolingo's welcome owl is
 * about 70 paths per frame, which gave 250000 cache entries per minute and 1 to 2 GB
 * of GPU memory. So a path is handed to GTK as a fill or stroke node only when it has
 * been drawn before (the same GskPath, that is a Path object the app did not change);
 * a path seen for the first time is drawn through a cairo node, which GTK rasterizes
 * the same way but does not keep.
 *
 * Paths with the same content must not be made one shared GskPath to get more of
 * them cached: GskPath's reference count is not atomic, and Path objects are
 * released on the finalizer thread. That crashed Duolingo within a minute.
 */
#define DRAWN_PATHS_MAX 2048
static GMutex drawn_paths_mutex;
static GHashTable *drawn_paths;     /* set of GskPath, referenced so that an address is not reused */
static GHashTable *drawn_paths_old; /* the generation before */

static gboolean path_drawn_before(GskPath *path)
{
	gboolean before = TRUE;
	g_mutex_lock(&drawn_paths_mutex);
	if (!drawn_paths)
		drawn_paths = g_hash_table_new_full(NULL, NULL, (GDestroyNotify)gsk_path_unref, NULL);
	if (!g_hash_table_contains(drawn_paths, path)) {
		before = drawn_paths_old && g_hash_table_contains(drawn_paths_old, path);
		if (g_hash_table_size(drawn_paths) >= DRAWN_PATHS_MAX) {
			g_clear_pointer(&drawn_paths_old, g_hash_table_unref);
			drawn_paths_old = drawn_paths;
			drawn_paths = g_hash_table_new_full(NULL, NULL, (GDestroyNotify)gsk_path_unref, NULL);
		}
		g_hash_table_add(drawn_paths, gsk_path_ref(path));
	}
	g_mutex_unlock(&drawn_paths_mutex);
	return before;
}

/* fills the path, or strokes it when a stroke is given */
static void append_path_uncached(GtkSnapshot *snapshot, GskPath *path, GskStroke *stroke, GskFillRule fill_rule, const GdkRGBA *color)
{
	graphene_rect_t bounds;
	if (stroke ? !gsk_path_get_stroke_bounds(path, stroke, &bounds) : !gsk_path_get_bounds(path, &bounds))
		return;
	graphene_rect_inset(&bounds, -1, -1);
	cairo_t *cr = gtk_snapshot_append_cairo(snapshot, &bounds);
	gdk_cairo_set_source_rgba(cr, color);
	gsk_path_to_cairo(path, cr);
	if (stroke) {
		gsk_stroke_to_cairo(stroke, cr);
		cairo_stroke(cr);
	} else {
		cairo_set_fill_rule(cr, fill_rule == GSK_FILL_RULE_EVEN_ODD ? CAIRO_FILL_RULE_EVEN_ODD : CAIRO_FILL_RULE_WINDING);
		cairo_fill(cr);
	}
	cairo_destroy(cr);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawPath(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jlong path_ptr, jint fill_rule, jlong paint_ptr)
{
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	GskPath *path = _PTR(path_ptr);
	struct AndroidPaint *paint = _PTR(paint_ptr);
	if (paint->use_color_filter)
		gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
	gboolean cache = path_drawn_before(path);
	if (paint->is_stroke) {
		if (cache)
			gtk_snapshot_append_stroke(snapshot, path, paint->gsk_stroke, &paint->color);
		else
			append_path_uncached(snapshot, path, paint->gsk_stroke, GSK_FILL_RULE_WINDING, &paint->color);
	}
	if (paint->is_fill) {
		if (cache)
			gtk_snapshot_append_fill(snapshot, path, fill_rule, &paint->color);
		else
			append_path_uncached(snapshot, path, NULL, fill_rule, &paint->color);
	}
	if (paint->use_color_filter)
		gtk_snapshot_pop(snapshot);
}

/* gradient types as in android.graphics.Shader */
#define GRADIENT_LINEAR 1
#define GRADIENT_RADIAL 2

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawPathGradient(JNIEnv *env, jobject this, jlong snapshot_ptr, jlong path_ptr, jint fill_rule, jlong paint_ptr, jint gradient, jfloatArray geometry_array, jintArray colors_array, jfloatArray offsets_array, jboolean repeating)
{
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	GskPath *path = _PTR(path_ptr);
	struct AndroidPaint *paint = _PTR(paint_ptr);
	graphene_rect_t bounds;
	if (!gsk_path_get_bounds(path, &bounds))
		return;

	jsize n_stops = (*env)->GetArrayLength(env, colors_array);
	if (n_stops < 2 || (*env)->GetArrayLength(env, offsets_array) < n_stops)
		return;
	jfloat *geometry = (*env)->GetFloatArrayElements(env, geometry_array, NULL);
	jint *colors = (*env)->GetIntArrayElements(env, colors_array, NULL);
	jfloat *offsets = (*env)->GetFloatArrayElements(env, offsets_array, NULL);
	GskColorStop *stops = g_new(GskColorStop, n_stops);
	for (int i = 0; i < n_stops; i++) {
		uint32_t color = colors[i];
		/* GSK wants increasing offsets in [0, 1]; the paint's alpha applies to the shader too */
		stops[i].offset = CLAMP(offsets[i], i ? stops[i - 1].offset : 0, 1);
		stops[i].color = (GdkRGBA){
			((color >> 16) & 0xff) / 255.f,
			((color >> 8) & 0xff) / 255.f,
			(color & 0xff) / 255.f,
			((color >> 24) & 0xff) / 255.f * paint->color.alpha,
		};
	}

	if (paint->use_color_filter)
		gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
	for (int pass = 0; pass < 2; pass++) {
		if (pass == 0 && paint->is_fill)
			gtk_snapshot_push_fill(snapshot, path, fill_rule);
		else if (pass == 1 && paint->is_stroke && gsk_path_get_stroke_bounds(path, paint->gsk_stroke, &bounds))
			gtk_snapshot_push_stroke(snapshot, path, paint->gsk_stroke);
		else
			continue;
		if (gradient == GRADIENT_LINEAR) {
			graphene_point_t start = GRAPHENE_POINT_INIT(geometry[0], geometry[1]);
			graphene_point_t end = GRAPHENE_POINT_INIT(geometry[2], geometry[3]);
			if (repeating)
				gtk_snapshot_append_repeating_linear_gradient(snapshot, &bounds, &start, &end, stops, n_stops);
			else
				gtk_snapshot_append_linear_gradient(snapshot, &bounds, &start, &end, stops, n_stops);
		} else {
			graphene_point_t center = GRAPHENE_POINT_INIT(geometry[0], geometry[1]);
			float radius = MAX(geometry[2], 0.001f);
			if (repeating)
				gtk_snapshot_append_repeating_radial_gradient(snapshot, &bounds, &center, radius, radius, 0, 1, stops, n_stops);
			else
				gtk_snapshot_append_radial_gradient(snapshot, &bounds, &center, radius, radius, 0, 1, stops, n_stops);
		}
		gtk_snapshot_pop(snapshot);
	}
	if (paint->use_color_filter)
		gtk_snapshot_pop(snapshot);

	g_free(stops);
	(*env)->ReleaseFloatArrayElements(env, offsets_array, offsets, JNI_ABORT);
	(*env)->ReleaseIntArrayElements(env, colors_array, colors, JNI_ABORT);
	(*env)->ReleaseFloatArrayElements(env, geometry_array, geometry, JNI_ABORT);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1translate(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jfloat dx, jfloat dy)
{
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	gtk_snapshot_translate(snapshot, &GRAPHENE_POINT_INIT(dx, dy));
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1rotate(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jfloat angle)
{
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	gtk_snapshot_rotate(snapshot, angle);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1save(JNIEnv *env, jclass this_class, jlong snapshot_ptr)
{
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	gtk_snapshot_save(snapshot);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1restore(JNIEnv *env, jclass this_class, jlong snapshot_ptr)
{
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	gtk_snapshot_restore(snapshot);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawLine(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jfloat x0, jfloat y0, jfloat x1, jfloat y1, jlong paint_ptr)
{
	if (isnan(x0) || isnan(y0) || isnan(x1) || isnan(y1)) {
		return;
	}
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	struct AndroidPaint *paint = _PTR(paint_ptr);
	gtk_snapshot_save(snapshot);
	gtk_snapshot_translate(snapshot, &GRAPHENE_POINT_INIT(x0, y0));
	float rotation = atan2(y1 - y0, x1 - x0);
	gtk_snapshot_rotate(snapshot, rotation * 180 / M_PI);
	float length = sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0));
	float stroke_width = gsk_stroke_get_line_width(paint->gsk_stroke);
	if (paint->use_color_filter)
		gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
	gtk_snapshot_append_color(snapshot, &paint->color, &GRAPHENE_RECT_INIT(0, -stroke_width / 2, length, stroke_width));
	if (paint->use_color_filter)
		gtk_snapshot_pop(snapshot);
	gtk_snapshot_restore(snapshot);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawLines(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jfloatArray points_arr, jint offset, jint count, jlong paint_ptr)
{
	jfloat *points = (*env)->GetFloatArrayElements(env, points_arr, NULL);
	for (int i = offset; i < count; i++)
		Java_android_atl_GskCanvas_native_1drawLine(env, this_class, snapshot_ptr, points[i + 0], points[i + 1], points[i + 2], points[i + 3], paint_ptr);
	(*env)->ReleaseFloatArrayElements(env, points_arr, points, 0);
}

extern GtkWidget *window;

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawText(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jstring text, jfloat x, jfloat y, jlong paint_ptr)
{
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	struct AndroidPaint *paint = _PTR(paint_ptr);
	PangoLayout *layout = pango_layout_new(atl_pango_context());
	pango_layout_set_font_description(layout, paint->font);
	const char *str = (*env)->GetStringUTFChars(env, text, NULL);
	pango_layout_set_text(layout, str, -1);
	(*env)->ReleaseStringUTFChars(env, text, str);
	PangoRectangle rect;
	pango_layout_get_pixel_extents(layout, NULL, &rect);
	y -= (float)pango_layout_get_baseline(layout) / PANGO_SCALE;
	if (paint->alignment == PANGO_ALIGN_CENTER)
		x -= rect.width / 2.f;
	else if (paint->alignment == PANGO_ALIGN_RIGHT)
		x -= rect.width;
	if (paint->use_color_filter)
		gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
	gtk_snapshot_translate(snapshot, &GRAPHENE_POINT_INIT(x, y));
	gtk_snapshot_append_layout(snapshot, layout, &paint->color);
	gtk_snapshot_translate(snapshot, &GRAPHENE_POINT_INIT(-x, -y));
	if (paint->use_color_filter)
		gtk_snapshot_pop(snapshot);
	g_object_unref(layout);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawRoundRect(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jfloat left, jfloat top, jfloat right, jfloat bottom, jfloat rx, jfloat ry, jlong paint_ptr)
{
	GdkSnapshot *snapshot = (GdkSnapshot *)_PTR(snapshot_ptr);
	struct AndroidPaint *paint = _PTR(paint_ptr);
	GdkRGBA gdk_color[4];
	for (int i = 0; i < 4; i++) {
		gdk_color[i].red = paint->color.red;
		gdk_color[i].green = paint->color.green;
		gdk_color[i].blue = paint->color.blue;
		gdk_color[i].alpha = paint->color.alpha;
	}
	GskRoundedRect round_rect = {
		.bounds = GRAPHENE_RECT_INIT(left, top, right - left, bottom - top),
		.corner = {{rx, ry}, {rx, ry}, {rx, ry}, {rx, ry}},
	};
	float width = gsk_stroke_get_line_width(paint->gsk_stroke);
	const float widths[4] = {width, width, width, width};
	if (paint->use_color_filter)
		gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
	if (paint->is_fill) {
		gtk_snapshot_push_rounded_clip(snapshot, &round_rect);
		gtk_snapshot_append_color(snapshot, gdk_color, &round_rect.bounds);
		gtk_snapshot_pop(snapshot);
	}
	if (paint->is_stroke) {
		gtk_snapshot_append_border(snapshot, &round_rect, widths, gdk_color);
	}
	if (paint->use_color_filter)
		gtk_snapshot_pop(snapshot);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1scale(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jfloat x, jfloat y)
{
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	gtk_snapshot_scale(snapshot, x, y);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1concat(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jlong matrix_ptr)
{
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	graphene_matrix_t *matrix = (graphene_matrix_t *)_PTR(matrix_ptr);
	gtk_snapshot_transform_matrix(snapshot, matrix);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1clipRect(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jfloat left, jfloat top, jfloat right, jfloat bottom)
{
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	gtk_snapshot_push_clip(snapshot, &GRAPHENE_RECT_INIT(left, top, right - left, bottom - top));
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1pop(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jint count)
{
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	while (count--)
		gtk_snapshot_pop(snapshot);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawRenderNode(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jlong node_ptr)
{
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	GskRenderNode *node = _PTR(node_ptr);
	gtk_snapshot_append_node(snapshot, node);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1clipPath(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jlong path_ptr, jint fill_rule)
{
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	GskPath *path = _PTR(path_ptr);
	gtk_snapshot_push_mask(snapshot, GSK_MASK_MODE_ALPHA);
	if (path_drawn_before(path))
		gtk_snapshot_append_fill(snapshot, path, fill_rule, &(GdkRGBA){1, 1, 1, 1});
	else
		append_path_uncached(snapshot, path, NULL, fill_rule, &(GdkRGBA){1, 1, 1, 1});
	gtk_snapshot_pop(snapshot);
}

/* Porter/Duff modes as Android numbers them (PorterDuff.Mode.nativeInt, CLEAR to XOR) */
JNIEXPORT jboolean JNICALL Java_android_atl_GskCanvas_native_1pushComposite(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jint mode, jfloat left, jfloat top, jfloat right, jfloat bottom)
{
#if GTK_CHECK_VERSION(4, 22, 0)
	static const GskPorterDuff ops[] = {
		GSK_PORTER_DUFF_CLEAR, GSK_PORTER_DUFF_SOURCE, GSK_PORTER_DUFF_DEST,
		GSK_PORTER_DUFF_SOURCE_OVER_DEST, GSK_PORTER_DUFF_DEST_OVER_SOURCE,
		GSK_PORTER_DUFF_SOURCE_IN_DEST, GSK_PORTER_DUFF_DEST_IN_SOURCE,
		GSK_PORTER_DUFF_SOURCE_OUT_DEST, GSK_PORTER_DUFF_DEST_OUT_SOURCE,
		GSK_PORTER_DUFF_SOURCE_ATOP_DEST, GSK_PORTER_DUFF_DEST_ATOP_SOURCE,
		GSK_PORTER_DUFF_XOR,
	};
	if (mode < 0 || mode >= (jint)G_N_ELEMENTS(ops))
		return JNI_FALSE;
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	/* the mode applies where the drawing goes, as with Skia's bounded draws: the mask is its rectangle */
	gtk_snapshot_push_composite(snapshot, ops[mode]);
	gtk_snapshot_append_color(snapshot, &(GdkRGBA){1, 1, 1, 1}, &GRAPHENE_RECT_INIT(left, top, right - left, bottom - top));
	gtk_snapshot_pop(snapshot);
	return JNI_TRUE;
#else
	return JNI_FALSE;
#endif
}
