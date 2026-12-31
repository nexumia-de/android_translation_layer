#include <graphene.h>
#include <gtk/gtk.h>
#include <pango/pango.h>

#include "../defines.h"
#include "../util.h"
#include "AndroidPaint.h"
#include "path_refs.h"

#include "../generated_headers/android_atl_GskCanvas.h"

/*
 * An ALPHA_8 bitmap is only a coverage mask: Android draws it in the paint's colour. This is how
 * libass based subtitles (Crunchyroll) draw their fill, outline and shadow layers, each as one
 * mask with the colour of its layer.
 */
static void append_bitmap_texture(GtkSnapshot *snapshot, GdkTexture *texture, const graphene_rect_t *rect, const struct AndroidPaint *paint)
{
	if (gdk_texture_get_format(texture) != GDK_MEMORY_A8) {
		gtk_snapshot_append_texture(snapshot, texture, rect);
		return;
	}
	gtk_snapshot_push_mask(snapshot, GSK_MASK_MODE_ALPHA);
	gtk_snapshot_append_texture(snapshot, texture, rect);
	gtk_snapshot_pop(snapshot);
	gtk_snapshot_append_color(snapshot, &paint->color, rect);
	gtk_snapshot_pop(snapshot);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawBitmap__JJIIIIJ(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jlong texture_ptr, jint x, jint y, jint width, jint height, jlong paint_ptr)
{
	GdkSnapshot *snapshot = (GdkSnapshot *)_PTR(snapshot_ptr);
	GdkTexture *texture = GDK_TEXTURE(_PTR(texture_ptr));
	struct AndroidPaint *paint = _PTR(paint_ptr);
	if (paint->use_color_filter) {
		gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
	}
	append_bitmap_texture(snapshot, texture, &GRAPHENE_RECT_INIT(x, y, width, height), paint);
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
	append_bitmap_texture(snapshot, texture, &GRAPHENE_RECT_INIT(x - src_x * xscale, y - src_y * yscale, scaled_width, scaled_height), paint);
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
 * The GskPath given to GTK is never the Path object's own but atl_path_for_gtk()'s
 * copy, which also is what tells whether the path was drawn before.
 */

/* fills the path, or strokes it when a stroke is given */
static void append_path_uncached(GtkSnapshot *snapshot, GskPath *path, GskStroke *stroke, GskFillRule fill_rule, const GdkRGBA *color)
{
	graphene_rect_t bounds;
	if (stroke ? !gsk_path_get_stroke_bounds(path, stroke, &bounds) : !gsk_path_get_bounds(path, &bounds))
		return;
	graphene_rect_inset(&bounds, -1, -1);
	cairo_t *cr = gtk_snapshot_append_cairo(snapshot, &bounds);
	/* GTK (4.24) scales the context and then translates it by an offset that is already scaled,
	 * so under a scaled and translated canvas the drawing missed the node: a vector icon with a
	 * viewport of 960 and a group translation, drawn 13dp small, was not there at all. The node
	 * itself is where it belongs, and its extents give the translation. */
	cairo_matrix_t matrix;
	cairo_rectangle_t extents;
	cairo_get_matrix(cr, &matrix);
	if (matrix.xy == 0 && matrix.yx == 0 && cairo_recording_surface_get_extents(cairo_get_target(cr), &extents)) {
		matrix.x0 = extents.x - (matrix.xx > 0 ? bounds.origin.x : bounds.origin.x + bounds.size.width) * matrix.xx;
		matrix.y0 = extents.y - (matrix.yy > 0 ? bounds.origin.y : bounds.origin.y + bounds.size.height) * matrix.yy;
		cairo_set_matrix(cr, &matrix);
	}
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
	/* a filled rectangle or rounded rectangle needs no path, see atl_path_get_shape() */
	GskRoundedRect rect;
	enum atl_path_shape shape = paint->is_fill && !paint->is_stroke ? atl_path_get_shape(path, &rect) : ATL_PATH_OTHER;
	if (shape != ATL_PATH_OTHER) {
		if (shape == ATL_PATH_ROUNDED_RECT)
			gtk_snapshot_push_rounded_clip(snapshot, &rect);
		gtk_snapshot_append_color(snapshot, &paint->color, &rect.bounds);
		if (shape == ATL_PATH_ROUNDED_RECT)
			gtk_snapshot_pop(snapshot);
		if (paint->use_color_filter)
			gtk_snapshot_pop(snapshot);
		return;
	}
	GskPath *gtk_path = atl_path_for_gtk(path, FALSE);
	if (paint->is_stroke) {
		/* the same path with another stroke (dash offset, width) is another entry of GTK's cache */
		if (gtk_path && atl_stroke_drawn_before(gtk_path, paint->gsk_stroke))
			gtk_snapshot_append_stroke(snapshot, gtk_path, paint->gsk_stroke, &paint->color);
		else
			append_path_uncached(snapshot, path, paint->gsk_stroke, GSK_FILL_RULE_WINDING, &paint->color);
	}
	if (paint->is_fill) {
		if (gtk_path)
			gtk_snapshot_append_fill(snapshot, gtk_path, fill_rule, &paint->color);
		else
			append_path_uncached(snapshot, path, NULL, fill_rule, &paint->color);
	}
	g_clear_pointer(&gtk_path, gsk_path_unref);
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
	GskPath *gtk_path = atl_path_for_gtk(path, TRUE);
	/* a gradient over a rectangle or a rounded rectangle needs no path, see atl_path_get_shape() */
	GskRoundedRect rect;
	enum atl_path_shape shape = paint->is_fill ? atl_path_get_shape(path, &rect) : ATL_PATH_OTHER;
	for (int pass = 0; pass < 2; pass++) {
		if (pass == 0 && shape == ATL_PATH_RECT)
			gtk_snapshot_push_clip(snapshot, &rect.bounds);
		else if (pass == 0 && shape == ATL_PATH_ROUNDED_RECT)
			gtk_snapshot_push_rounded_clip(snapshot, &rect);
		else if (pass == 0 && paint->is_fill)
			gtk_snapshot_push_fill(snapshot, gtk_path, fill_rule);
		else if (pass == 1 && paint->is_stroke && gsk_path_get_stroke_bounds(path, paint->gsk_stroke, &bounds))
			gtk_snapshot_push_stroke(snapshot, gtk_path, paint->gsk_stroke);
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
	gsk_path_unref(gtk_path);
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

/*
 * drawText() with the same text, font and color gives the same render node: the text
 * is shaped once, and GTK sees in the next frame that the node did not change. An app
 * that records its drawing again in every frame (Compose, while a view in it animates)
 * draws every label again each time. Main thread only.
 */
struct text_key {
	char *text;
	PangoFontDescription *font;
	GdkRGBA color;
};

struct text_entry {
	GskRenderNode *node; /* the text at 0,0; NULL when it draws nothing */
	int width;
	float baseline;
};

#define TEXT_NODES_MAX 1024
static GHashTable *text_nodes;
extern GThread *main_thread_id;

static guint text_key_hash(gconstpointer data)
{
	const struct text_key *key = data;
	return g_str_hash(key->text) ^ pango_font_description_hash(key->font) ^ (guint)(key->color.red * 255) ^ ((guint)(key->color.green * 255) << 8) ^ ((guint)(key->color.blue * 255) << 16) ^ ((guint)(key->color.alpha * 255) << 24);
}

static gboolean text_key_equal(gconstpointer a, gconstpointer b)
{
	const struct text_key *key_a = a, *key_b = b;
	return !strcmp(key_a->text, key_b->text) && gdk_rgba_equal(&key_a->color, &key_b->color) && pango_font_description_equal(key_a->font, key_b->font);
}

static void text_key_free(gpointer data)
{
	struct text_key *key = data;
	g_free(key->text);
	pango_font_description_free(key->font);
	g_free(key);
}

static void text_entry_free(gpointer data)
{
	struct text_entry *entry = data;
	g_clear_pointer(&entry->node, gsk_render_node_unref);
	g_free(entry);
}

static void text_entry_init(struct text_entry *entry, const char *text, struct AndroidPaint *paint)
{
	PangoLayout *layout = pango_layout_new(atl_pango_context());
	pango_layout_set_font_description(layout, paint->font);
	pango_layout_set_text(layout, text, -1);
	PangoRectangle rect;
	pango_layout_get_pixel_extents(layout, NULL, &rect);
	entry->width = rect.width;
	entry->baseline = (float)pango_layout_get_baseline(layout) / PANGO_SCALE;
	GtkSnapshot *snapshot = gtk_snapshot_new();
	atl_snapshot_append_text(snapshot, layout, paint);
	entry->node = gtk_snapshot_free_to_node(snapshot);
	g_object_unref(layout);
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1drawText(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jstring text, jfloat x, jfloat y, jlong paint_ptr)
{
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	struct AndroidPaint *paint = _PTR(paint_ptr);
	const char *str = (*env)->GetStringUTFChars(env, text, NULL);
	struct text_entry local = {0};
	struct text_entry *entry = &local;
	if (g_thread_self() == main_thread_id && paint->font && !paint->is_stroke && !paint->has_shadow) {
		struct text_key lookup = {.text = (char *)str, .font = paint->font, .color = paint->color};
		if (!text_nodes)
			text_nodes = g_hash_table_new_full(text_key_hash, text_key_equal, text_key_free, text_entry_free);
		entry = g_hash_table_lookup(text_nodes, &lookup);
		if (!entry) {
			if (g_hash_table_size(text_nodes) >= TEXT_NODES_MAX)
				g_hash_table_remove_all(text_nodes);
			struct text_key *key = g_new(struct text_key, 1);
			key->text = g_strdup(str);
			key->font = pango_font_description_copy(paint->font);
			key->color = paint->color;
			entry = g_new0(struct text_entry, 1);
			text_entry_init(entry, str, paint);
			g_hash_table_insert(text_nodes, key, entry);
		}
	} else {
		text_entry_init(&local, str, paint);
	}
	(*env)->ReleaseStringUTFChars(env, text, str);
	y -= entry->baseline;
	if (paint->alignment == PANGO_ALIGN_CENTER)
		x -= entry->width / 2.f;
	else if (paint->alignment == PANGO_ALIGN_RIGHT)
		x -= entry->width;
	if (entry->node) {
		if (paint->use_color_filter)
			gtk_snapshot_push_color_matrix(snapshot, &paint->color_matrix, &paint->color_offset);
		gtk_snapshot_translate(snapshot, &GRAPHENE_POINT_INIT(x, y));
		gtk_snapshot_append_node(snapshot, entry->node);
		gtk_snapshot_translate(snapshot, &GRAPHENE_POINT_INIT(-x, -y));
		if (paint->use_color_filter)
			gtk_snapshot_pop(snapshot);
	}
	g_clear_pointer(&local.node, gsk_render_node_unref);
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
	/* a rectangle or a rounded rectangle is a clip GTK has, see atl_path_get_shape() */
	GskRoundedRect rect;
	enum atl_path_shape shape = atl_path_get_shape(path, &rect);
	if (shape == ATL_PATH_RECT) {
		gtk_snapshot_push_clip(snapshot, &rect.bounds);
		return;
	}
	if (shape == ATL_PATH_ROUNDED_RECT) {
		gtk_snapshot_push_rounded_clip(snapshot, &rect);
		return;
	}
	gtk_snapshot_push_mask(snapshot, GSK_MASK_MODE_ALPHA);
	GskPath *gtk_path = atl_path_for_gtk(path, FALSE);
	if (gtk_path)
		gtk_snapshot_append_fill(snapshot, gtk_path, fill_rule, &(GdkRGBA){1, 1, 1, 1});
	else
		append_path_uncached(snapshot, path, NULL, fill_rule, &(GdkRGBA){1, 1, 1, 1});
	g_clear_pointer(&gtk_path, gsk_path_unref);
	gtk_snapshot_pop(snapshot);
}

/* Porter/Duff modes as Android numbers them (PorterDuff.Mode.nativeInt, CLEAR to XOR) */
#if GTK_CHECK_VERSION(4, 22, 0)
static const GskPorterDuff porter_duff_ops[] = {
	GSK_PORTER_DUFF_CLEAR, GSK_PORTER_DUFF_SOURCE, GSK_PORTER_DUFF_DEST,
	GSK_PORTER_DUFF_SOURCE_OVER_DEST, GSK_PORTER_DUFF_DEST_OVER_SOURCE,
	GSK_PORTER_DUFF_SOURCE_IN_DEST, GSK_PORTER_DUFF_DEST_IN_SOURCE,
	GSK_PORTER_DUFF_SOURCE_OUT_DEST, GSK_PORTER_DUFF_DEST_OUT_SOURCE,
	GSK_PORTER_DUFF_SOURCE_ATOP_DEST, GSK_PORTER_DUFF_DEST_ATOP_SOURCE,
	GSK_PORTER_DUFF_XOR,
};
#endif

JNIEXPORT jboolean JNICALL Java_android_atl_GskCanvas_native_1pushComposite(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jint mode, jfloat left, jfloat top, jfloat right, jfloat bottom)
{
#if GTK_CHECK_VERSION(4, 22, 0)
	if (mode < 0 || mode >= (jint)G_N_ELEMENTS(porter_duff_ops))
		return JNI_FALSE;
	GdkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	/* the mode applies where the drawing goes, as with Skia's bounded draws: the mask is its rectangle */
	gtk_snapshot_push_composite(snapshot, porter_duff_ops[mode]);
	gtk_snapshot_append_color(snapshot, &(GdkRGBA){1, 1, 1, 1}, &GRAPHENE_RECT_INIT(left, top, right - left, bottom - top));
	gtk_snapshot_pop(snapshot);
	return JNI_TRUE;
#else
	return JNI_FALSE;
#endif
}

JNIEXPORT jboolean JNICALL Java_android_atl_GskCanvas_native_1pushIsolation(JNIEnv *env, jclass this_class, jlong snapshot_ptr)
{
#if GTK_CHECK_VERSION(4, 22, 0)
	gtk_snapshot_push_isolation(GTK_SNAPSHOT(_PTR(snapshot_ptr)), GSK_ISOLATION_ALL);
	return JNI_TRUE;
#else
	return JNI_FALSE;
#endif
}

JNIEXPORT void JNICALL Java_android_atl_GskCanvas_native_1pushOpacity(JNIEnv *env, jclass this_class, jlong snapshot_ptr, jfloat opacity)
{
	gtk_snapshot_push_opacity(GTK_SNAPSHOT(_PTR(snapshot_ptr)), opacity);
}
