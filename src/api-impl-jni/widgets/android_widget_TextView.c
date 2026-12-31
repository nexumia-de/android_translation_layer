#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"

#include "WrapperWidget.h"

#include "../generated_headers/android_widget_TextView.h"

static GtkLabel *box_get_label(JNIEnv *env, GtkWidget *box)
{
	GtkWidget *label = gtk_widget_get_last_child(GTK_WIDGET(box));
	if (!GTK_IS_LABEL(label))
		label = gtk_widget_get_prev_sibling(label);
	return GTK_LABEL(label);
}

JNIEXPORT jlong JNICALL Java_android_widget_TextView_native_1constructor(JNIEnv *env, jobject this, jobject context, jobject attrs)
{
	const char *text = attribute_set_get_string(env, attrs, "text", NULL);

	//	_SET_OBJ_FIELD(this, "text", "Ljava/lang/String;", _JSTRING(text)); //TODO: sadly this might be needed, but it's not atm

	GtkWidget *wrapper = g_object_ref(wrapper_widget_new());
	GtkWidget *box = gtk_box_new(GTK_ORIENTATION_HORIZONTAL, 0);
	GtkWidget *label = gtk_label_new(text);
	gtk_label_set_wrap(GTK_LABEL(label), TRUE);
	gtk_label_set_xalign(GTK_LABEL(label), 0.f);
	gtk_label_set_yalign(GTK_LABEL(label), 0.f);
	gtk_widget_set_hexpand(label, TRUE);
	gtk_box_append(GTK_BOX(box), label);
	wrapper_widget_set_child(WRAPPER_WIDGET(wrapper), box);
	wrapper_widget_set_jobject(WRAPPER_WIDGET(wrapper), env, this);

	PangoAttrList *pango_attrs = pango_attr_list_new();
	pango_attr_list_insert(pango_attrs, pango_attr_font_features_new("tnum"));
	gtk_label_set_attributes(GTK_LABEL(label), pango_attrs);
	pango_attr_list_unref(pango_attrs);

	return _INTPTR(box);
}

JNIEXPORT void JNICALL Java_android_widget_TextView_native_1setFontFamily(JNIEnv *env, jobject this, jlong widget_ptr, jstring family_jstr)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	GtkStyleContext *style_context = gtk_widget_get_style_context(widget);

	GtkCssProvider *old_provider = g_object_get_data(G_OBJECT(widget), "font_style_provider");
	if (old_provider)
		gtk_style_context_remove_provider(style_context, GTK_STYLE_PROVIDER(old_provider));
	g_object_set_data(G_OBJECT(widget), "font_style_provider", NULL);
	if (!family_jstr)
		return;

	GtkCssProvider *css_provider = gtk_css_provider_new();
	const char *family = (*env)->GetStringUTFChars(env, family_jstr, NULL);
	char *css_string = g_strdup_printf("* { font-family: \"%s\"; }", family);
	(*env)->ReleaseStringUTFChars(env, family_jstr, family);
	gtk_css_provider_load_from_string(css_provider, css_string);
	g_free(css_string);

	gtk_style_context_add_provider(style_context, GTK_STYLE_PROVIDER(css_provider), GTK_STYLE_PROVIDER_PRIORITY_APPLICATION);
	g_object_set_data(G_OBJECT(widget), "font_style_provider", css_provider);
}

JNIEXPORT void JNICALL Java_android_widget_TextView_native_1setGravity(JNIEnv *env, jobject this, jlong widget_ptr, jint gravity)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	/* Gravity.AXIS_*: 1 center, 3 left or start, 5 right or end */
	int horizontal = gravity & 0x7;
	float xalign = horizontal == 1 ? 0.5f : horizontal == 5 ? 1.f : 0.f;
	/* Gravity: 0x10 center_vertical, 0x30 top, 0x50 bottom */
	int vertical = gravity & 0x70;
	float yalign = vertical == 0x10 ? 0.5f : vertical == 0x50 ? 1.f : 0.f;

	if (GTK_IS_BUTTON(widget)) {
		GtkWidget *box = gtk_button_get_child(GTK_BUTTON(widget));
		gtk_widget_set_halign(box, horizontal == 3 ? GTK_ALIGN_START : horizontal == 5 ? GTK_ALIGN_END : GTK_ALIGN_CENTER);
	} else if (GTK_IS_BOX(widget)) {
		GtkLabel *label = box_get_label(env, widget);
		gtk_label_set_xalign(label, xalign);
		gtk_label_set_yalign(label, yalign);
		gtk_label_set_justify(label, xalign == 0.5f ? GTK_JUSTIFY_CENTER : xalign == 1.f ? GTK_JUSTIFY_RIGHT : GTK_JUSTIFY_LEFT);
	}
}

