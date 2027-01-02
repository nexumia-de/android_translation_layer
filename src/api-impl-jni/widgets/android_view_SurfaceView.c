#include <gtk/gtk.h>
#include <math.h>
#include <string.h>

#include "../defines.h"
#include "../util.h"

#include "WrapperWidget.h"
#include "marshal.h"

#include "../generated_headers/android_view_SurfaceView.h"
#include "android_view_SurfaceView.h"
#include "atl_rotate_box.h"

G_DEFINE_TYPE(SurfaceViewWidget, surface_view_widget, GTK_TYPE_WIDGET)

static void surface_view_widget_init(SurfaceViewWidget *surface_view_widget)
{
	/* Android's default for both SurfaceView (PixelFormat.OPAQUE) and TextureView */
	surface_view_widget->opaque = TRUE;
}

// resize signal copied from GtkDrawingArea
enum {
	RESIZE,
	LAST_SIGNAL
};

static guint signals[LAST_SIGNAL] = {
	0,
};

static void surface_view_widget_size_allocate(GtkWidget *widget, int width, int height, int baseline)
{
	g_signal_emit(widget, signals[RESIZE], 0, width, height);
	for (GtkWidget *child = gtk_widget_get_first_child(widget); child; child = gtk_widget_get_next_sibling(child)) {
		gtk_widget_size_allocate(child, &(GtkAllocation){.x = 0, .y = 0, .width = width, .height = height}, baseline);
	}
}

static void surface_view_widget_snapshot(GtkWidget *widget, GdkSnapshot *snapshot)
{
	SurfaceViewWidget *surface_view_widget = SURFACE_VIEW_WIDGET(widget);
	surface_view_widget->last_snapshot = g_get_monotonic_time();
#if (GTK_MAJOR_VERSION >= 4 && GTK_MINOR_VERSION >= 22)
	if (getenv("ATL_DIRECT_EGL")) {
		graphene_rect_t bounds = GRAPHENE_RECT_INIT(0, 0, gtk_widget_get_width(widget), gtk_widget_get_height(widget));
		/* the exact color doesn't really matter with GSK_PORTER_DUFF_CLEAR */
		GskRenderNode *hole = gsk_color_node_new(&(GdkRGBA){0, 0, 0, 0}, &bounds);
		GskRenderNode *mask = gsk_color_node_new(&(GdkRGBA){1, 1, 1, 1}, &bounds);
		GskRenderNode *holepunch = gsk_composite_node_new(hole, mask, GSK_PORTER_DUFF_CLEAR);
		gtk_snapshot_append_node(snapshot, holepunch);
		return;
	}
#endif
	if (surface_view_widget->texture) {
		graphene_rect_t bounds = GRAPHENE_RECT_INIT(0, 0, gtk_widget_get_width(widget), gtk_widget_get_height(widget));
		if (surface_view_widget->has_transform) {
			/* Android maps the content (the view's rectangle) through the matrix and clips it to the view */
			gtk_snapshot_push_clip(snapshot, &bounds);
			gtk_snapshot_save(snapshot);
			gtk_snapshot_transform_matrix(snapshot, &surface_view_widget->transform);
		}
		if (surface_view_widget->needs_flip) {
			gtk_snapshot_save(snapshot);
			gtk_snapshot_translate(snapshot, &GRAPHENE_POINT_INIT(0, gtk_widget_get_height(widget)));
			gtk_snapshot_scale(snapshot, 1, -1);
		}
		gtk_snapshot_append_texture(snapshot, surface_view_widget->texture, &bounds);
		if (surface_view_widget->needs_flip)
			gtk_snapshot_restore(snapshot);
		if (surface_view_widget->has_transform) {
			gtk_snapshot_restore(snapshot);
			gtk_snapshot_pop(snapshot);
		}
	}
	if (surface_view_widget->frame_callback) {
		surface_view_widget->frame_callback(surface_view_widget);
		surface_view_widget->frame_callback = NULL;
	}
}

static void surface_view_widget_dispose(GObject *object)
{
	SurfaceViewWidget *surface_view_widget = SURFACE_VIEW_WIDGET(object);
	if (surface_view_widget->texture) {
		g_object_unref(surface_view_widget->texture);
		surface_view_widget->texture = NULL;
	}
	surface_view_widget->frame_callback = NULL;
	g_clear_pointer(&surface_view_widget->frame_callback_data, g_async_queue_unref);
	G_OBJECT_CLASS(surface_view_widget_parent_class)->dispose(object);
}

