#ifndef WRAPPER_WIDGET_H
#define WRAPPER_WIDGET_H

#include <gtk/gtk.h>
#include <jni.h>

G_DECLARE_FINAL_TYPE(WrapperWidget, wrapper_widget, WRAPPER, WIDGET, GtkWidget)

struct _WrapperWidget {
	GtkWidget parent_instance;
	GtkWidget *child;
	GtkWidget *background;
	JavaVM *jvm;
	jobject jobj;
	jobject canvas;
	int layout_width;
	int layout_height;
	int real_width;
	int real_height;
	gboolean needs_allocation;
	GskTransform *view_transform; /* of a rotated or scaled view, as it was allocated; else NULL */
	gboolean intercepting_touch;
	gboolean custom_dispatch_touch;
	int hover_x;
	int hover_y;
	bool have_custom_draw_method;
	bool have_custom_computeScroll;
	bool clip_children; // ViewGroup.clipChildren: whether the children's wrappers clip
	/* a GTK-styled child (check button, switch, progress bar, calendar), whose theme sizes are GTK
	 * pixels: shown enlarged by this (the density scale), so it keeps its size in the app's pixels;
	 * 0 for none */
	double child_zoom;
	/* the recorded draw() of a view with its own drawing methods, see wrapper_widget_snapshot() */
	GskRenderNode *draw_node; // what draw() appended, NULL for nothing
	GArray *draw_children;    // struct draw_child: the widgets draw() snapshotted, in order
	gboolean draw_recorded;
	gboolean draw_dirty; // the view was invalidated: draw() has to run again
	gboolean alpha_zero; // a visible view with alpha 0: draw() runs, nothing of it is kept
	gboolean render_effect; // View.setRenderEffect(): what the view draws goes through View.atlApplyRenderEffect()
	int draw_width;
	int draw_height;
	int draw_scale;
};

struct _WrapperWidgetClass {
	GtkWidgetClass parent_class;
};

extern GtkWidget *currently_unmapping;

GtkWidget *wrapper_widget_new(void);
void wrapper_widget_set_child(WrapperWidget *parent, GtkWidget *child);
/* for a child drawn by the GTK theme: see child_zoom */
void wrapper_widget_zoom_gtk_child(WrapperWidget *wrapper);
gboolean wrapper_widget_reallocate_zoomed_child(WrapperWidget *wrapper);
void wrapper_widget_set_jobject(WrapperWidget *wrapper, JNIEnv *env, jobject jobj);
void wrapper_widget_queue_draw(WrapperWidget *wrapper);
/* the view's drawing changed in a way GTK does not see (a child added, layout requested) */
void wrapper_widget_invalidate_recording(WrapperWidget *wrapper);
/* gtk_widget_snapshot_child() for drawing methods called from draw(): the child becomes a
 * replaceable part of the recording when the snapshot is the one being recorded */
void wrapper_widget_snapshot_child(GtkWidget *parent, GtkWidget *child, GtkSnapshot *snapshot);
void wrapper_widget_set_layout_params(WrapperWidget *wrapper, int width, int height);
void wrapper_widget_set_background(WrapperWidget *wrapper, GdkPaintable *paintable);
void wrapper_widget_consume_touch_events(WrapperWidget *wrapper);
void wrapper_widget_register_invalidation_listener(WrapperWidget *wrapper);

bool wrapper_widget_clipped_by_parent(WrapperWidget *wrapper);
void wrapper_widget_update_overflow(WrapperWidget *wrapper);

void _setOnTouchListener(JNIEnv *env, jobject this, GtkWidget *widget);
void view_cancel_touch_sequence(GtkWidget *target, GdkEvent *event);

#endif