JNIEXPORT void JNICALL Java_android_widget_TextView_native_1setMaxLines(JNIEnv *env, jobject this, jlong widget_ptr, jint max_lines)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	if (!GTK_IS_BOX(widget)) // Button and EditText
		return;
	GtkLabel *label = box_get_label(env, widget);
	gtk_label_set_wrap(label, max_lines != 1);
	gtk_label_set_lines(label, max_lines);
	gtk_label_set_ellipsize(label, max_lines > 0 ? PANGO_ELLIPSIZE_END : PANGO_ELLIPSIZE_NONE);
}

JNIEXPORT void JNICALL Java_android_widget_TextView_native_1setText(JNIEnv *env, jobject this, jobject charseq)
{
	const char *text = charseq ? (*env)->GetStringUTFChars(env, charseq, NULL) : NULL;
	atl_safe_gtk_label_set_text(box_get_label(env, _PTR(_GET_LONG_FIELD(this, "widget"))), text ?: "");
	if (text)
		(*env)->ReleaseStringUTFChars(env, charseq, text);
}

/* we kinda need per-widget css */
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
JNIEXPORT void JNICALL Java_android_widget_TextView_native_1setTextColor(JNIEnv *env, jobject this, jint color)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(_GET_LONG_FIELD(this, "widget")));

	GtkStyleContext *style_context = gtk_widget_get_style_context(widget);

	GtkCssProvider *old_provider = g_object_get_data(G_OBJECT(widget), "color_style_provider");
	if (old_provider)
		gtk_style_context_remove_provider(style_context, GTK_STYLE_PROVIDER(old_provider));

	GtkCssProvider *css_provider = gtk_css_provider_new();

	char *css_string = g_markup_printf_escaped("* { color: #%06x%02x; }", color & 0xFFFFFF, (color >> 24) & 0xFF);
	gtk_css_provider_load_from_string(css_provider, css_string);
	g_free(css_string);

	gtk_style_context_add_provider(style_context, GTK_STYLE_PROVIDER(css_provider), GTK_STYLE_PROVIDER_PRIORITY_APPLICATION);
	g_object_set_data(G_OBJECT(widget), "color_style_provider", css_provider);
}
#pragma GCC diagnostic pop

JNIEXPORT void JNICALL Java_android_widget_TextView_native_1setTextSize(JNIEnv *env, jobject this, jfloat size)
{
	GtkLabel *label = box_get_label(env, _PTR(_GET_LONG_FIELD(this, "widget")));
	PangoAttrList *attrs;

	PangoAttrList *old_attrs = gtk_label_get_attributes(label);
	if (old_attrs)
		attrs = pango_attr_list_copy(old_attrs);
	else
		attrs = pango_attr_list_new();

	PangoAttribute *size_attr = pango_attr_size_new_absolute(size * PANGO_SCALE); // pixels, not points
	pango_attr_list_change(attrs, size_attr);
	gtk_label_set_attributes(label, attrs);

	pango_attr_list_unref(attrs);
}

/* The label's own attributes (font features, setTextSize) cover the whole text; those
 * of the text's spans have the span's range and are replaced. */
static gboolean is_span_attr(PangoAttribute *attr, gpointer data)
{
	return attr->end_index != PANGO_ATTR_INDEX_TO_TEXT_END;
}

static void insert_span_attr(PangoAttrList *attrs, PangoAttribute *attr, guint start_index, guint end_index)
{
	attr->start_index = start_index;
	attr->end_index = end_index;
	pango_attr_list_insert(attrs, attr);
}

/* layout is an android.text.Layout of the text with its spans applied as Pango
 * attributes (Layout.applyCharacterStyles); offset is the length in bytes of what the
 * label shows before the text. A span's font is split into the fields that differ from
 * the layout's own font, so a size span keeps the label's family and the other way round. */