/*
 * The widget left the window (after the app was told its surface is gone, see on_unrealize):
 * Android drops a TextureView's layer and a SurfaceView's surface then, and so does this. The
 * texture of the last frame kept the surface's buffers (dmabufs) alive for as long as the widget
 * lived, and a frame queued later is not taken (queue_texture); Duolingo's lessons left a few
 * hundred dmabuf files open this way.
 */
static void surface_view_widget_unrealize(GtkWidget *widget)
{
	SurfaceViewWidget *surface_view_widget = SURFACE_VIEW_WIDGET(widget);
	g_clear_object(&surface_view_widget->texture);
	surface_view_widget->frame_callback = NULL;
	GTK_WIDGET_CLASS(surface_view_widget_parent_class)->unrealize(widget);
}

static void surface_view_widget_class_init(SurfaceViewWidgetClass *class)
{
	GtkWidgetClass *widget_class = GTK_WIDGET_CLASS(class);

	// resize signal copied from GtkDrawingArea
	widget_class->size_allocate = surface_view_widget_size_allocate;
	widget_class->snapshot = surface_view_widget_snapshot;
	widget_class->unrealize = surface_view_widget_unrealize;
	G_OBJECT_CLASS(class)->dispose = surface_view_widget_dispose;

	signals[RESIZE] =
	    g_signal_new("resize",
	                 G_TYPE_FROM_CLASS(class),
	                 G_SIGNAL_RUN_LAST,
	                 G_STRUCT_OFFSET(GtkDrawingAreaClass, resize),
	                 NULL, NULL,
	                 g_cclosure_user_marshal_VOID__INT_INT,
	                 G_TYPE_NONE, 2, G_TYPE_INT, G_TYPE_INT);
	g_signal_set_va_marshaller(signals[RESIZE],
	                           G_TYPE_FROM_CLASS(class),
	                           g_cclosure_user_marshal_VOID__INT_INTv);
}

GtkWidget *surface_view_widget_new(void)
{
	return g_object_new(surface_view_widget_get_type(), NULL);
}

/*
 * width and height: in the widget's size, out the buffers' size. The frame is scaled to the
 * widget when it is drawn. Duolingo's end of lesson picture is 3.5 times as wide as the window,
 * and Mesa's freedreno needs 240 ms per frame for a surface of that size with 4x MSAA.
 */
void surface_view_widget_get_buffer_size(SurfaceViewWidget *surface_view_widget, int *width, int *height)
{
	if (surface_view_widget->fixed_width > 0 && surface_view_widget->fixed_height > 0) {
		*width = surface_view_widget->fixed_width;
		*height = surface_view_widget->fixed_height;
		return;
	}
	double pixels = (double)*width * *height;
	if (surface_view_widget->max_pixels <= 0 || pixels <= surface_view_widget->max_pixels)
		return;
	double factor = sqrt(surface_view_widget->max_pixels / pixels);
	*width = MAX(1, (int)(*width * factor));
	*height = MAX(1, (int)(*height * factor));
}

void surface_view_widget_set_texture(SurfaceViewWidget *surface_view_widget, GdkTexture *texture, gboolean needs_flip, gboolean redraw)
{
	if (surface_view_widget->texture)
		g_object_unref(surface_view_widget->texture);
	surface_view_widget->texture = texture;
	surface_view_widget->last_texture = g_get_monotonic_time();
	surface_view_widget->needs_flip = needs_flip;
	if (redraw)
		surface_view_widget_redraw(surface_view_widget);
}

void surface_view_widget_redraw(SurfaceViewWidget *surface_view_widget)
{
	atl_widget_queue_draw(GTK_WIDGET(surface_view_widget));
	if (surface_view_widget->texture_callback)
		surface_view_widget->texture_callback(surface_view_widget, surface_view_widget->texture_callback_data);
}

// ---

/*
 * The view is held weakly: a global reference kept the SurfaceView or TextureView (and with its
 * context the whole activity) from ever being collected, so its widget, the widget's last frame
 * and the buffers behind it were never freed. The data lives as long as the widget and the idle
 * callbacks it queued.
 */
struct jni_callback_data {
	gint refs;
	JavaVM *jvm;
	jweak this;
	GtkWidget *widget; // NULL once the widget is gone
	gint resize_width;
	gint resize_height;
};

