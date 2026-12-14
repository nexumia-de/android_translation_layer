#include <cairo.h>
#include <pango/pangocairo.h>

#include "AndroidPaint.h"

/* the outline of the glyphs, with the layout's origin at 0,0 */
static GskPath *layout_to_path(PangoLayout *layout)
{
	cairo_surface_t *surface = cairo_image_surface_create(CAIRO_FORMAT_A8, 1, 1);
	cairo_t *cr = cairo_create(surface);
	pango_cairo_layout_path(cr, layout);
	cairo_path_t *cairo_path = cairo_copy_path(cr);
	GskPathBuilder *builder = gsk_path_builder_new();
	for (int i = 0; i < cairo_path->num_data; i += cairo_path->data[i].header.length) {
		cairo_path_data_t *data = &cairo_path->data[i];
		switch (data->header.type) {
			case CAIRO_PATH_MOVE_TO:
				gsk_path_builder_move_to(builder, data[1].point.x, data[1].point.y);
				break;
			case CAIRO_PATH_LINE_TO:
				gsk_path_builder_line_to(builder, data[1].point.x, data[1].point.y);
				break;
			case CAIRO_PATH_CURVE_TO:
				gsk_path_builder_cubic_to(builder, data[1].point.x, data[1].point.y, data[2].point.x, data[2].point.y, data[3].point.x, data[3].point.y);
				break;
			case CAIRO_PATH_CLOSE_PATH:
				gsk_path_builder_close(builder);
				break;
		}
	}
	cairo_path_destroy(cairo_path);
	cairo_destroy(cr);
	cairo_surface_destroy(surface);
	return gsk_path_builder_free_to_path(builder);
}

/*
 * Android draws text with the paint's style: FILL fills the glyphs, STROKE draws only their outline
 * (width, join and cap of the paint) and FILL_AND_STROKE both, the stroke over the fill. Subtitles
 * (Media3's SubtitlePainter) get their black outline with a STROKE pass under a FILL pass. The
 * shadow layer (setShadowLayer) is the blurred, offset shadow of everything the text draws.
 */
void atl_snapshot_append_text(GtkSnapshot *snapshot, PangoLayout *layout, const struct AndroidPaint *paint)
{
	if (paint->has_shadow)
		gtk_snapshot_push_shadow(snapshot, &(GskShadow){paint->shadow_color, paint->shadow_dx, paint->shadow_dy, paint->shadow_radius}, 1);
	if (paint->is_fill || !paint->is_stroke)
		gtk_snapshot_append_layout(snapshot, layout, &paint->color);
	if (paint->is_stroke) {
		GskPath *path = layout_to_path(layout);
		gtk_snapshot_append_stroke(snapshot, path, paint->gsk_stroke, &paint->color);
		gsk_path_unref(path);
	}
	if (paint->has_shadow)
		gtk_snapshot_pop(snapshot);
}