JNIEXPORT void JNICALL Java_android_widget_TextView_native_1setSpanStyles(JNIEnv *env, jobject this, jlong widget_ptr, jobject layout, jint offset)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	if (!GTK_IS_BOX(widget)) // Button and EditText
		return;
	GtkLabel *label = box_get_label(env, widget);

	PangoAttrList *old_attrs = gtk_label_get_attributes(label);
	PangoAttrList *attrs = old_attrs ? pango_attr_list_copy(old_attrs) : pango_attr_list_new();
	PangoAttrList *removed = pango_attr_list_filter(attrs, is_span_attr, NULL);
	if (removed)
		pango_attr_list_unref(removed);

	PangoLayout *pango_layout = layout ? PANGO_LAYOUT(_PTR(_GET_LONG_FIELD(layout, "layout"))) : NULL;
	PangoAttrList *span_attrs = pango_layout ? pango_layout_get_attributes(pango_layout) : NULL;
	GSList *list = span_attrs ? pango_attr_list_get_attributes(span_attrs) : NULL;
	const PangoFontDescription *base = pango_layout ? pango_layout_get_font_description(pango_layout) : NULL;
	for (GSList *l = list; l; l = l->next) {
		PangoAttribute *attr = l->data;
		guint start_index = attr->start_index + offset;
		guint end_index = attr->end_index + offset;
		if (attr->klass->type == PANGO_ATTR_FONT_DESC) {
			const PangoFontDescription *font = ((PangoAttrFontDesc *)attr)->desc;
			PangoFontMask mask = pango_font_description_get_set_fields(font);
			if ((mask & PANGO_FONT_MASK_FAMILY) && (!base || g_strcmp0(pango_font_description_get_family(font), pango_font_description_get_family(base))))
				insert_span_attr(attrs, pango_attr_family_new(pango_font_description_get_family(font)), start_index, end_index);
			if ((mask & PANGO_FONT_MASK_WEIGHT) && (!base || pango_font_description_get_weight(font) != pango_font_description_get_weight(base)))
				insert_span_attr(attrs, pango_attr_weight_new(pango_font_description_get_weight(font)), start_index, end_index);
			if ((mask & PANGO_FONT_MASK_STYLE) && (!base || pango_font_description_get_style(font) != pango_font_description_get_style(base)))
				insert_span_attr(attrs, pango_attr_style_new(pango_font_description_get_style(font)), start_index, end_index);
			if ((mask & PANGO_FONT_MASK_SIZE) && (!base || pango_font_description_get_size(font) != pango_font_description_get_size(base))) {
				int size = pango_font_description_get_size(font);
				insert_span_attr(attrs, pango_font_description_get_size_is_absolute(font) ? pango_attr_size_new_absolute(size) : pango_attr_size_new(size), start_index, end_index);
			}
			pango_attribute_destroy(attr);
		} else if (attr->klass->type == PANGO_ATTR_SHAPE) {
			pango_attribute_destroy(attr); // replacement spans: GtkLabel draws no placeholders
		} else {
			insert_span_attr(attrs, attr, start_index, end_index);
		}
	}
	g_slist_free(list);

	gtk_label_set_attributes(label, attrs);
	pango_attr_list_unref(attrs);
}

/* Draws the paintable of an image span's shape attribute (its data); the ink rectangle is
 * where, relative to the start of the shape on the baseline. GTK's renderer calls the
 * context's cairo shape renderer for shapes it has no handler for (gskpango.c). */
static void draw_image_shape(cairo_t *cr, PangoAttrShape *attr, gboolean do_path, gpointer data)
{
	if (do_path || !GDK_IS_PAINTABLE(attr->data))
		return;
	double width = (double)attr->ink_rect.width / PANGO_SCALE;
	double height = (double)attr->ink_rect.height / PANGO_SCALE;
	GtkSnapshot *snapshot = gtk_snapshot_new();
	gdk_paintable_snapshot(GDK_PAINTABLE(attr->data), snapshot, width, height);
	GskRenderNode *node = gtk_snapshot_free_to_node(snapshot);
	if (!node)
		return;
	double x, y;
	cairo_get_current_point(cr, &x, &y);
	cairo_save(cr);
	cairo_translate(cr, x + (double)attr->ink_rect.x / PANGO_SCALE, y + (double)attr->ink_rect.y / PANGO_SCALE);
	gsk_render_node_draw(node, cr);
	cairo_restore(cr);
	gsk_render_node_unref(node);
}

static gpointer copy_paintable(gconstpointer paintable)
{
	return g_object_ref((gpointer)paintable);
}

/* An ImageSpan over the bytes start to end of the label's text: its room is width x ascent
 * above the baseline, its drawable is drawn at x, y relative to the baseline, at its bounds.
 * Called after native_setSpanStyles, which removes it again with the other span attributes. */