static struct jni_callback_data *callback_data_ref(struct jni_callback_data *d)
{
	g_atomic_int_inc(&d->refs);
	return d;
}

static void callback_data_unref(gpointer data)
{
	struct jni_callback_data *d = data;
	if (!g_atomic_int_dec_and_test(&d->refs))
		return;
	JNIEnv *env;
	if ((*d->jvm)->GetEnv(d->jvm, (void **)&env, JNI_VERSION_1_6) == JNI_OK)
		_WEAK_UNREF(d->this);
	free(d);
}

/* the widget is finalized */
static void callback_data_widget_gone(gpointer data)
{
	struct jni_callback_data *d = data;
	d->widget = NULL;
	callback_data_unref(d);
}

static struct jni_callback_data *callback_data_new(JNIEnv *env, jobject this, GtkWidget *widget)
{
	struct jni_callback_data *d = calloc(1, sizeof(struct jni_callback_data));
	d->refs = 1;
	(*env)->GetJavaVM(env, &d->jvm);
	d->this = _WEAK_REF(this);
	d->widget = widget;
	g_object_set_data_full(G_OBJECT(widget), "atl-jni-callback-data", d, callback_data_widget_gone);
	return d;
}

/* a local reference to the view, NULL if it was collected; the main loop never returns to Java,
 * so the caller deletes it */
static jobject callback_data_view(JNIEnv **env, struct jni_callback_data *d)
{
	if (!d->widget)
		return NULL;
	(*d->jvm)->GetEnv(d->jvm, (void **)env, JNI_VERSION_1_6);
	return (**env)->NewLocalRef(*env, d->this);
}

static void callback_done(JNIEnv *env, jobject view)
{
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
		(*env)->ExceptionClear(env);
	}
	(*env)->DeleteLocalRef(env, view);
}

static gboolean on_resize_delayed(struct jni_callback_data *d)
{
	JNIEnv *env;
	jobject view = callback_data_view(&env, d);
	if (!view)
		return G_SOURCE_REMOVE;

	// TODO: are there cases where returning RGBA_8888 is a bad idea?
	// NOTE: we want to call the private method of android.view.SurfaceView, not the related method with this name in the API
	J__SurfaceView__surfaceChanged(env, view, 1 /*RGBA_8888*/, d->resize_width, d->resize_height);
	callback_done(env, view);

	return G_SOURCE_REMOVE;
}

static void on_resize(GtkWidget *self, gint width, gint height, struct jni_callback_data *d)
{
	d->resize_width = width;
	d->resize_height = height;

	g_idle_add_full(G_PRIORITY_HIGH_IDLE + 20, G_SOURCE_FUNC(on_resize_delayed), callback_data_ref(d), callback_data_unref);
}

static gboolean on_realize_delayed(struct jni_callback_data *d)
{
	/* unrealized again before this ran: no surface to announce */
	if (!d->widget || !gtk_widget_get_realized(d->widget))
		return G_SOURCE_REMOVE;

	JNIEnv *env;
	jobject view = callback_data_view(&env, d);
	if (!view)
		return G_SOURCE_REMOVE;

	// NOTE: we want to call the private method of android.view.SurfaceView, not the related method with this name in the API
	J__SurfaceView__surfaceCreated(env, view);
	callback_done(env, view);

	return G_SOURCE_REMOVE;
}

static void on_realize(GtkWidget *self, struct jni_callback_data *d)
{
	g_idle_add_full(G_PRIORITY_HIGH_IDLE + 20, G_SOURCE_FUNC(on_realize_delayed), callback_data_ref(d), callback_data_unref);
}

/*
 * The widget left the window (its activity was destroyed or the view removed).
 * Android calls surfaceDestroyed then; apps detach their renderer from the surface
 * in it. Without it CoMaps kept rendering into the old surface after the activity
 * was recreated (night mode switch) and the new map stayed black.
 */
static void on_unrealize(GtkWidget *self, struct jni_callback_data *d)
{
	JNIEnv *env;
	jobject view = callback_data_view(&env, d);
	if (!view)
		return;

	/* not delayed: the app must stop rendering before the widget is gone */
	J__SurfaceView__surfaceDestroyed(env, view);
	callback_done(env, view);
}

