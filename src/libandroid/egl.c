#include <gdk/wayland/gdkwayland.h>
#include <gdk/x11/gdkx.h>
#include <gtk/gtk.h>

#include <wayland-egl.h>

#include <EGL/egl.h>
#include <EGL/eglext.h>

#include <GL/gl.h>
#include <GLES2/gl2.h>

// FIXME: put the header in a common place
#include "../api-impl-jni/defines.h"
#include "../api-impl-jni/widgets/android_view_SurfaceView.h"

#include "native_window.h"

extern GtkWindow *window; // TODO: how do we get rid of this? the app won't pass anything useful to eglGetDisplay

static GHashTable *egl_surface_hashtable;

/* NULL for a surface that is not one of ours (a pbuffer), also before the first window surface exists */
static struct ANativeWindow *native_window_of_surface(EGLSurface surface)
{
	return egl_surface_hashtable ? g_hash_table_lookup(egl_surface_hashtable, surface) : NULL;
}

// temporary for debugging
static void PrintConfigAttributes(EGLDisplay display, EGLConfig config)
{
	EGLint value;
	printf("-------------------------------------------------------------------------------\n");
	eglGetConfigAttrib(display, config, EGL_CONFIG_ID, &value);
	printf("EGL_CONFIG_ID %d\n", value);

	eglGetConfigAttrib(display, config, EGL_BUFFER_SIZE, &value);
	printf("EGL_BUFFER_SIZE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_RED_SIZE, &value);
	printf("EGL_RED_SIZE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_GREEN_SIZE, &value);
	printf("EGL_GREEN_SIZE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_BLUE_SIZE, &value);
	printf("EGL_BLUE_SIZE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_ALPHA_SIZE, &value);
	printf("EGL_ALPHA_SIZE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_DEPTH_SIZE, &value);
	printf("EGL_DEPTH_SIZE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_STENCIL_SIZE, &value);
	printf("EGL_STENCIL_SIZE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_SAMPLE_BUFFERS, &value);
	printf("EGL_SAMPLE_BUFFERS %d\n", value);
	eglGetConfigAttrib(display, config, EGL_SAMPLES, &value);
	printf("EGL_SAMPLES %d\n", value);

	eglGetConfigAttrib(display, config, EGL_CONFIG_CAVEAT, &value);
	switch (value) {
		case EGL_NONE:
			printf("EGL_CONFIG_CAVEAT EGL_NONE\n");
			break;
		case EGL_SLOW_CONFIG:
			printf("EGL_CONFIG_CAVEAT EGL_SLOW_CONFIG\n");
			break;
	}

	eglGetConfigAttrib(display, config, EGL_MAX_PBUFFER_WIDTH, &value);
	printf("EGL_MAX_PBUFFER_WIDTH %d\n", value);
	eglGetConfigAttrib(display, config, EGL_MAX_PBUFFER_HEIGHT, &value);
	printf("EGL_MAX_PBUFFER_HEIGHT %d\n", value);
	eglGetConfigAttrib(display, config, EGL_MAX_PBUFFER_PIXELS, &value);
	printf("EGL_MAX_PBUFFER_PIXELS %d\n", value);
	eglGetConfigAttrib(display, config, EGL_NATIVE_RENDERABLE, &value);
	printf("EGL_NATIVE_RENDERABLE %s \n", (value ? "true" : "false"));
	eglGetConfigAttrib(display, config, EGL_NATIVE_VISUAL_ID, &value);
	printf("EGL_NATIVE_VISUAL_ID %d\n", value);
	eglGetConfigAttrib(display, config, EGL_NATIVE_VISUAL_TYPE, &value);
	printf("EGL_NATIVE_VISUAL_TYPE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_RENDERABLE_TYPE, &value);
	printf("EGL_RENDERABLE_TYPE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_SURFACE_TYPE, &value);
	printf("EGL_SURFACE_TYPE %d\n", value);
	eglGetConfigAttrib(display, config, EGL_TRANSPARENT_TYPE, &value);
	printf("EGL_TRANSPARENT_TYPE %d\n", value);
	printf("-------------------------------------------------------------------------------\n");
}

// this is an extension that only android implements, we can hopefully get away with just stubbing it
EGLBoolean bionic_eglPresentationTimeANDROID(EGLDisplay dpy, EGLSurface surface, EGLnsecsANDROID time)
{
	return EGL_TRUE;
}

void (*bionic_eglGetProcAddress(char const *procname))(void)
{
	if (__unlikely__(!strcmp(procname, "eglPresentationTimeANDROID")))
		return (void (*)(void))bionic_eglPresentationTimeANDROID;

	return eglGetProcAddress(procname);
}

EGLDisplay bionic_eglGetDisplay(EGLNativeDisplayType native_display)
{
	/*
	 * On android, at least SDL passes 0 (EGL_DISPLAY_DEFAULT) to eglGetDisplay and uses the resulting display.
	 * We obviously want to make the app use the correct display, which may happen to be a different one
	 * than the "default" display (especially on Wayland)
	 */
	GdkDisplay *display = gtk_root_get_display(GTK_ROOT(window));

	if (GDK_IS_WAYLAND_DISPLAY(display)) {
		struct wl_display *wl_display = gdk_wayland_display_get_wl_display(display);
		return eglGetPlatformDisplay(EGL_PLATFORM_WAYLAND_KHR, wl_display, NULL);
	} else if (GDK_IS_X11_DISPLAY(display)) {
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
		Display *x11_display = gdk_x11_display_get_xdisplay(display);
#pragma GCC diagnostic pop
		return eglGetPlatformDisplay(EGL_PLATFORM_X11_KHR, x11_display, NULL);
	} else {
		return NULL;
	}
}

EGLBoolean bionic_eglChooseConfig(EGLDisplay display, EGLint *attrib_list, EGLConfig *configs, EGLint config_size, EGLint *num_config)
{
	GdkDisplay *gdk_display = gtk_root_get_display(GTK_ROOT(window));

	if (GDK_IS_X11_DISPLAY(gdk_display)) {
		/* X11 supports pbuffers just fine */
		return eglChooseConfig(display, attrib_list, configs, config_size, num_config);
	} else {
		bool has_pbuffer_bit = false;
		int attrib_list_size = 0;
		for (EGLint *attr = attrib_list; *attr != EGL_NONE; attr += 2) {
			if (*attr == EGL_SURFACE_TYPE && (*(attr + 1) & EGL_PBUFFER_BIT) && *(attr + 1) != EGL_DONT_CARE) {
				has_pbuffer_bit = true;
			}
			attrib_list_size += 2;
		}
		attrib_list_size += 1; // for EGL_NONE
		if (has_pbuffer_bit) {
			/* copy the list in case it's mapped read-only */
			EGLint *new_attrib_list = malloc(sizeof(EGLint) * attrib_list_size);
			memcpy(new_attrib_list, attrib_list, sizeof(EGLint) * attrib_list_size);
			for (EGLint *attr = new_attrib_list; *attr != EGL_NONE; attr += 2) {
				if (*attr == EGL_SURFACE_TYPE && *(attr + 1) != EGL_DONT_CARE) {
					*(attr + 1) &= ~EGL_PBUFFER_BIT;
					*(attr + 1) |= EGL_WINDOW_BIT;
				}
			}
			EGLBoolean ret = eglChooseConfig(display, new_attrib_list, configs, config_size, num_config);
			free(new_attrib_list);
			return ret;
		} else {
			return eglChooseConfig(display, attrib_list, configs, config_size, num_config);
		}
	}
}

EGLSurface bionic_eglCreatePbufferSurface(EGLDisplay display, EGLConfig config, EGLint const *attrib_list)
{
	GdkDisplay *gdk_display = gtk_root_get_display(GTK_ROOT(window));

	if (GDK_IS_X11_DISPLAY(gdk_display)) {
		/* X11 supports pbuffers just fine */
		return eglCreatePbufferSurface(display, config, attrib_list);
	} else {
		struct wl_compositor *wl_compositor = gdk_wayland_display_get_wl_compositor(gdk_display);
		struct wl_surface *wayland_surface = wl_compositor_create_surface(wl_compositor);
		EGLint width = 0;
		EGLint height = 0;
		EGLint *new_attrib_list = NULL;
		if (attrib_list) {
			size_t attrib_list_len = 0;
			for (EGLint *attr = (EGLint *)attrib_list; *attr != EGL_NONE; attr++)
				attrib_list_len++;
			new_attrib_list = malloc((attrib_list_len + 1) * sizeof(EGLint));
			EGLint *new_attr_pos = new_attrib_list;
			for (EGLint *attr = (EGLint *)attrib_list; *attr != EGL_NONE; attr += 2) {
				if (*attr == EGL_WIDTH) {
					width = *(attr + 1);
				} else if (*attr == EGL_HEIGHT) {
					height = *(attr + 1);
				} else {
					*new_attr_pos = *attr;
					*(new_attr_pos + 1) = *(attr + 1);
					new_attr_pos += 2;
				}
			}
			*new_attr_pos = EGL_NONE;
		}
		struct wl_egl_window *egl_window = wl_egl_window_create(wayland_surface, width, height);
		EGLSurface surface = eglCreateWindowSurface(display, config, (EGLNativeWindowType)egl_window, new_attrib_list);
		free(new_attrib_list);
		return surface;
	}
}

/* a TextureView has one more buffer than a SurfaceView, see bionic_eglSwapBuffers */
#define NUM_BUFFERS 4

struct _ATLSurface {
	GObject parent;
	SurfaceViewWidget *surface_view_widget;
	int32_t framebuffer_format;
	int32_t renderbuffer_format;
	unsigned int renderbuffer_attachment;
	uint32_t renderbuffer;
	int renderbuffer_width;
	int renderbuffer_height;
	struct atl_surface_buffer {
		struct _ATLSurface *surface;
		EGLImage egl_image;
		GdkGLTextureBuilder *texture_builder;
		uint32_t gl_texture;
		uint32_t gl_framebuffer;
		int width;
		int height;
	} buffers[NUM_BUFFERS + 1]; // the last one is never shown, see acquire_back_buffer
	struct atl_surface_buffer *back_buffer;
	struct atl_surface_buffer *front_buffer;
	GAsyncQueue *vsync;
	GAsyncQueue *unused_buffers;
	gboolean destroyed;
	gboolean blocks;
};
G_DECLARE_FINAL_TYPE(ATLSurface, atl_surface, ATL, SURFACE, GObject);
G_DEFINE_TYPE(ATLSurface, atl_surface, G_TYPE_OBJECT)

/*
 * The textures GTK draws are created and deleted in this one context, on the
 * main thread. GDK's contexts share their objects, so the renderer sees them.
 */
static GdkGLContext *import_context(GtkWidget *widget)
{
	static GdkGLContext *context = NULL;
	if (!context)
		context = gdk_display_create_gl_context(gtk_widget_get_display(widget), NULL);
	return context;
}

struct atl_surface_gtk_side {
	SurfaceViewWidget *surface_view_widget;
	GdkGLTextureBuilder *texture_builders[NUM_BUFFERS];
};

/* from the main loop: not while GTK renders, and not on the app's thread, whose context must stay current */
static gboolean atl_surface_free_gtk_side(gpointer data)
{
	struct atl_surface_gtk_side *gtk_side = data;
	GdkGLContext *context = import_context(GTK_WIDGET(gtk_side->surface_view_widget));
	gdk_gl_context_make_current(context);
	for (int i = 0; i < NUM_BUFFERS; i++) {
		if (gtk_side->texture_builders[i]) {
			GLuint texture_id = gdk_gl_texture_builder_get_id(gtk_side->texture_builders[i]);
			glDeleteTextures(1, &texture_id);
			g_object_unref(gtk_side->texture_builders[i]);
		}
	}
	gdk_gl_context_clear_current();
	g_object_unref(gtk_side->surface_view_widget);
	g_free(gtk_side);
	return G_SOURCE_REMOVE;
}

static void atl_surface_dispose(GObject *object)
{
	ATLSurface *atl_surface = ATL_SURFACE(object);
	if (atl_surface->surface_view_widget) {
		struct atl_surface_gtk_side *gtk_side = g_new0(struct atl_surface_gtk_side, 1);
		gtk_side->surface_view_widget = g_steal_pointer(&atl_surface->surface_view_widget);
		for (int i = 0; i < NUM_BUFFERS; i++)
			gtk_side->texture_builders[i] = g_steal_pointer(&atl_surface->buffers[i].texture_builder);
		g_idle_add(atl_surface_free_gtk_side, gtk_side);
	}
	g_clear_pointer(&atl_surface->unused_buffers, g_async_queue_unref);
	g_clear_pointer(&atl_surface->vsync, g_async_queue_unref);
	G_OBJECT_CLASS(atl_surface_parent_class)->dispose(object);
}
static void atl_surface_class_init(ATLSurfaceClass *class)
{
	G_OBJECT_CLASS(class)->dispose = atl_surface_dispose;
}
static void atl_surface_init(ATLSurface *self) {}

/*
 * Android exports eglCreateImageKHR (with EGLAttrib) as a direct libEGL.so symbol,
 * while Mesa exports the core EGL 1.5 function eglCreateImage as its linkable entry
 * point instead. The wrappers bridge this ABI naming difference.
 */
EGLImage bionic_eglCreateImageKHR(EGLDisplay dpy, EGLContext ctx, EGLenum target, EGLClientBuffer buffer, const EGLAttrib *attrib_list)
{
	return eglCreateImage(dpy, ctx, target, buffer, attrib_list);
}

EGLBoolean bionic_eglDestroyImageKHR(EGLDisplay dpy, EGLImage image)
{
	return eglDestroyImage(dpy, image);
}

EGLSurface bionic_eglCreateWindowSurface(EGLDisplay display, EGLConfig config, struct ANativeWindow *native_window, EGLint const *attrib_list)
{
	// better than crashing (TODO: check if apps try to use the NULL value anyway)
	if (!native_window)
		return NULL;

	if (!egl_surface_hashtable)
		egl_surface_hashtable = g_hash_table_new(NULL, NULL);

	ANativeWindow_acquire(native_window);

	PrintConfigAttributes(display, config);
	EGLSurface surface;
	if (getenv("ATL_DIRECT_EGL")) {
		surface = eglCreateWindowSurface(display, config, native_window->egl_window, attrib_list);
	} else {
		ATLSurface *atl_surface = g_object_new(atl_surface_get_type(), NULL);
		atl_surface->surface_view_widget = SURFACE_VIEW_WIDGET(g_object_ref(native_window->surface_view_widget));
		EGLint alpha_size = 0;
		EGLint depth_size = 0;
		EGLint stencil_size = 0;
		eglGetConfigAttrib(display, config, EGL_ALPHA_SIZE, &alpha_size);
		eglGetConfigAttrib(display, config, EGL_DEPTH_SIZE, &depth_size);
		eglGetConfigAttrib(display, config, EGL_STENCIL_SIZE, &stencil_size);
		if (alpha_size > 0) {
			atl_surface->framebuffer_format = GL_RGBA;
		} else {
			atl_surface->framebuffer_format = GL_RGB;
		}
		if (depth_size > 0 && stencil_size > 0) {
			atl_surface->renderbuffer_format = GL_DEPTH24_STENCIL8;
			atl_surface->renderbuffer_attachment = GL_DEPTH_STENCIL_ATTACHMENT;
		} else if (depth_size > 0) {
			atl_surface->renderbuffer_format = GL_DEPTH_COMPONENT16;
			atl_surface->renderbuffer_attachment = GL_DEPTH_ATTACHMENT;
		} else if (stencil_size > 0) {
			atl_surface->renderbuffer_format = GL_STENCIL_INDEX8;
			atl_surface->renderbuffer_attachment = GL_STENCIL_ATTACHMENT;
		}
		atl_surface->blocks = !atl_surface->surface_view_widget->texture_callback;
		surface = atl_surface;
	}

	printf("EGL::: native_window->egl_window: %p\n", native_window->egl_window);
	printf("EGL::: eglGetError: %d\n", eglGetError());

	printf("EGL::: ret: %p\n", surface);

	g_hash_table_insert(egl_surface_hashtable, surface, native_window);

	if (!surface)
		ANativeWindow_release(native_window);

	return surface;
}

/* which ATL surface each context draws to and reads from (offscreen path) */
static GHashTable *draw_surface_hashtable = NULL;
static GHashTable *read_surface_hashtable = NULL;

static gboolean surface_equal(gpointer key, gpointer value, gpointer surface)
{
	return value == surface;
}

/* a context made current on another surface no longer belongs to its ATL surface */
static void forget_context(EGLContext context)
{
	if (draw_surface_hashtable)
		g_hash_table_remove(draw_surface_hashtable, context);
	if (read_surface_hashtable)
		g_hash_table_remove(read_surface_hashtable, context);
}

EGLBoolean bionic_eglDestroySurface(EGLDisplay display, EGLSurface surface)
{
	struct ANativeWindow *native_window = native_window_of_surface(surface);

	if (!native_window)
		return eglDestroySurface(display, surface);

	EGLBoolean ret = EGL_TRUE;
	if (getenv("ATL_DIRECT_EGL")) {
		ret = eglDestroySurface(display, surface);
	} else {
		ATLSurface *atl_surface = surface;
		atl_surface->destroyed = TRUE;
		for (int i = 0; i < NUM_BUFFERS + 1; i++) {
			if (atl_surface->buffers[i].egl_image)
				eglDestroyImage(display, atl_surface->buffers[i].egl_image);
			atl_surface->buffers[i].egl_image = 0;
			if (atl_surface->buffers[i].gl_framebuffer)
				glDeleteFramebuffers(1, &atl_surface->buffers[i].gl_framebuffer);
			if (atl_surface->buffers[i].gl_texture)
				glDeleteTextures(1, &atl_surface->buffers[i].gl_texture);
		}
		g_object_unref(atl_surface);
	}
	if (ret) {
		g_hash_table_remove(egl_surface_hashtable, surface);
		if (draw_surface_hashtable)
			g_hash_table_foreach_remove(draw_surface_hashtable, surface_equal, surface);
		if (read_surface_hashtable)
			g_hash_table_foreach_remove(read_surface_hashtable, surface_equal, surface);
		ANativeWindow_release(native_window);
	}

	return ret;
}


/*
 * (Re)creates the buffer's texture at the given size. The SurfaceView can be
 * resized after the EGL surface was created, and Android apps then render at
 * the size eglQuerySurface reports. Needs the app's context to be current.
 */
static void atl_surface_buffer_alloc(ATLSurface *atl_surface, struct atl_surface_buffer *buffer, int width, int height)
{
	GLint previous_texture;
	glGetIntegerv(GL_TEXTURE_BINDING_2D, &previous_texture);
	if (atl_surface->renderbuffer && (atl_surface->renderbuffer_width != width || atl_surface->renderbuffer_height != height)) {
		GLint previous_renderbuffer;
		glGetIntegerv(GL_RENDERBUFFER_BINDING, &previous_renderbuffer);
		glBindRenderbuffer(GL_RENDERBUFFER, atl_surface->renderbuffer);
		glRenderbufferStorage(GL_RENDERBUFFER, atl_surface->renderbuffer_format, width, height);
		glBindRenderbuffer(GL_RENDERBUFFER, previous_renderbuffer);
		atl_surface->renderbuffer_width = width;
		atl_surface->renderbuffer_height = height;
	}
	/* a texture GTK still shows keeps its storage through the EGLImage it was imported from */
	if (buffer->egl_image)
		eglDestroyImage(eglGetCurrentDisplay(), buffer->egl_image);
	if (buffer->gl_texture)
		glDeleteTextures(1, &buffer->gl_texture);
	glGenTextures(1, &buffer->gl_texture);
	glBindTexture(GL_TEXTURE_2D, buffer->gl_texture);
	glTexImage2D(GL_TEXTURE_2D, 0, atl_surface->framebuffer_format, width, height, 0, atl_surface->framebuffer_format, GL_UNSIGNED_BYTE, NULL);
	buffer->egl_image = eglCreateImage(eglGetCurrentDisplay(), eglGetCurrentContext(), EGL_GL_TEXTURE_2D,
	                                   (EGLClientBuffer)(uintptr_t)buffer->gl_texture, NULL);
	if (!buffer->gl_framebuffer)
		glGenFramebuffers(1, &buffer->gl_framebuffer);
	glBindFramebuffer(GL_FRAMEBUFFER, buffer->gl_framebuffer);
	glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, buffer->gl_texture, 0);
	if (atl_surface->renderbuffer)
		glFramebufferRenderbuffer(GL_FRAMEBUFFER, atl_surface->renderbuffer_attachment, GL_RENDERBUFFER, atl_surface->renderbuffer);
	glBindTexture(GL_TEXTURE_2D, previous_texture);
	buffer->width = width;
	buffer->height = height;
}

/*
 * Takes a free buffer as the back buffer and binds its framebuffer (timeout
 * in µs). GTK gives a buffer back when it has drawn a newer one, which it
 * does not do for a widget that is not drawn (hidden, covered) or while the
 * main thread is busy. When none got free in time the app renders into a
 * buffer that is never shown: the frame is dropped. Waiting longer would
 * stop every view that renders on the same thread.
 */
static void acquire_back_buffer(ATLSurface *atl_surface, struct ANativeWindow *native_window, gint64 timeout)
{
	struct atl_surface_buffer *buffer;
	if (timeout > 0)
		buffer = g_async_queue_timeout_pop(atl_surface->unused_buffers, timeout);
	else
		buffer = g_async_queue_try_pop(atl_surface->unused_buffers);
	if (!buffer)
		buffer = &atl_surface->buffers[NUM_BUFFERS];
	atl_surface->back_buffer = buffer;
	if (buffer->width != native_window->width || buffer->height != native_window->height)
		atl_surface_buffer_alloc(atl_surface, buffer, native_window->width, native_window->height);
	else
		glBindFramebuffer(GL_FRAMEBUFFER, buffer->gl_framebuffer);
}

EGLBoolean bionic_eglMakeCurrent(EGLDisplay display, EGLSurface draw, EGLSurface read, EGLContext context)
{
	if (getenv("ATL_DIRECT_EGL"))
		return eglMakeCurrent(display, draw, read, context);
	struct ANativeWindow *native_window = native_window_of_surface(draw);
	if (!native_window) {
		EGLBoolean ret = eglMakeCurrent(display, draw, read, context);
		if (ret)
			forget_context(context);
		return ret;
	}
	if (!draw_surface_hashtable)
		draw_surface_hashtable = g_hash_table_new(NULL, NULL);
	g_hash_table_insert(draw_surface_hashtable, context, draw);
	if (!read_surface_hashtable)
		read_surface_hashtable = g_hash_table_new(NULL, NULL);
	g_hash_table_insert(read_surface_hashtable, context, read);
	EGLBoolean ret = eglMakeCurrent(display, NULL, NULL, context);
	ATLSurface *atl_surface = draw;
	if (!atl_surface->unused_buffers) {
		atl_surface->vsync = g_async_queue_new();
		g_async_queue_push(atl_surface->vsync, GINT_TO_POINTER(1));
		atl_surface->unused_buffers = g_async_queue_new();
		if (atl_surface->renderbuffer_format)
			glGenRenderbuffers(1, &atl_surface->renderbuffer);
		for (int i = 0; i < (atl_surface->blocks ? NUM_BUFFERS - 1 : NUM_BUFFERS); i++) {
			atl_surface->buffers[i].surface = atl_surface;
			g_async_queue_push(atl_surface->unused_buffers, &atl_surface->buffers[i]);
		}
	}
	if (!atl_surface->back_buffer)
		acquire_back_buffer(atl_surface, native_window, 100000); // 100ms
	else
		glBindFramebuffer(GL_FRAMEBUFFER, atl_surface->back_buffer->gl_framebuffer);
	return ret;
}

/* runs on main thread */
static void destroy_texture(void *data)
{
	struct atl_surface_buffer *buffer = data;
	/* to the front: the buffer used last is used next, and one that is not needed is never allocated */
	g_async_queue_push_front(buffer->surface->unused_buffers, buffer);
	g_object_unref(buffer->surface);
}

static void frame_callback(SurfaceViewWidget *surface_view_widget)
{
	g_async_queue_push(surface_view_widget->frame_callback_data, GINT_TO_POINTER(1));
}

/*
 * An app draws its TextureViews one after the other, so their frames arrive a few
 * milliseconds apart. Asking GTK to draw each one as it arrives gave every view its own
 * GTK frame (and pass through Java, see queue_texture). So the views of a pass are
 * collected, and they are drawn at most every 15 ms: the Choreographer does not make
 * an app render more often.
 */
static GPtrArray *redraw_widgets;
static guint redraw_source;
static gint64 last_redraw_batch;

static gboolean redraw_batch(gpointer data)
{
	GPtrArray *widgets = g_steal_pointer(&redraw_widgets);
	redraw_source = 0;
	last_redraw_batch = g_get_monotonic_time();
	for (guint i = 0; i < widgets->len; i++)
		surface_view_widget_redraw(widgets->pdata[i]);
	g_ptr_array_unref(widgets);
	return G_SOURCE_REMOVE;
}

/* main thread */
static void redraw_later(SurfaceViewWidget *surface_view_widget)
{
	if (!redraw_widgets)
		redraw_widgets = g_ptr_array_new_with_free_func(g_object_unref);
	if (!g_ptr_array_find(redraw_widgets, surface_view_widget, NULL))
		g_ptr_array_add(redraw_widgets, g_object_ref(surface_view_widget));
	if (!redraw_source) {
		gint64 now = g_get_monotonic_time();
		gint64 delay = MAX(5000, last_redraw_batch + 15000 - now);
		redraw_source = g_timeout_add_full(G_PRIORITY_HIGH_IDLE + 10, (delay + 999) / 1000, redraw_batch, NULL, NULL);
	}
}


/* DEBUG (never merge): swap statistics every 5 s */
static gint dbg_swaps, dbg_spare, dbg_shown, dbg_skipped;
static gint64 dbg_wait_max, dbg_wait_sum, dbg_start, dbg_last_show, dbg_gap_max;
static void dbg_tick(void)
{
	gint64 now = g_get_monotonic_time();
	if (!dbg_start)
		dbg_start = now;
	if (now - dbg_start >= 5000000) {
		fprintf(stderr, "DBGSWAP %.1f s: swaps %d spare %d shown %d skipped %d gap_max %.1f ms fence_wait max %.2f ms sum %.1f ms\n",
		        (now - dbg_start) / 1e6, dbg_swaps, dbg_spare, dbg_shown, dbg_skipped, dbg_gap_max / 1e3, dbg_wait_max / 1e3, dbg_wait_sum / 1e3);
		g_atomic_int_set(&dbg_swaps, 0);
		g_atomic_int_set(&dbg_spare, 0);
		dbg_shown = dbg_skipped = 0;
		dbg_wait_max = dbg_wait_sum = dbg_gap_max = 0;
		dbg_start = now;
	}
}
static gboolean queue_texture(gpointer data)
{
	static PFNGLEGLIMAGETARGETTEXTURE2DOESPROC glEGLImageTargetTexture2DOES = NULL;
	struct atl_surface_buffer *buffer = data;
	ATLSurface *atl_surface = buffer->surface;
	if (atl_surface->destroyed) {
		g_object_unref(atl_surface);
		return G_SOURCE_REMOVE;
	}
	if (buffer != atl_surface->front_buffer) {
		/* the app has swapped again since: this frame is not shown */
		dbg_skipped++;
		dbg_tick();
		destroy_texture(buffer);
		return G_SOURCE_REMOVE;
	}
	GdkGLContext *gtk_gl_context = import_context(GTK_WIDGET(atl_surface->surface_view_widget));
	if (buffer->texture_builder && (gdk_gl_texture_builder_get_width(buffer->texture_builder) != buffer->width ||
	                                gdk_gl_texture_builder_get_height(buffer->texture_builder) != buffer->height)) {
		/* the buffer was reallocated at a new size */
		GLuint texture_id = gdk_gl_texture_builder_get_id(buffer->texture_builder);
		gdk_gl_context_make_current(gtk_gl_context);
		glDeleteTextures(1, &texture_id);
		gdk_gl_context_clear_current();
		g_clear_object(&buffer->texture_builder);
	}
	if (!buffer->texture_builder) {
		GLuint texture_id;
		gdk_gl_context_make_current(gtk_gl_context);
		glGenTextures(1, &texture_id);
		glBindTexture(GL_TEXTURE_2D, texture_id);
		if (!glEGLImageTargetTexture2DOES)
			glEGLImageTargetTexture2DOES = (PFNGLEGLIMAGETARGETTEXTURE2DOESPROC)eglGetProcAddress("glEGLImageTargetTexture2DOES");
		glEGLImageTargetTexture2DOES(GL_TEXTURE_2D, buffer->egl_image);
		glBindTexture(GL_TEXTURE_2D, 0);
		eglDestroyImage(eglGetCurrentDisplay(), buffer->egl_image);
		buffer->egl_image = NULL;
		buffer->texture_builder = gdk_gl_texture_builder_new();
		gdk_gl_texture_builder_set_context(buffer->texture_builder, gtk_gl_context);
		gdk_gl_texture_builder_set_id(buffer->texture_builder, texture_id);
		gdk_gl_texture_builder_set_format(buffer->texture_builder, GDK_MEMORY_R8G8B8A8_PREMULTIPLIED);
		gdk_gl_texture_builder_set_width(buffer->texture_builder, buffer->width);
		gdk_gl_texture_builder_set_height(buffer->texture_builder, buffer->height);
		gdk_gl_context_clear_current();
	}
	SurfaceViewWidget *surface_view_widget = atl_surface->surface_view_widget;
	/*
	 * GTK has not drawn the previous frame: the widget is hidden or covered, or the
	 * main thread is behind. The redraw asked for with that frame is still due and will
	 * show this one, so do not ask again for every frame (in Compose that is a pass
	 * through Java), only often enough to recover should that redraw have been lost.
	 */
	gint64 now = g_get_monotonic_time();
	gboolean redraw = !surface_view_widget->frame_callback || now - surface_view_widget->last_redraw > 250000; // 250ms
	if (redraw)
		surface_view_widget->last_redraw = now;
	surface_view_widget->frame_callback_data = atl_surface->vsync;
	surface_view_widget->frame_callback = frame_callback;
	surface_view_widget_set_texture(surface_view_widget, gdk_gl_texture_builder_build(buffer->texture_builder, destroy_texture, buffer), TRUE, redraw && atl_surface->blocks);
	if (redraw && !atl_surface->blocks)
		redraw_later(surface_view_widget);
	{
		gint64 t = g_get_monotonic_time();
		if (dbg_last_show && t - dbg_last_show > dbg_gap_max)
			dbg_gap_max = t - dbg_last_show;
		dbg_last_show = t;
		dbg_shown++;
		dbg_tick();
	}
	// atl_surface reference will be dropped in destroy_texture
	return G_SOURCE_REMOVE;
}

EGLBoolean bionic_eglSwapBuffers(EGLDisplay display, EGLSurface surface)
{
	if (getenv("ATL_DIRECT_EGL"))
		return eglSwapBuffers(display, surface);
	struct ANativeWindow *native_window = native_window_of_surface(surface);
	if (!native_window) {
		return eglSwapBuffers(display, surface);
	}
	ATLSurface *atl_surface = surface;
	/*
	 * The producer of a TextureView never blocks on Android: the buffer queue of a
	 * SurfaceTexture is in the app's own process, so a frame the consumer did not take
	 * in time is replaced. Apps count on that. Rive renders all its views in one thread;
	 * waiting for a view that GTK does not draw (hidden, covered) or has not drawn yet
	 * left Duolingo's home screen with three frames per second for each of them.
	 * A SurfaceView still waits: that paces an app that renders in a loop.
	 *
	 * GTK gives a buffer back when it has drawn the frame after it. Without waiting,
	 * that is often just after the app needs it for the frame after next (shown, queued
	 * and being drawn are three), and every other frame would be dropped: hence the
	 * fourth buffer of a TextureView.
	 */
	gboolean blocks = atl_surface->blocks;

	glFlush();
	g_atomic_int_inc(&dbg_swaps);
	if (atl_surface->back_buffer == &atl_surface->buffers[NUM_BUFFERS]) {
		g_atomic_int_inc(&dbg_spare);
		/* a dropped frame: continue with a buffer GTK gave back meanwhile, if any */
		acquire_back_buffer(atl_surface, native_window, 0);
		return EGL_TRUE;
	}
	if (atl_surface->back_buffer) {
		if (blocks)
			g_async_queue_timeout_pop(atl_surface->vsync, 50000); // 50ms
		else
			g_async_queue_try_pop(atl_surface->vsync);
		atl_surface->front_buffer = atl_surface->back_buffer;
		atl_surface->back_buffer = NULL;
		g_object_ref(atl_surface);
		g_idle_add_full(G_PRIORITY_HIGH_IDLE + 20, queue_texture, atl_surface->front_buffer, NULL);
	}
	acquire_back_buffer(atl_surface, native_window, blocks ? 100000 : 0); // 100ms

	return EGL_TRUE;
}

EGLBoolean bionic_eglQuerySurface(EGLDisplay display, EGLSurface surface, EGLint attribute, EGLint *value)
{
	if (getenv("ATL_DIRECT_EGL"))
		return eglQuerySurface(display, surface, attribute, value);
	struct ANativeWindow *native_window = native_window_of_surface(surface);
	if (!native_window)
		return eglQuerySurface(display, surface, attribute, value);
	if (attribute == EGL_WIDTH) {
		*value = native_window->width;
	} else if (attribute == EGL_HEIGHT) {
		*value = native_window->height;
	} else {
		printf("bionic_eglQuerySurface(%p, %p, %d, %p): attribute not implemented\n", display, surface, attribute, value);
		return eglQuerySurface(display, surface, attribute, value);
	}
	return EGL_TRUE;
}

EGLSurface bionic_eglGetCurrentSurface(EGLint readdraw)
{
	if (getenv("ATL_DIRECT_EGL"))
		return eglGetCurrentSurface(readdraw);
	EGLContext current_context = eglGetCurrentContext();
	GHashTable *table = readdraw == EGL_READ ? read_surface_hashtable : draw_surface_hashtable;
	EGLSurface surface = table ? g_hash_table_lookup(table, current_context) : NULL;
	/* contexts current on a real surface (e.g. a pbuffer) never went through our tables */
	return surface ? surface : eglGetCurrentSurface(readdraw);
}

void bionic_glBindFramebuffer(GLenum target, GLuint framebuffer)
{
	if (getenv("ATL_DIRECT_EGL") || framebuffer != 0)
		return glBindFramebuffer(target, framebuffer);
	ATLSurface *atl_surface = draw_surface_hashtable ? g_hash_table_lookup(draw_surface_hashtable, eglGetCurrentContext()) : NULL;
	if (!atl_surface)
		return glBindFramebuffer(target, 0);
	if (!atl_surface->back_buffer) {
		acquire_back_buffer(atl_surface, native_window_of_surface(atl_surface), 100000);
		return;
	}
	return glBindFramebuffer(target, atl_surface->back_buffer->gl_framebuffer);
}
