#include "pango/pango-layout.h"
#include <gdk/gdk.h>
#include <gtk/gtk.h>
#include <gsk/gsk.h>
#include <pango/pango.h>

struct AndroidPaint {
	GdkRGBA color;
	GskStroke *gsk_stroke;
	PangoFontDescription *font;
	PangoAlignment alignment;
	/* setShadowLayer(): only drawn behind text */
	GdkRGBA shadow_color;
	float shadow_radius, shadow_dx, shadow_dy;
	graphene_matrix_t color_matrix;
	graphene_vec4_t color_offset;
	bool is_fill : 1;
	bool is_stroke : 1;
	bool use_color_filter : 1;
	bool has_shadow : 1;
};

/* gtk_snapshot_append_layout() for a paint: Paint.Style (fill, stroke, both) and the shadow layer */
void atl_snapshot_append_text(GtkSnapshot *snapshot, PangoLayout *layout, const struct AndroidPaint *paint);