/* a new frame: Compose draws the widget into its own layer, which only a Java invalidation redraws */
static void surface_view_on_texture(SurfaceViewWidget *surface_view_widget, gpointer data)
{
	struct jni_callback_data *d = data;
	JNIEnv *env;
	jobject view = callback_data_view(&env, d);
	if (!view)
		return;

	J__SurfaceView__frameUpdated(env, view);
	callback_done(env, view);
}

JNIEXPORT jlong JNICALL Java_android_view_SurfaceView_native_1constructor(JNIEnv *env, jobject this, jobject context, jobject attrs)
{
	GtkWidget *wrapper = g_object_ref(wrapper_widget_new());
	GtkWidget *dummy = surface_view_widget_new();
	gtk_widget_set_name(dummy, "dummy widget for SurfaceView");
	GtkWidget *graphics_offload = gtk_graphics_offload_new(dummy);
	wrapper_widget_set_child(WRAPPER_WIDGET(wrapper), graphics_offload);
	wrapper_widget_set_jobject(WRAPPER_WIDGET(wrapper), env, this);
	// TODO: is this correct for all usecases? how do we know when it's not?
	gtk_widget_set_hexpand(wrapper, true);
	gtk_widget_set_vexpand(wrapper, true);

	struct jni_callback_data *callback_data = callback_data_new(env, this, dummy);

	g_signal_connect(dummy, "resize", G_CALLBACK(on_resize), callback_data);
	g_signal_connect(dummy, "realize", G_CALLBACK(on_realize), callback_data);
	g_signal_connect(dummy, "unrealize", G_CALLBACK(on_unrealize), callback_data);
	SURFACE_VIEW_WIDGET(dummy)->texture_callback = surface_view_on_texture;
	SURFACE_VIEW_WIDGET(dummy)->texture_callback_data = callback_data;

	return _INTPTR(graphics_offload);
}

JNIEXPORT jlong JNICALL Java_android_view_SurfaceView_native_1createSnapshot(JNIEnv *env, jclass class)
{
	return _INTPTR(gtk_snapshot_new());
}

extern GtkWindow *window;

JNIEXPORT void JNICALL Java_android_view_SurfaceView_native_1postSnapshot(JNIEnv *env, jclass class, jlong surface_view, jlong snapshot_ptr)
{
	GtkWidget *view = GTK_WIDGET(_PTR(surface_view));
	SurfaceViewWidget *surface_view_widget = SURFACE_VIEW_WIDGET(gtk_widget_get_first_child(view));
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	static GType renderer_type = 0;
	if (!renderer_type) {
		// Use same renderer type as for onscreen rendering.
		GdkSurface *surface = gdk_surface_new_toplevel(gdk_display_get_default());
		GskRenderer *renderer = gsk_renderer_new_for_surface(surface);
		renderer_type = G_OBJECT_TYPE(renderer);
		gsk_renderer_unrealize(renderer);
		g_object_unref(renderer);
		gdk_surface_destroy(surface);
	}
	GskRenderer *renderer = g_object_new(renderer_type, NULL);
	gsk_renderer_realize(renderer, NULL, NULL);
	GskRenderNode *node = gtk_snapshot_free_to_node(snapshot);
	graphene_rect_t bounds = GRAPHENE_RECT_INIT(0, 0, gtk_widget_get_width(view), gtk_widget_get_height(view));
	GdkTexture *texture = gsk_renderer_render_texture(renderer, node, &bounds);
	gsk_render_node_unref(node);
	gsk_renderer_unrealize(renderer);
	g_object_unref(renderer);

	surface_view_widget_set_texture(surface_view_widget, texture, FALSE, TRUE);
}

/*
 * A SurfaceView's surface lies below the window on Android, which shows it through a
 * hole: a translucent surface is seen against black, an opaque one fills its area.
 * With setZOrderOnTop() it lies above the window and blends with what is under it.
 * The black background lets GTK place a translucent surface below the window too
 * (graphics offload); see GtkGraphicsOffload:black-background.
 */
static void surface_view_update_format(GtkWidget *graphics_offload)
{
	SurfaceViewWidget *surface_view_widget = SURFACE_VIEW_WIDGET(gtk_widget_get_first_child(graphics_offload));
	gboolean translucent = GPOINTER_TO_INT(g_object_get_data(G_OBJECT(graphics_offload), "atl-translucent"));
	surface_view_widget->opaque = !translucent;
#if GTK_CHECK_VERSION(4, 16, 0)
	gboolean on_top = GPOINTER_TO_INT(g_object_get_data(G_OBJECT(graphics_offload), "atl-on-top"));
	gtk_graphics_offload_set_black_background(GTK_GRAPHICS_OFFLOAD(graphics_offload), translucent && !on_top);
#endif
}

