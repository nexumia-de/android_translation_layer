#include <gtk/gtk.h>
#include <pango/pango.h>

#include "../defines.h"
#include "../util.h"
#include "../generated_headers/android_text_Layout.h"
#include "../graphics/AndroidPaint.h"

extern GtkWidget *window;

/* Java offsets count UTF-16 units, Pango indices count UTF-8 bytes. Every offset
 * that crosses this file's boundary is converted with these two helpers, or text
 * with umlauts or emoji gets cursors at wrong places and offsets past its end. */
static int utf16_offset_to_index(const char *text, int offset)
{
	const char *p = text;
	for (int units = 0; *p && units < offset; p = g_utf8_next_char(p))
		units += g_utf8_get_char(p) > 0xFFFF ? 2 : 1;
	return p - text;
}

static int index_to_utf16_offset(const char *text, int index)
{
	int units = 0;
	for (const char *p = text; *p && p < text + index; p = g_utf8_next_char(p))
		units += g_utf8_get_char(p) > 0xFFFF ? 2 : 1;
	return units;
}

/* GetStringUTFChars gives modified UTF-8 (an emoji as two 3-byte surrogates), which
 * Pango does not accept. A lone surrogate becomes U+FFFD, one unit like itself. */
static char *jstring_to_utf8(JNIEnv *env, jstring text)
{
	jsize len = (*env)->GetStringLength(env, text);
	const jchar *chars = (*env)->GetStringChars(env, text, NULL);
	GString *str = g_string_sized_new(len + 1);
	for (jsize i = 0; i < len; i++) {
		gunichar c = chars[i];
		if (c >= 0xD800 && c <= 0xDBFF && i + 1 < len && chars[i + 1] >= 0xDC00 && chars[i + 1] <= 0xDFFF) {
			c = 0x10000 + ((c - 0xD800) << 10) + (chars[i + 1] - 0xDC00);
			i++;
		} else if ((c >= 0xD800 && c <= 0xDFFF) || c == 0) {
			c = 0xFFFD;
		}
		g_string_append_unichar(str, c);
	}
	(*env)->ReleaseStringChars(env, text, chars);
	return g_string_free(str, FALSE);
}

/* the counterpart: a Java string from length bytes of real UTF-8 */
static jstring utf8_to_jstring(JNIEnv *env, const char *text, gssize length)
{
	glong units = 0;
	gunichar2 *utf16 = g_utf8_to_utf16(text, length, NULL, &units, NULL);
	jstring str = (*env)->NewString(env, utf16 ? utf16 : (const jchar *)u"", utf16 ? units : 0);
	g_free(utf16);
	return str;
}

JNIEXPORT jlong JNICALL Java_android_text_Layout_native_1constructor(JNIEnv *env, jobject object, jstring text, jlong paint, jint width)
{
	struct AndroidPaint *android_paint = _PTR(paint);
	PangoLayout *layout = pango_layout_new(atl_pango_context());
	pango_layout_set_font_description(layout, android_paint->font);
	char *str = jstring_to_utf8(env, text);
	pango_layout_set_text(layout, str, -1);
	g_free(str);
	/* Android breaks a word that is wider than the line (a long path or id) */
	pango_layout_set_wrap(layout, PANGO_WRAP_WORD_CHAR);
	pango_layout_set_width(layout, width == -1 ? -1 : width * PANGO_SCALE);
	return _INTPTR(layout);
}

