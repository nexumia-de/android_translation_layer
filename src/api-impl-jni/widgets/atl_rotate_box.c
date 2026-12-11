#include <math.h>

#include "atl_rotate_box.h"

struct _AtlRotateBox {
	GtkWidget parent;
	GtkWidget *child;
	gboolean rotated;
	/* app pixels per GTK pixel: the child is laid out in the app's pixels (density scale, see
	 * atl_display_scale) and drawn scaled down, so it gets the output's full resolution */
	double scale;
};

G_DEFINE_TYPE(AtlRotateBox, atl_rotate_box, GTK_TYPE_WIDGET)

AtlRotateBox *atl_window_rotate_box;

static void atl_rotate_box_measure(GtkWidget *widget, GtkOrientation orientation, int for_size,
                                   int *minimum, int *natural, int *minimum_baseline, int *natural_baseline)
{
	AtlRotateBox *self = ATL_ROTATE_BOX(widget);
	*minimum = *natural = 0;
	*minimum_baseline = *natural_baseline = -1;
	if (!self->child)
		return;
	/* turned, the child's width is the box's height */
	GtkOrientation child_orientation = self->rotated ? (orientation == GTK_ORIENTATION_HORIZONTAL ? GTK_ORIENTATION_VERTICAL : GTK_ORIENTATION_HORIZONTAL) : orientation;
	int child_for_size = self->rotated || for_size < 0 ? -1 : (int)(for_size * self->scale);
	gtk_widget_measure(self->child, child_orientation, child_for_size, minimum, natural, NULL, NULL);
	*minimum = ceil(*minimum / self->scale);
	*natural = ceil(*natural / self->scale);
}

static void atl_rotate_box_size_allocate(GtkWidget *widget, int width, int height, int baseline)
{
	AtlRotateBox *self = ATL_ROTATE_BOX(widget);
	if (!self->child)
		return;
	GskTransform *transform = NULL;
	if (self->rotated) {
		/* the child's top edge along the right edge of the screen */
		transform = gsk_transform_translate(transform, &GRAPHENE_POINT_INIT(width, 0));
		transform = gsk_transform_rotate(transform, 90);
		int tmp = width;
		width = height;
		height = tmp;
		baseline = -1;
	}
	if (self->scale != 1) {
		transform = gsk_transform_scale(transform, 1 / self->scale, 1 / self->scale);
		width = round(width * self->scale);
		height = round(height * self->scale);
		baseline = -1;
	}
	gtk_widget_allocate(self->child, width, height, baseline, transform);
}

/* allocates the child again as it is, with the box's transform (see atl_ensure_widget_snapshotability) */
void atl_rotate_box_reallocate_child(AtlRotateBox *self)
{
	atl_rotate_box_size_allocate(GTK_WIDGET(self), gtk_widget_get_width(GTK_WIDGET(self)), gtk_widget_get_height(GTK_WIDGET(self)), -1);
}

static void atl_rotate_box_dispose(GObject *object)
{
	AtlRotateBox *self = ATL_ROTATE_BOX(object);
	g_clear_pointer(&self->child, gtk_widget_unparent);
	G_OBJECT_CLASS(atl_rotate_box_parent_class)->dispose(object);
}

static void atl_rotate_box_class_init(AtlRotateBoxClass *klass)
{
	G_OBJECT_CLASS(klass)->dispose = atl_rotate_box_dispose;
	GTK_WIDGET_CLASS(klass)->measure = atl_rotate_box_measure;
	GTK_WIDGET_CLASS(klass)->size_allocate = atl_rotate_box_size_allocate;
}

static void atl_rotate_box_init(AtlRotateBox *self)
{
	self->scale = 1;
}

GtkWidget *atl_rotate_box_new(GtkWidget *child)
{
	AtlRotateBox *self = g_object_new(ATL_TYPE_ROTATE_BOX, NULL);
	self->child = child;
	self->scale = atl_display_scale();
	gtk_widget_set_parent(child, GTK_WIDGET(self));
	return GTK_WIDGET(self);
}

static double display_scale = 0;

/* the density scale of the app: the output's scale (3 on a phone at 300 %), rounded to a whole dpi
 * as DisplayMetrics.densityDpi is an int; ATL_SCALE overrides it (1 draws the app at density 1, as
 * ATL did before) */
double atl_display_scale(void)
{
	if (display_scale)
		return display_scale;
	double scale = 1;
	const char *env = getenv("ATL_SCALE");
	if (env && g_ascii_strtod(env, NULL) > 0) {
		scale = g_ascii_strtod(env, NULL);
	} else {
		GdkDisplay *display = gdk_display_get_default();
		GListModel *monitors = display ? gdk_display_get_monitors(display) : NULL;
		GdkMonitor *monitor = monitors && g_list_model_get_n_items(monitors) ? g_list_model_get_item(monitors, 0) : NULL;
		if (monitor) {
			scale = gdk_monitor_get_scale(monitor);
			g_object_unref(monitor);
		}
	}
	display_scale = MAX(round(scale * 160), 80) / 160.0;
	return display_scale;
}

/* a point of widget in the coordinates of the app content it is in (the window's or a popup's box):
 * the app's pixels, as Android's raw and screen coordinates */
gboolean atl_compute_app_point(GtkWidget *widget, double x, double y, double *out_x, double *out_y)
{
	GtkWidget *box = widget;
	while (box && !ATL_IS_ROTATE_BOX(box))
		box = gtk_widget_get_parent(box);
	GtkWidget *root = box ? ATL_ROTATE_BOX(box)->child : GTK_WIDGET(gtk_widget_get_native(widget));
	graphene_point_t p;
	if (!root || !gtk_widget_compute_point(widget, root, &GRAPHENE_POINT_INIT(x, y), &p))
		return FALSE;
	*out_x = p.x;
	*out_y = p.y;
	return TRUE;
}

void atl_rotate_box_set_rotated(AtlRotateBox *self, gboolean rotated)
{
	if (self->rotated == rotated)
		return;
	self->rotated = rotated;
	gtk_widget_queue_resize(GTK_WIDGET(self));
}

gboolean atl_rotate_box_get_rotated(AtlRotateBox *self)
{
	return self && self->rotated;
}