JNIEXPORT void JNICALL Java_android_view_SurfaceView_native_1setFixedSize(JNIEnv *env, jclass class, jlong widget, jint width, jint height)
{
	SurfaceViewWidget *surface_view_widget = SURFACE_VIEW_WIDGET(gtk_widget_get_first_child(GTK_WIDGET(_PTR(widget))));
	surface_view_widget->fixed_width = width;
	surface_view_widget->fixed_height = height;
}

JNIEXPORT void JNICALL Java_android_view_SurfaceView_native_1setTranslucent(JNIEnv *env, jclass class, jlong widget, jboolean translucent)
{
	g_object_set_data(G_OBJECT(_PTR(widget)), "atl-translucent", GINT_TO_POINTER(translucent));
	surface_view_update_format(GTK_WIDGET(_PTR(widget)));
}

JNIEXPORT void JNICALL Java_android_view_SurfaceView_native_1setZOrderOnTop(JNIEnv *env, jclass class, jlong widget, jboolean on_top)
{
	g_object_set_data(G_OBJECT(_PTR(widget)), "atl-on-top", GINT_TO_POINTER(on_top));
	surface_view_update_format(GTK_WIDGET(_PTR(widget)));
}

// --- TextureView: the same widget, with TextureView's callbacks

static gboolean texture_view_on_resize_delayed(struct jni_callback_data *d)
{
	JNIEnv *env;
	jobject view = callback_data_view(&env, d);
	if (!view)
		return G_SOURCE_REMOVE;

	J__TextureView__surfaceChanged(env, view, d->resize_width, d->resize_height);
	callback_done(env, view);

	return G_SOURCE_REMOVE;
}

static void texture_view_on_resize(GtkWidget *self, gint width, gint height, struct jni_callback_data *d)
{
	/* apps take their viewport from the size the listener gets */
	surface_view_widget_get_buffer_size(SURFACE_VIEW_WIDGET(self), &width, &height);
	d->resize_width = width;
	d->resize_height = height;

	g_idle_add_full(G_PRIORITY_HIGH_IDLE + 20, G_SOURCE_FUNC(texture_view_on_resize_delayed), callback_data_ref(d), callback_data_unref);
}

/* a new frame: Compose draws the widget into its own layer, which only a Java invalidation redraws */
static void texture_view_on_texture(SurfaceViewWidget *surface_view_widget, gpointer data)
{
	struct jni_callback_data *d = data;
	JNIEnv *env;
	jobject view = callback_data_view(&env, d);
	if (!view)
		return;

	J__TextureView__frameUpdated(env, view);
	callback_done(env, view);
}

static void texture_view_on_unrealize(GtkWidget *self, struct jni_callback_data *d)
{
	JNIEnv *env;
	jobject view = callback_data_view(&env, d);
	if (!view)
		return;

	/* not delayed: the app must stop rendering before the widget is gone */
	J__TextureView__surfaceDestroyed(env, view);
	callback_done(env, view);
}

JNIEXPORT jlong JNICALL Java_android_view_TextureView_native_1constructor(JNIEnv *env, jobject this, jobject context, jobject attrs)
{
	GtkWidget *wrapper = g_object_ref(wrapper_widget_new());
	GtkWidget *dummy = surface_view_widget_new();
	gtk_widget_set_name(dummy, "dummy widget for TextureView");
	GtkWidget *graphics_offload = gtk_graphics_offload_new(dummy);
	wrapper_widget_set_child(WRAPPER_WIDGET(wrapper), graphics_offload);
	wrapper_widget_set_jobject(WRAPPER_WIDGET(wrapper), env, this);

	struct jni_callback_data *callback_data = callback_data_new(env, this, dummy);

	g_signal_connect(dummy, "resize", G_CALLBACK(texture_view_on_resize), callback_data);
	g_signal_connect(dummy, "unrealize", G_CALLBACK(texture_view_on_unrealize), callback_data);
	SURFACE_VIEW_WIDGET(dummy)->never_blocks = TRUE;
	SURFACE_VIEW_WIDGET(dummy)->texture_callback = texture_view_on_texture;
	SURFACE_VIEW_WIDGET(dummy)->texture_callback_data = callback_data;

	return _INTPTR(graphics_offload);
}