JNIEXPORT void JNICALL Java_android_widget_TextView_native_1addImageSpan(JNIEnv *env, jobject this, jlong widget_ptr, jobject drawable, jint start, jint end, jint width, jint ascent, jint x, jint y)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	if (!GTK_IS_BOX(widget)) // Button and EditText
		return;
	GtkLabel *label = box_get_label(env, widget);
	if (end > (jint)strlen(gtk_label_get_text(label)))
		return;
	g_autoptr(GdkPaintable) paintable = atl_drawable_paintable_at_bounds(env, drawable);
	if (!paintable)
		return;

	PangoContext *context = gtk_widget_get_pango_context(GTK_WIDGET(label));
	if (pango_cairo_context_get_shape_renderer(context, NULL) != draw_image_shape)
		pango_cairo_context_set_shape_renderer(context, draw_image_shape, NULL, NULL);

	PangoRectangle logical = {0, -ascent * PANGO_SCALE, width * PANGO_SCALE, ascent * PANGO_SCALE};
	PangoRectangle ink = {x * PANGO_SCALE, y * PANGO_SCALE, gdk_paintable_get_intrinsic_width(paintable) * PANGO_SCALE, gdk_paintable_get_intrinsic_height(paintable) * PANGO_SCALE};
	PangoAttrList *old_attrs = gtk_label_get_attributes(label);
	PangoAttrList *attrs = old_attrs ? pango_attr_list_copy(old_attrs) : pango_attr_list_new();
	/* the first character takes the room, the others none (as for ReplacementSpans in Layout) */
	const char *text = gtk_label_get_text(label);
	guint second = g_utf8_next_char(text + start) - text;
	if (second > (guint)end)
		second = end;
	insert_span_attr(attrs, pango_attr_shape_new_with_data(&ink, &logical, g_object_ref(paintable), copy_paintable, g_object_unref), start, second);
	if (second < (guint)end) {
		PangoRectangle empty = {0, 0, 0, 0};
		insert_span_attr(attrs, pango_attr_shape_new(&empty, &empty), second, end);
	}
	gtk_label_set_attributes(label, attrs);
	pango_attr_list_unref(attrs);
}

JNIEXPORT void JNICALL Java_android_widget_TextView_native_1set_1markup(JNIEnv *env, jobject this, jint value)
{
	GtkLabel *label = box_get_label(env, _PTR(_GET_LONG_FIELD(this, "widget")));

	gtk_label_set_use_markup(label, value);
}

JNIEXPORT void JNICALL Java_android_widget_TextView_native_1setCompoundDrawables(JNIEnv *env, jobject this, jlong widget_ptr, jobject left, jobject top, jobject right, jobject bottom)
{
	GtkWidget *box = GTK_WIDGET(_PTR(widget_ptr));
	gtk_orientable_set_orientation(GTK_ORIENTABLE(box), (left || right) ? GTK_ORIENTATION_HORIZONTAL : GTK_ORIENTATION_VERTICAL);

	/* drawn at their bounds, as on Android (e.g. an icon an app scales down) */
	GdkPaintable *before = atl_drawable_paintable_at_bounds(env, left ?: top);
	GdkPaintable *after = atl_drawable_paintable_at_bounds(env, right ?: bottom);
	GdkPaintable *paintable = before; // paintable before text
	GtkWidget *picture = gtk_widget_get_first_child(box);
	if (GTK_IS_PICTURE(picture)) {
		gtk_picture_set_paintable(GTK_PICTURE(picture), paintable);
	} else if (paintable) {
		picture = gtk_picture_new_for_paintable(paintable);
		/* at its own size, centered beside the text, as on Android */
		gtk_widget_set_halign(picture, GTK_ALIGN_CENTER);
		gtk_widget_set_valign(picture, GTK_ALIGN_CENTER);
		gtk_widget_insert_after(picture, box, NULL);
	}

	paintable = after; // paintable after text
	picture = gtk_widget_get_last_child(box);
	if (GTK_IS_PICTURE(picture)) {
		gtk_picture_set_paintable(GTK_PICTURE(picture), paintable);
	} else if (paintable) {
		picture = gtk_picture_new_for_paintable(paintable);
		/* at its own size, centered beside the text, as on Android */
		gtk_widget_set_halign(picture, GTK_ALIGN_CENTER);
		gtk_widget_set_valign(picture, GTK_ALIGN_CENTER);
		gtk_widget_insert_before(picture, box, NULL);
	}
	g_clear_object(&before);
	g_clear_object(&after);
}

JNIEXPORT void JNICALL Java_android_widget_TextView_native_1setCompoundDrawablePadding(JNIEnv *env, jobject this, jlong widget_ptr, jint pad)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	/* the box holding the label and the drawables; a Button keeps it inside its GtkButton, and
	 * subclasses without one (EditText) have no compound drawables */
	if (GTK_IS_BUTTON(widget))
		widget = gtk_button_get_child(GTK_BUTTON(widget));
	if (widget && GTK_IS_BOX(widget))
		gtk_box_set_spacing(GTK_BOX(widget), pad);
}