JNIEXPORT void JNICALL Java_android_text_Layout_native_1set_1width(JNIEnv *env, jobject object, jlong layout, jint width)
{
	PangoLayout *pango_layout = _PTR(layout);
	pango_layout_set_width(pango_layout, width * PANGO_SCALE);
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1width(JNIEnv *env, jobject object, jlong layout)
{
	PangoLayout *pango_layout = _PTR(layout);
	return pango_layout_get_width(pango_layout) / PANGO_SCALE;
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1height(JNIEnv *env, jobject object, jlong layout)
{
	PangoLayout *pango_layout = _PTR(layout);
	PangoRectangle logical_rect;
	pango_layout_get_extents(pango_layout, NULL, &logical_rect);
	return logical_rect.height / PANGO_SCALE;
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1count(JNIEnv *env, jobject object, jlong layout)
{
	PangoLayout *pango_layout = _PTR(layout);
	return pango_layout_get_line_count(pango_layout);
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1start(JNIEnv *env, jobject object, jlong layout, jint line)
{
	PangoLayout *pango_layout = _PTR(layout);
	PangoLayoutLine *pango_line = pango_layout_get_line_readonly(pango_layout, line);
	int byte_index = pango_layout_line_get_start_index(pango_line);
	return index_to_utf16_offset(pango_layout_get_text(pango_layout), byte_index);
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1end(JNIEnv *env, jobject object, jlong layout, jint line)
{
	PangoLayout *pango_layout = _PTR(layout);
	const char *text = pango_layout_get_text(pango_layout);
	/* as on Android a line ends where the next one starts, behind its '\n', which a
	 * Pango line leaves out */
	if (line + 1 < pango_layout_get_line_count(pango_layout)) {
		PangoLayoutLine *next_line = pango_layout_get_line_readonly(pango_layout, line + 1);
		return index_to_utf16_offset(text, pango_layout_line_get_start_index(next_line));
	}
	return index_to_utf16_offset(text, strlen(text));
}

static void get_line_metrics(PangoLayout *pango_layout, jint line, int *baseline, PangoRectangle *logical_rect)
{
	PangoLayoutIter *pango_iter = pango_layout_get_iter(pango_layout);
	while (line--)
		pango_layout_iter_next_line(pango_iter);
	*baseline = pango_layout_iter_get_baseline(pango_iter) / PANGO_SCALE;
	pango_layout_line_get_extents(pango_layout_iter_get_line_readonly(pango_iter), NULL, logical_rect);
	pango_layout_iter_free(pango_iter);
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1top(JNIEnv *env, jobject object, jlong layout, jint line)
{
	int baseline;
	PangoRectangle logical_rect;
	get_line_metrics(_PTR(layout), line, &baseline, &logical_rect);
	return baseline - PANGO_ASCENT(logical_rect) / PANGO_SCALE;
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1bottom(JNIEnv *env, jobject object, jlong layout, jint line)
{
	int baseline;
	PangoRectangle logical_rect;
	get_line_metrics(_PTR(layout), line, &baseline, &logical_rect);
	return baseline + PANGO_DESCENT(logical_rect) / PANGO_SCALE;
}

/* the line's extents in layout coordinates, so they include the offset of the alignment */
static void get_line_extents(PangoLayout *layout, int line, PangoRectangle *logical_rect)
{
	PangoLayoutIter *iter = pango_layout_get_iter(layout);
	for (int i = 0; i < line && pango_layout_iter_next_line(iter); i++)
		;
	pango_layout_iter_get_line_extents(iter, NULL, logical_rect);
	pango_layout_iter_free(iter);
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1left(JNIEnv *env, jobject object, jlong layout, jint line)
{
	PangoRectangle logical_rect;
	get_line_extents(PANGO_LAYOUT(_PTR(layout)), line, &logical_rect);
	return logical_rect.x / PANGO_SCALE;
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1right(JNIEnv *env, jobject object, jlong layout, jint line)
{
	PangoRectangle logical_rect;
	get_line_extents(PANGO_LAYOUT(_PTR(layout)), line, &logical_rect);
	return (logical_rect.x + logical_rect.width) / PANGO_SCALE;
}

/* in the order of android.text.Layout.Alignment */
JNIEXPORT void JNICALL Java_android_text_Layout_native_1set_1alignment(JNIEnv *env, jobject object, jlong layout, jint align)
{
	static const PangoAlignment alignments[] = {PANGO_ALIGN_LEFT, PANGO_ALIGN_RIGHT, PANGO_ALIGN_CENTER, PANGO_ALIGN_LEFT, PANGO_ALIGN_RIGHT};
	if (align >= 0 && align < G_N_ELEMENTS(alignments))
		pango_layout_set_alignment(PANGO_LAYOUT(_PTR(layout)), alignments[align]);
}

/* with its fraction: apps round the widest line up to size a view that must not wrap again */
JNIEXPORT jfloat JNICALL Java_android_text_Layout_native_1get_1line_1width(JNIEnv *env, jobject object, jlong layout, jint line)
{
	PangoLayoutLine *pango_line = pango_layout_get_line_readonly(PANGO_LAYOUT(_PTR(layout)), line);
	PangoRectangle logical_rect;
	pango_layout_line_get_extents(pango_line, NULL, &logical_rect);
	return (float)logical_rect.width / PANGO_SCALE;
}

static void insert_attr(PangoAttrList *attrs, PangoAttribute *attr, int start_index, int end_index)
{
	attr->start_index = start_index;
	attr->end_index = end_index;
	pango_attr_list_insert(attrs, attr);
}

/* What a CharacterStyle span changed in its copy of the layout's paint becomes Pango
 * attributes over its characters; GTK's renderer draws them. */
JNIEXPORT void JNICALL Java_android_text_Layout_native_1apply_1style(JNIEnv *env, jobject object, jlong layout, jint start, jint end, jlong base_paint_ptr, jlong span_paint_ptr, jint bg_color, jboolean underline, jboolean strike_thru)
{
	PangoLayout *pango_layout = PANGO_LAYOUT(_PTR(layout));
	struct AndroidPaint *base = _PTR(base_paint_ptr);
	struct AndroidPaint *span = _PTR(span_paint_ptr);
	const char *text = pango_layout_get_text(pango_layout);
	int start_index = utf16_offset_to_index(text, start);
	int end_index = utf16_offset_to_index(text, end);
	if (start_index >= end_index)
		return;

	if (getenv("DBG_TRACE_TEXT")) {
		char *want = pango_font_description_to_string(span->font);
		char *basedesc = pango_font_description_to_string(base->font);
		PangoFont *f = pango_context_load_font(pango_layout_get_context(pango_layout), span->font);
		PangoFontDescription *got_d = f ? pango_font_describe(f) : NULL;
		char *got = got_d ? pango_font_description_to_string(got_d) : g_strdup("(none)");
		fprintf(stderr, "ATLTEXT span [%d,%d) '%.*s' base='%s' want='%s' got='%s' color=%.2f,%.2f,%.2f,%.2f basecolor=%.2f,%.2f,%.2f,%.2f bg=%08x thread=%p\n", start, end,
		        (int)MIN(end_index - start_index, 40), text + start_index, basedesc, want, got,
		        span->color.red, span->color.green, span->color.blue, span->color.alpha,
		        base->color.red, base->color.green, base->color.blue, base->color.alpha, (unsigned)bg_color, (void *)g_thread_self());
		g_free(want); g_free(basedesc); g_free(got);
		if (got_d) pango_font_description_free(got_d);
		if (f) g_object_unref(f);
	}
	PangoAttrList *attrs = pango_layout_get_attributes(pango_layout);
	attrs = attrs ? pango_attr_list_copy(attrs) : pango_attr_list_new();
	gboolean changed = FALSE;
	if (!gdk_rgba_equal(&base->color, &span->color)) {
		insert_attr(attrs, pango_attr_foreground_new(span->color.red * 65535, span->color.green * 65535, span->color.blue * 65535), start_index, end_index);
		insert_attr(attrs, pango_attr_foreground_alpha_new(MAX(span->color.alpha * 65535, 1)), start_index, end_index);
		changed = TRUE;
	}
	if (!pango_font_description_equal(base->font, span->font)) {
		insert_attr(attrs, pango_attr_font_desc_new(span->font), start_index, end_index);
		changed = TRUE;
	}
	if (((guint32)bg_color >> 24) != 0) {
		insert_attr(attrs, pango_attr_background_new(((bg_color >> 16) & 0xff) * 257, ((bg_color >> 8) & 0xff) * 257, (bg_color & 0xff) * 257), start_index, end_index);
		insert_attr(attrs, pango_attr_background_alpha_new(((guint32)bg_color >> 24) * 257), start_index, end_index);
		changed = TRUE;
	}
	if (underline) {
		insert_attr(attrs, pango_attr_underline_new(PANGO_UNDERLINE_SINGLE), start_index, end_index);
		changed = TRUE;
	}
	if (strike_thru) {
		insert_attr(attrs, pango_attr_strikethrough_new(TRUE), start_index, end_index);
		changed = TRUE;
	}
	if (changed)
		pango_layout_set_attributes(pango_layout, attrs);
	pango_attr_list_unref(attrs);
}

/* The characters start to end (a ReplacementSpan) are not drawn and take width; ascent
 * and descent are relative to the baseline. The first character gets the whole width. */
JNIEXPORT void JNICALL Java_android_text_Layout_native_1set_1replacement(JNIEnv *env, jobject object, jlong layout, jint start, jint end, jint width, jint ascent, jint descent)
{
	PangoLayout *pango_layout = PANGO_LAYOUT(_PTR(layout));
	const char *text = pango_layout_get_text(pango_layout);
	glong length = index_to_utf16_offset(text, strlen(text));
	if (start < 0 || start >= end || end > length)
		return;

	PangoAttrList *attrs = pango_layout_get_attributes(pango_layout);
	attrs = attrs ? pango_attr_list_copy(attrs) : pango_attr_list_new();
	const char *first = text + utf16_offset_to_index(text, start);
	const char *second = g_utf8_next_char(first);
	const char *last = text + utf16_offset_to_index(text, end);
	if (second > last)
		second = last;
	PangoRectangle rect = {0, ascent * PANGO_SCALE, width * PANGO_SCALE, (descent - ascent) * PANGO_SCALE};
	PangoAttribute *attr = pango_attr_shape_new(&rect, &rect);
	attr->start_index = first - text;
	attr->end_index = second - text;
	pango_attr_list_insert(attrs, attr);
	if (second < last) {
		rect.width = 0;
		attr = pango_attr_shape_new(&rect, &rect);
		attr->start_index = second - text;
		attr->end_index = last - text;
		pango_attr_list_insert(attrs, attr);
	}
	pango_layout_set_attributes(pango_layout, attrs);
	pango_attr_list_unref(attrs);
	if (getenv("DBG_TRACE_TEXT")) {
		fprintf(stderr, "ATLTEXT repl [%d,%d) U+%04X w=%d asc=%d desc=%d width=%d text='%.80s'\n", start, end, g_utf8_get_char(first), width, ascent, descent, pango_layout_get_width(pango_layout) / PANGO_SCALE, text);
		for (GSList *l = pango_layout_get_lines_readonly(pango_layout); l; l = l->next) {
			PangoLayoutLine *ll = l->data; PangoRectangle r; pango_layout_line_get_extents(ll, NULL, &r);
			fprintf(stderr, "ATLTEXT   line idx=%d len=%d w=%d '%.*s'\n", ll->start_index, ll->length, r.width / PANGO_SCALE, MIN(ll->length, 60), text + ll->start_index);
		}
	}
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1baseline(JNIEnv *env, jobject object, jlong layout, jint line)
{
	int baseline;
	PangoRectangle logical_rect;
	get_line_metrics(_PTR(layout), line, &baseline, &logical_rect);
	return baseline;
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1ascent(JNIEnv *env, jobject object, jlong layout, jint line)
{
	PangoLayout *pango_layout = _PTR(layout);
	PangoLayoutLine *pango_line = pango_layout_get_line_readonly(pango_layout, line);
	PangoRectangle logical_rect;
	pango_layout_line_get_extents(pango_line, NULL, &logical_rect);
	return -PANGO_ASCENT(logical_rect) / PANGO_SCALE;
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1descent(JNIEnv *env, jobject object, jlong layout, jint line)
{
	PangoLayout *pango_layout = _PTR(layout);
	PangoLayoutLine *pango_line = pango_layout_get_line_readonly(pango_layout, line);
	PangoRectangle logical_rect;
	pango_layout_line_get_extents(pango_line, NULL, &logical_rect);
	return PANGO_DESCENT(logical_rect) / PANGO_SCALE;
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1for_1vertical(JNIEnv *env, jobject object, jlong layout, jint y)
{
	PangoLayout *pango_layout = _PTR(layout);
	int index_, trailing;
	pango_layout_xy_to_index(pango_layout, 0, y * PANGO_SCALE, &index_, &trailing);
	int line, x_pos;
	pango_layout_index_to_line_x(pango_layout, index_, trailing, &line, &x_pos);
	return line;
}

JNIEXPORT void JNICALL Java_android_text_Layout_native_1set_1ellipsize(JNIEnv *env, jobject object, jlong layout, jint ellipsize_mode, jfloat ellipsize_width)
{
	PangoLayout *pango_layout = _PTR(layout);
	pango_layout_set_ellipsize(pango_layout, (PangoEllipsizeMode)ellipsize_mode);
	pango_layout_set_width(pango_layout, ellipsize_width * PANGO_SCALE);
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1ellipsis_1count(JNIEnv *env, jobject object, jlong layout, jint line)
{
	PangoLayout *pango_layout = _PTR(layout);
	return pango_layout_is_ellipsized(pango_layout);
}

JNIEXPORT void JNICALL Java_android_text_Layout_native_1draw(JNIEnv *env, jobject object, jlong layout, jlong snapshot_ptr, jlong paint_ptr)
{
	PangoLayout *pango_layout = PANGO_LAYOUT(_PTR(layout));
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	struct AndroidPaint *android_paint = _PTR(paint_ptr);

	if (getenv("DBG_TRACE_TEXT")) {
		const char *t = pango_layout_get_text(pango_layout);
		fprintf(stderr, "ATLTEXT draw '%.60s' color=%.2f,%.2f,%.2f,%.2f layout=%p thread=%p\n", t, android_paint->color.red, android_paint->color.green, android_paint->color.blue, android_paint->color.alpha, (void *)pango_layout, (void *)g_thread_self());
		PangoLayoutIter *it = pango_layout_get_iter(pango_layout);
		do {
			PangoLayoutRun *run = pango_layout_iter_get_run_readonly(it);
			if (!run) continue;
			PangoFontDescription *d = pango_font_describe(run->item->analysis.font);
			char *ds = pango_font_description_to_string(d);
			PangoRectangle lr; pango_layout_iter_get_run_extents(it, NULL, &lr);
			fprintf(stderr, "ATLTEXT   run '%.*s' font='%s' x=%d w=%d\n", MIN(run->item->length, 40), t + run->item->offset, ds, lr.x / PANGO_SCALE, lr.width / PANGO_SCALE);
			g_free(ds); pango_font_description_free(d);
		} while (pango_layout_iter_next_run(it));
		pango_layout_iter_free(it);
	}
	atl_snapshot_append_text(snapshot, pango_layout, android_paint);
}

/* gradient types as in android.graphics.Shader */
#define GRADIENT_LINEAR 1

/* text drawn with a gradient shader (Compose's Brush text, e.g. a shimmer): the glyphs are the
 * mask the gradient is drawn through; the paint's colour alone is black there */
JNIEXPORT void JNICALL Java_android_text_Layout_native_1draw_1gradient(JNIEnv *env, jobject object, jlong layout, jlong snapshot_ptr, jlong paint_ptr, jint gradient, jfloatArray geometry_array, jintArray colors_array, jfloatArray offsets_array, jboolean repeating)
{
	PangoLayout *pango_layout = PANGO_LAYOUT(_PTR(layout));
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	struct AndroidPaint *android_paint = _PTR(paint_ptr);

	jsize n_stops = (*env)->GetArrayLength(env, colors_array);
	if (n_stops < 2 || (*env)->GetArrayLength(env, offsets_array) < n_stops) {
		gtk_snapshot_append_layout(snapshot, pango_layout, &android_paint->color);
		return;
	}
	PangoRectangle ink, logical;
	pango_layout_get_pixel_extents(pango_layout, &ink, &logical);
	graphene_rect_t bounds, ink_bounds;
	graphene_rect_init(&bounds, logical.x, logical.y, logical.width, logical.height);
	graphene_rect_init(&ink_bounds, ink.x, ink.y, ink.width, ink.height);
	graphene_rect_union(&bounds, &ink_bounds, &bounds);

	jfloat *geometry = (*env)->GetFloatArrayElements(env, geometry_array, NULL);
	jint *colors = (*env)->GetIntArrayElements(env, colors_array, NULL);
	jfloat *offsets = (*env)->GetFloatArrayElements(env, offsets_array, NULL);
	GskColorStop *stops = g_new(GskColorStop, n_stops);
	for (int i = 0; i < n_stops; i++) {
		uint32_t color = colors[i];
		stops[i].offset = CLAMP(offsets[i], i ? stops[i - 1].offset : 0, 1);
		stops[i].color = (GdkRGBA){
			((color >> 16) & 0xff) / 255.f,
			((color >> 8) & 0xff) / 255.f,
			(color & 0xff) / 255.f,
			((color >> 24) & 0xff) / 255.f * android_paint->color.alpha,
		};
	}

	gtk_snapshot_push_mask(snapshot, GSK_MASK_MODE_ALPHA);
	gtk_snapshot_append_layout(snapshot, pango_layout, &(GdkRGBA){1, 1, 1, 1});
	gtk_snapshot_pop(snapshot);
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

	g_free(stops);
	(*env)->ReleaseFloatArrayElements(env, offsets_array, offsets, JNI_ABORT);
	(*env)->ReleaseIntArrayElements(env, colors_array, colors, JNI_ABORT);
	(*env)->ReleaseFloatArrayElements(env, geometry_array, geometry, JNI_ABORT);
}

JNIEXPORT void JNICALL Java_android_text_Layout_native_1draw_1custom_1canvas(JNIEnv *env, jobject object, jlong layout, jobject canvas, jobject paint)
{
	PangoLayout *pango_layout = PANGO_LAYOUT(_PTR(layout));

	const gchar *text = pango_layout_get_text(pango_layout);
	PangoLayoutIter *pango_iter = pango_layout_get_iter(pango_layout);

	/* The only attributes are the shapes of replacement spans: their text is not drawn
	 * and the text after them starts behind their width, so draw run by run. */
	if (pango_layout_get_attributes(pango_layout)) {
		do {
			PangoLayoutRun *run = pango_layout_iter_get_run_readonly(pango_iter);
			if (!run) // the end of a line
				continue;
			gboolean is_shape = FALSE;
			for (GSList *l = run->item->analysis.extra_attrs; l; l = l->next)
				if (((PangoAttribute *)l->data)->klass->type == PANGO_ATTR_SHAPE)
					is_shape = TRUE;
			if (is_shape)
				continue;
			gchar *run_text = g_strndup(text + run->item->offset, run->item->length);
			jstring text_jstr = utf8_to_jstring(env, run_text, -1);
			jint end = 0;
			for (const gchar *p = run_text; *p; p = g_utf8_next_char(p))
				end += g_utf8_get_char(p) > 0xFFFF ? 2 : 1;
			PangoRectangle logical_rect;
			pango_layout_iter_get_run_extents(pango_iter, NULL, &logical_rect);
			jfloat x = (float)logical_rect.x / PANGO_SCALE;
			jfloat y = (float)pango_layout_iter_get_baseline(pango_iter) / PANGO_SCALE;
			J__Canvas__drawText(env, canvas, text_jstr, (jint)0, end, x, y, paint);
			(*env)->DeleteLocalRef(env, text_jstr);
			g_free(run_text);
		} while (pango_layout_iter_next_run(pango_iter));
		pango_layout_iter_free(pango_iter);
		return;
	}

	do {
		PangoLayoutLine *pango_line = pango_layout_iter_get_line_readonly(pango_iter);

		jstring text_jstr = utf8_to_jstring(env, text + pango_line->start_index, -1);
		/* the line's length is in UTF-8 bytes, drawText's end in UTF-16 units */
		jint end = 0;
		for (const gchar *p = text + pango_line->start_index; p < text + pango_line->start_index + pango_line->length; p = g_utf8_next_char(p))
			end += g_utf8_get_char(p) > 0xFFFF ? 2 : 1;
		jfloat y = (float)pango_layout_iter_get_baseline(pango_iter) / PANGO_SCALE;
		/* the line starts where the alignment put it */
		PangoRectangle logical_rect;
		pango_layout_iter_get_line_extents(pango_iter, NULL, &logical_rect);
		jfloat x = (float)logical_rect.x / PANGO_SCALE;
		J__Canvas__drawText(env, canvas, text_jstr, (jint)0, end, x, y, paint);
		(*env)->DeleteLocalRef(env, text_jstr);
	} while (pango_layout_iter_next_line(pango_iter));

	pango_layout_iter_free(pango_iter);
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1line_1for_1offset(JNIEnv *env, jclass class, jlong layout, jint offset)
{
	PangoLayout *pango_layout = _PTR(layout);
	int line;
	int index = utf16_offset_to_index(pango_layout_get_text(pango_layout), offset);
	pango_layout_index_to_line_x(pango_layout, index, FALSE, &line, NULL);
	return line;
}

JNIEXPORT jfloat JNICALL Java_android_text_Layout_native_1get_1primary_1horizontal(JNIEnv *env, jclass class, jlong layout, jint offset)
{
	PangoLayout *pango_layout = _PTR(layout);
	PangoRectangle cursor_rect;
	int index = utf16_offset_to_index(pango_layout_get_text(pango_layout), offset);
	pango_layout_get_cursor_pos(pango_layout, index, &cursor_rect, NULL);
	return (jfloat)cursor_rect.x / PANGO_SCALE;
}

JNIEXPORT jfloat JNICALL Java_android_text_Layout_native_1get_1secondary_1horizontal(JNIEnv *env, jclass class, jlong layout, jint offset)
{
	PangoLayout *pango_layout = _PTR(layout);
	PangoRectangle cursor_rect;
	int index = utf16_offset_to_index(pango_layout_get_text(pango_layout), offset);
	pango_layout_get_cursor_pos(pango_layout, index, NULL, &cursor_rect);
	return (jfloat)cursor_rect.x / PANGO_SCALE;
}

JNIEXPORT jint JNICALL Java_android_text_Layout_native_1get_1offset_1for_1horizontal(JNIEnv *env, jclass class, jlong layout, jint line, jfloat x)
{
	PangoLayout *pango_layout = _PTR(layout);
	if (line < 0 || line >= pango_layout_get_line_count(pango_layout))
		return 0;
	PangoLayoutLine *pango_line = pango_layout_get_line_readonly(pango_layout, line);
	const char *text = pango_layout_get_text(pango_layout);
	/* x is in layout coordinates, the line's x_to_index wants it from the line's start */
	PangoRectangle logical_rect;
	get_line_extents(pango_layout, line, &logical_rect);
	int index, trailing;
	pango_layout_line_x_to_index(pango_line, x * PANGO_SCALE - logical_rect.x, &index, &trailing);
	/* Android returns the nearer edge of the character: behind it if x is in its second half */
	const char *p = text + index;
	while (trailing-- > 0 && *p)
		p = g_utf8_next_char(p);
	/* not behind the line's end, a wrapped line ends before the next line's start */
	int line_end = pango_line->start_index + pango_line->length;
	if (p - text > line_end)
		p = text + line_end;
	return index_to_utf16_offset(text, p - text);
}

JNIEXPORT jfloat JNICALL Java_android_text_Layout_native_1get_1desired_1width(JNIEnv *env, jclass class, jlong layout)
{
	PangoLayout *pango_layout = _PTR(layout);
	int width;
	pango_layout_get_size(pango_layout, &width, NULL);
	return (jfloat)width / PANGO_SCALE;
}

JNIEXPORT void JNICALL Java_android_text_Layout_native_1free(JNIEnv *env, jclass class, jlong layout)
{
	PangoLayout *pango_layout = _PTR(layout);
	g_object_unref(pango_layout);
}