JNIEXPORT void JNICALL Java_android_view_TextureView_native_1setMaxPixels(JNIEnv *env, jclass class, jlong widget, jint max_pixels)
{
	SURFACE_VIEW_WIDGET(gtk_widget_get_first_child(GTK_WIDGET(_PTR(widget))))->max_pixels = max_pixels;
}

JNIEXPORT void JNICALL Java_android_view_TextureView_native_1setOpaque(JNIEnv *env, jclass class, jlong widget, jboolean opaque)
{
	SurfaceViewWidget *surface_view_widget = SURFACE_VIEW_WIDGET(gtk_widget_get_first_child(GTK_WIDGET(_PTR(widget))));
	/* the next frame's texture is made with or without alpha */
	surface_view_widget->opaque = opaque;
}

/*
 * The frame the view shows, as ARGB colors (Bitmap.setPixels), scaled to width x height.
 * Read from the texture, not from the screen, so it does not matter whether GTK drew
 * the frame or handed it to the compositor (graphics offload). The buffer behind the
 * texture is not given back to the app while the widget holds it, so the app cannot
 * render into it meanwhile. Returns FALSE when there is no frame.
 */
gboolean surface_view_widget_copy_pixels(SurfaceViewWidget *surface_view_widget, int src_x, int src_y, int src_width, int src_height, guint32 *out, int width, int height)
{
	GdkTexture *texture = surface_view_widget->texture;
	if (!texture || width <= 0 || height <= 0)
		return FALSE;
	int texture_width = gdk_texture_get_width(texture);
	int texture_height = gdk_texture_get_height(texture);
	if (src_width <= 0 || src_height <= 0) {
		src_x = src_y = 0;
		src_width = texture_width;
		src_height = texture_height;
	}
	if (src_x < 0 || src_y < 0 || src_x + src_width > texture_width || src_y + src_height > texture_height)
		return FALSE;
	GdkTextureDownloader *downloader = gdk_texture_downloader_new(texture);
	/* 32 bit ARGB in host order, unpremultiplied, as Android's color ints on little endian */
	gdk_texture_downloader_set_format(downloader, GDK_MEMORY_B8G8R8A8);
	gsize stride;
	GBytes *bytes = gdk_texture_downloader_download_bytes(downloader, &stride);
	gdk_texture_downloader_free(downloader);
	const guint8 *data = g_bytes_get_data(bytes, NULL);
	for (int y = 0; y < height; y++) {
		int texture_y = src_y + (int)((y + 0.5) * src_height / height);
		if (surface_view_widget->needs_flip)
			texture_y = texture_height - 1 - texture_y;
		const guint32 *row = (const guint32 *)(data + texture_y * stride);
		for (int x = 0; x < width; x++) {
			guint32 color = row[src_x + (int)((x + 0.5) * src_width / width)];
			if (surface_view_widget->opaque)
				color |= 0xff000000;
			out[y * width + x] = color;
		}
	}
	g_bytes_unref(bytes);
	return TRUE;
}

JNIEXPORT jboolean JNICALL Java_android_view_TextureView_native_1getPixels(JNIEnv *env, jclass class, jlong widget, jintArray pixels, jint width, jint height)
{
	SurfaceViewWidget *surface_view_widget = SURFACE_VIEW_WIDGET(gtk_widget_get_first_child(GTK_WIDGET(_PTR(widget))));
	jint *out = (*env)->GetIntArrayElements(env, pixels, NULL);
	gboolean ret = surface_view_widget_copy_pixels(surface_view_widget, 0, 0, 0, 0, (guint32 *)out, width, height);
	(*env)->ReleaseIntArrayElements(env, pixels, out, ret ? 0 : JNI_ABORT);
	return ret;
}

/* Android's 3x3 matrix (row-major, column vectors) as graphene's 4x4 (row vectors); NULL: none */
JNIEXPORT void JNICALL Java_android_view_TextureView_native_1setTransform(JNIEnv *env, jclass class, jlong widget, jfloatArray values)
{
	SurfaceViewWidget *surface_view_widget = SURFACE_VIEW_WIDGET(gtk_widget_get_first_child(GTK_WIDGET(_PTR(widget))));
	if (!values) {
		surface_view_widget->has_transform = FALSE;
	} else {
		jfloat m[9];
		(*env)->GetFloatArrayRegion(env, values, 0, 9, m);
		graphene_matrix_init_from_float(&surface_view_widget->transform, (float[16]){
		    m[0], m[3], 0, m[6],
		    m[1], m[4], 0, m[7],
		    0, 0, 1, 0,
		    m[2], m[5], 0, m[8],
		});
		surface_view_widget->has_transform = TRUE;
	}
	atl_widget_queue_draw(GTK_WIDGET(surface_view_widget));
}

