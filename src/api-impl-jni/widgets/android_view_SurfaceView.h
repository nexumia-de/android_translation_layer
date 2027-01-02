#include <gtk/gtk.h>

G_DECLARE_FINAL_TYPE(SurfaceViewWidget, surface_view_widget, SURFACE_VIEW, WIDGET, GtkWidget)

struct _SurfaceViewWidget {
	GtkWidget parent_instance;
	GdkTexture *texture;
	gboolean needs_flip;
	/* the content has no alpha: a SurfaceView with an opaque format, a TextureView unless setOpaque(false) */
	gboolean opaque;
	void (*frame_callback)(SurfaceViewWidget *surface_view_widget);
	/* a GAsyncQueue the widget holds a reference to */
	gpointer frame_callback_data;
	/* called on the main thread for every new texture (the view tells its Java side) */
	void (*texture_callback)(SurfaceViewWidget *surface_view_widget, gpointer data);
	gpointer texture_callback_data;
	/* a TextureView: the app never waits for a free buffer, see bionic_eglSwapBuffers */
	gboolean never_blocks;
	/* when a redraw was last asked for with a new texture (monotonic time) */
	gint64 last_redraw;
	/* when GTK last drew the widget, and when it got its texture (monotonic time, main thread) */
	gint64 last_snapshot;
	gint64 last_texture;
	/* TextureView.setTransform(): the content drawn through this matrix, clipped to the view */
	gboolean has_transform;
	graphene_matrix_t transform;
	/* a TextureView's buffers have at most this many pixels, 0: no limit, see surface_view_widget_get_buffer_size */
	int max_pixels;
	/* SurfaceHolder.setFixedSize(): the buffers' size, 0: the widget's */
	int fixed_width;
	int fixed_height;
};

struct _SurfaceViewWidgetClass {
	GtkWidgetClass parent_class;
};

/* the size of the buffers the app renders into: the widget's, or smaller in the same proportions with max_pixels */
void surface_view_widget_get_buffer_size(SurfaceViewWidget *surface_view_widget, int *width, int *height);
/* redraw: also call surface_view_widget_redraw */
void surface_view_widget_set_texture(SurfaceViewWidget *surface_view_widget, GdkTexture *texture, gboolean needs_flip, gboolean redraw);
/* draw the widget again and tell the view about the new frame */
void surface_view_widget_redraw(SurfaceViewWidget *surface_view_widget);
/* the frame shown, as ARGB colors (Bitmap.setPixels): the texture's rectangle src_x, src_y, src_width x src_height
 * (texture pixels, top-down) scaled to width x height; FALSE when there is no frame or the rectangle is outside it */
gboolean surface_view_widget_copy_pixels(SurfaceViewWidget *surface_view_widget, int src_x, int src_y, int src_width, int src_height, guint32 *out, int width, int height);