/* PixelCopy of a SurfaceView, a TextureView's Surface or a Surface of either: their widget */
JNIEXPORT jboolean JNICALL Java_android_view_PixelCopy_native_1copySurface(JNIEnv *env, jclass class, jlong widget, jint left, jint top, jint right, jint bottom, jintArray pixels, jint width, jint height)
{
	GtkWidget *child = gtk_widget_get_first_child(GTK_WIDGET(_PTR(widget)));
	if (!child || !SURFACE_VIEW_IS_WIDGET(child))
		return JNI_FALSE;
	jint *out = (*env)->GetIntArrayElements(env, pixels, NULL);
	gboolean ret = surface_view_widget_copy_pixels(SURFACE_VIEW_WIDGET(child), left, top, right - left, bottom - top, (guint32 *)out, width, height);
	(*env)->ReleaseIntArrayElements(env, pixels, out, ret ? 0 : JNI_ABORT);
	return ret;
}

/*
 * PixelCopy of a window (a GtkWindow, or a dialog's layer): GTK renders the widget again
 * at the app's density; the rectangle is in app pixels. A surface in it that GTK handed to
 * the compositor (graphics offload) is rendered from its texture as well.
 */
JNIEXPORT jboolean JNICALL Java_android_view_PixelCopy_native_1copyWindow(JNIEnv *env, jclass class, jlong window, jint left, jint top, jint right, jint bottom, jintArray pixels, jint width, jint height)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(window));
	GtkNative *native = gtk_widget_get_native(widget);
	GskRenderer *renderer = native ? gtk_native_get_renderer(native) : NULL;
	int widget_width = gtk_widget_get_width(widget);
	int widget_height = gtk_widget_get_height(widget);
	if (!renderer || widget_width <= 0 || widget_height <= 0 || width <= 0 || height <= 0)
		return JNI_FALSE;
	double scale = atl_display_scale();
	int full_width = (int)(widget_width * scale + 0.5);
	int full_height = (int)(widget_height * scale + 0.5);
	if (right <= left || bottom <= top) {
		left = top = 0;
		right = full_width;
		bottom = full_height;
	}
	if (left < 0 || top < 0 || right > full_width || bottom > full_height)
		return JNI_FALSE;

	GdkPaintable *paintable = gtk_widget_paintable_new(widget);
	GtkSnapshot *snapshot = gtk_snapshot_new();
	/* the rectangle, scaled to the destination */
	gtk_snapshot_scale(snapshot, (float)width / (right - left), (float)height / (bottom - top));
	gtk_snapshot_translate(snapshot, &GRAPHENE_POINT_INIT(-left, -top));
	gtk_snapshot_scale(snapshot, scale, scale);
	gdk_paintable_snapshot(paintable, snapshot, widget_width, widget_height);
	g_object_unref(paintable);
	GskRenderNode *node = gtk_snapshot_free_to_node(snapshot);
	if (!node)
		return JNI_FALSE;
	GdkTexture *texture = gsk_renderer_render_texture(renderer, node, &GRAPHENE_RECT_INIT(0, 0, width, height));
	gsk_render_node_unref(node);

	GdkTextureDownloader *downloader = gdk_texture_downloader_new(texture);
	gdk_texture_downloader_set_format(downloader, GDK_MEMORY_B8G8R8A8);
	gsize stride;
	GBytes *bytes = gdk_texture_downloader_download_bytes(downloader, &stride);
	gdk_texture_downloader_free(downloader);
	const guint8 *data = g_bytes_get_data(bytes, NULL);
	int texture_width = MIN(width, gdk_texture_get_width(texture));
	int texture_height = MIN(height, gdk_texture_get_height(texture));
	jint *out = (*env)->GetIntArrayElements(env, pixels, NULL);
	for (int y = 0; y < texture_height; y++)
		memcpy(out + y * width, data + y * stride, texture_width * 4);
	(*env)->ReleaseIntArrayElements(env, pixels, out, 0);
	g_bytes_unref(bytes);
	g_object_unref(texture);
	return JNI_TRUE;
}
