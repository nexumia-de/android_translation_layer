#include <gdk/wayland/gdkwayland.h>
#include <gdk/x11/gdkx.h>
#include <gtk/gtk.h>

#include <glib-unix.h>
#include <unistd.h>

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
/* a view GTK draws gets more when GTK holds all of them, see acquire_back_buffer */
#define MAX_BUFFERS 6
#define MAX_PLANES 4

/* DRM fourcc codes (drm_fourcc.h) of the formats a GL_RGBA buffer is exported as, and their opaque forms */
#define ATL_FOURCC(a, b, c, d) ((uint32_t)(a) | ((uint32_t)(b) << 8) | ((uint32_t)(c) << 16) | ((uint32_t)(d) << 24))
#define ATL_FORMAT_ABGR8888 ATL_FOURCC('A', 'B', '2', '4')
#define ATL_FORMAT_XBGR8888 ATL_FOURCC('X', 'B', '2', '4')
#define ATL_FORMAT_ARGB8888 ATL_FOURCC('A', 'R', '2', '4')
#define ATL_FORMAT_XRGB8888 ATL_FOURCC('X', 'R', '2', '4')

/*
 * A buffer is a GL texture the app renders into through a framebuffer. It is
 * exported once per allocation as a dmabuf and shown through one GdkTexture
 * that lives as long as the allocation (see buffer_texture). GTK keeps its
 * GPU image of a texture per texture object, so a new object per frame meant
 * a new import per frame and a cache entry to collect, and a GdkTexture that
 * is not a dmabuf or GL texture cannot be handed to the compositor.
 */
struct atl_surface_buffer {
	struct _ATLSurface *surface;
	EGLImage egl_image;
	uint32_t gl_texture;
	uint32_t gl_framebuffer;
	int width;
	int height;
	/* counts the allocations of this buffer; a texture made for an older one is dropped */
	guint allocation;
	/* the dmabuf of the current allocation, exported on the app's thread; n_planes 0: not exportable */
	struct {
		uint32_t fourcc;
		uint64_t modifier;
		int n_planes;
		int fds[MAX_PLANES];
		EGLint strides[MAX_PLANES];
		EGLint offsets[MAX_PLANES];
	} dmabuf;
	/* signalled when the GPU has finished the frame the app swapped (app's thread creates, main thread
	 * waits): a sync file the main loop polls, or without EGL_ANDROID_native_fence_sync an EGL fence */
	int rendered_fd;
	EGLSync rendered;
	/* main thread only */
	GdkTexture *texture;
	guint texture_allocation;
	gboolean texture_opaque;
	gboolean in_gtk;
};

struct _ATLSurface {
	GObject parent;
	SurfaceViewWidget *surface_view_widget;
	EGLDisplay egl_display;
	int32_t framebuffer_format;
	int32_t renderbuffer_format;
	unsigned int renderbuffer_attachment;
	uint32_t renderbuffer;
	int renderbuffer_width;
	int renderbuffer_height;
	struct atl_surface_buffer buffers[MAX_BUFFERS + 1]; // the last one is never shown, see acquire_back_buffer
	/* how many of the others are in use (app's thread) */
	int n_buffers;
	struct atl_surface_buffer *back_buffer;
	struct atl_surface_buffer *front_buffer;
	GAsyncQueue *vsync;
	GAsyncQueue *unused_buffers;
	gboolean destroyed;
	gboolean blocks;
	/* GTK could not make a texture of an exported buffer: use GL textures (main thread) */
	gboolean no_dmabuf;
	/* DEBUG */
	int dbg_swaps, dbg_dropped, dbg_notfront, dbg_shown, dbg_redraws, dbg_fencewait;
	gint64 dbg_last;
	/* when a redraw was last asked for because a frame had no buffer (app's thread, monotonic time) */
	gint64 last_starved_redraw;
};
G_DECLARE_FINAL_TYPE(ATLSurface, atl_surface, ATL, SURFACE, GObject);
G_DEFINE_TYPE(ATLSurface, atl_surface, G_TYPE_OBJECT)

/*
 * Without a dmabuf (buffer_gl_texture), the textures GTK draws are created and
 * deleted in this one context, on the main thread. GDK's contexts share their
 * objects, so the renderer sees them.
 */
static GdkGLContext *import_context(GtkWidget *widget)
{
	static GdkGLContext *context = NULL;
	if (!context && widget)
		context = gdk_display_create_gl_context(gtk_widget_get_display(widget), NULL);
	return context;
}

static void buffer_texture_toggled(gpointer data, GObject *texture, gboolean is_last_ref);

struct atl_surface_gtk_side {
	SurfaceViewWidget *surface_view_widget;
	GdkTexture *textures[MAX_BUFFERS];
	gpointer buffers[MAX_BUFFERS]; /* the data of the toggle references; not used otherwise */
};

/*
 * From the main loop: dispose can run on the app's thread (eglDestroySurface), and the
 * textures' GPU images belong to GTK's renderer on the main thread.
 */
static gboolean atl_surface_free_gtk_side(gpointer data)
{
	struct atl_surface_gtk_side *gtk_side = data;
	for (int i = 0; i < MAX_BUFFERS; i++) {
		if (gtk_side->textures[i])
			g_object_remove_toggle_ref(G_OBJECT(gtk_side->textures[i]), buffer_texture_toggled, gtk_side->buffers[i]);
	}
	g_object_unref(gtk_side->surface_view_widget);
	g_free(gtk_side);
	return G_SOURCE_REMOVE;
}

/*
 * Every buffer GTK holds keeps a reference to its surface, so this runs when GTK holds
 * none of them: the textures have no other reference than this surface's.
 */
static void atl_surface_dispose(GObject *object)
{
	ATLSurface *atl_surface = ATL_SURFACE(object);
	if (atl_surface->surface_view_widget) {
		struct atl_surface_gtk_side *gtk_side = g_new0(struct atl_surface_gtk_side, 1);
		gtk_side->surface_view_widget = g_steal_pointer(&atl_surface->surface_view_widget);
		for (int i = 0; i < MAX_BUFFERS; i++) {
			gtk_side->textures[i] = g_steal_pointer(&atl_surface->buffers[i].texture);
			gtk_side->buffers[i] = &atl_surface->buffers[i];
		}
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
		atl_surface->egl_display = display;
		for (int i = 0; i < MAX_BUFFERS + 1; i++) {
			for (int j = 0; j < MAX_PLANES; j++)
				atl_surface->buffers[i].dmabuf.fds[j] = -1;
			atl_surface->buffers[i].rendered_fd = -1;
		}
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

static void buffer_close_dmabuf(struct atl_surface_buffer *buffer)
{
	for (int i = 0; i < MAX_PLANES; i++) {
		if (buffer->dmabuf.fds[i] >= 0)
			close(buffer->dmabuf.fds[i]);
		buffer->dmabuf.fds[i] = -1;
	}
	buffer->dmabuf.n_planes = 0;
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
		for (int i = 0; i < MAX_BUFFERS + 1; i++) {
			/* a texture GTK still shows keeps the memory through its own copies of the dmabuf's fds */
			buffer_close_dmabuf(&atl_surface->buffers[i]);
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
 * Exports the buffer's EGLImage as a dmabuf (EGL_MESA_image_dma_buf_export), on the
 * app's thread, where the image's display is. Without the extension, or if the
 * export fails, n_planes stays 0 and the main thread imports the EGLImage into a
 * GL texture instead.
 */
static void buffer_export_dmabuf(struct atl_surface_buffer *buffer)
{
	static PFNEGLEXPORTDMABUFIMAGEQUERYMESAPROC export_query = NULL;
	static PFNEGLEXPORTDMABUFIMAGEMESAPROC export = NULL;
	static gboolean looked_up = FALSE;
	if (!looked_up) {
		export_query = (PFNEGLEXPORTDMABUFIMAGEQUERYMESAPROC)eglGetProcAddress("eglExportDMABUFImageQueryMESA");
		export = (PFNEGLEXPORTDMABUFIMAGEMESAPROC)eglGetProcAddress("eglExportDMABUFImageMESA");
		looked_up = TRUE;
	}
	if (!export_query || !export || !buffer->egl_image)
		return;
	EGLDisplay display = eglGetCurrentDisplay();
	int fourcc = 0;
	int n_planes = 0;
	EGLuint64KHR modifier = 0;
	if (!export_query(display, buffer->egl_image, &fourcc, &n_planes, &modifier) || n_planes < 1 || n_planes > MAX_PLANES)
		return;
	int fds[MAX_PLANES] = {-1, -1, -1, -1};
	if (!export(display, buffer->egl_image, fds, buffer->dmabuf.strides, buffer->dmabuf.offsets)) {
		for (int i = 0; i < MAX_PLANES; i++) {
			if (fds[i] >= 0)
				close(fds[i]);
		}
		return;
	}
	/* planes in one buffer object can come with one fd: each plane gets its own */
	for (int i = 0; i < n_planes; i++) {
		gboolean shared = fds[i] < 0;
		for (int j = 0; j < i; j++)
			shared |= fds[i] == fds[j];
		buffer->dmabuf.fds[i] = shared ? dup(fds[0]) : fds[i];
	}
	buffer->dmabuf.fourcc = fourcc;
	buffer->dmabuf.modifier = modifier;
	buffer->dmabuf.n_planes = n_planes;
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
	/* the buffer is free, so GTK does not show it: its texture, made for this allocation, is dropped
	 * by the main thread before it is shown again (buffer_texture) */
	buffer_close_dmabuf(buffer);
	if (buffer->egl_image)
		eglDestroyImage(eglGetCurrentDisplay(), buffer->egl_image);
	if (buffer->gl_texture)
		glDeleteTextures(1, &buffer->gl_texture);
	glGenTextures(1, &buffer->gl_texture);
	glBindTexture(GL_TEXTURE_2D, buffer->gl_texture);
	glTexImage2D(GL_TEXTURE_2D, 0, atl_surface->framebuffer_format, width, height, 0, atl_surface->framebuffer_format, GL_UNSIGNED_BYTE, NULL);
	buffer->egl_image = eglCreateImage(eglGetCurrentDisplay(), eglGetCurrentContext(), EGL_GL_TEXTURE_2D,
	                                   (EGLClientBuffer)(uintptr_t)buffer->gl_texture, NULL);
	buffer->allocation++;
	if (buffer != &atl_surface->buffers[MAX_BUFFERS])
		buffer_export_dmabuf(buffer);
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
 * main thread is busy, and a texture stays held by recorded nodes (a view's
 * recording that was not drawn again) until they are replaced. When none got
 * free in time the app renders into a buffer that is never shown: the frame
 * is dropped. Waiting longer would stop every view that renders on the same
 * thread.
 *
 * A dropped frame of a view GTK draws can be the last one of an animation:
 * the app renders nothing after it, and the view kept a picture from the
 * middle (Duolingo's chess board and its pieces, the coach). Such a view gets
 * another buffer instead, up to MAX_BUFFERS (a buffer is allocated when it
 * is first used), and with all of them held the app waits a frame of GTK's
 * for one, as an Android producer waits in dequeueBuffer. A view that is not
 * drawn still drops frames without waiting: its buffers come back only when
 * it is drawn, and Rive renders hidden views on.
 */
static gboolean surface_is_drawn(ATLSurface *atl_surface)
{
	SurfaceViewWidget *widget = atl_surface->surface_view_widget;
	if (!widget)
		return FALSE;
	/* written on the main thread; a stale value only changes which of the two is done */
	gint64 last_snapshot = widget->last_snapshot;
	/* drawn lately, or GTK drew the last frame it got: a view that was still for a while
	 * (GTK draws it from its cache) and has a new frame now, a piece put on the board */
	return last_snapshot && (g_get_monotonic_time() - last_snapshot < 500000 || last_snapshot >= widget->last_texture); // 500ms
}

static void acquire_back_buffer(ATLSurface *atl_surface, struct ANativeWindow *native_window, gint64 timeout)
{
	struct atl_surface_buffer *buffer;
	if (timeout > 0)
		buffer = g_async_queue_timeout_pop(atl_surface->unused_buffers, timeout);
	else
		buffer = g_async_queue_try_pop(atl_surface->unused_buffers);
	if (!buffer && atl_surface->n_buffers > 0 && surface_is_drawn(atl_surface)) {
		if (atl_surface->n_buffers < MAX_BUFFERS) {
			buffer = &atl_surface->buffers[atl_surface->n_buffers++];
			buffer->surface = atl_surface;
		} else {
			/* GTK is behind: it gives one back with its next frame */
			buffer = g_async_queue_timeout_pop(atl_surface->unused_buffers, 33000); // 33ms
		}
	}
	if (!buffer)
		buffer = &atl_surface->buffers[MAX_BUFFERS];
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
		atl_surface->n_buffers = atl_surface->blocks ? NUM_BUFFERS - 1 : NUM_BUFFERS;
		for (int i = 0; i < atl_surface->n_buffers; i++) {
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

/* main thread: GTK has given the buffer back, or it was never shown */
static void release_buffer(struct atl_surface_buffer *buffer)
{
	/* to the front: the buffer used last is used next, and one that is not needed is never allocated */
	g_async_queue_push_front(buffer->surface->unused_buffers, buffer);
	g_object_unref(buffer->surface);
}

/*
 * The surface holds the only reference to a buffer's texture while the buffer is
 * free, and it is a toggle reference: when the last other one is dropped, GTK no
 * longer uses the texture anywhere (the widget, a render node, a frame the GPU still
 * reads, a buffer attached to the compositor for an offloaded subsurface), which is
 * what the destroy callback of a texture made per frame told before.
 */
static void buffer_texture_toggled(gpointer data, GObject *texture, gboolean is_last_ref)
{
	struct atl_surface_buffer *buffer = data;
	if (is_last_ref && buffer->in_gtk) {
		buffer->in_gtk = FALSE;
		release_buffer(buffer);
	}
}

static void dmabuf_texture_free(gpointer data)
{
	int *fds = data;
	for (int i = 0; i < MAX_PLANES; i++) {
		if (fds[i] >= 0)
			close(fds[i]);
	}
	g_free(fds);
}

static GdkTexture *buffer_dmabuf_texture(struct atl_surface_buffer *buffer, gboolean opaque, GdkDisplay *display)
{
	if (!buffer->dmabuf.n_planes)
		return NULL;
	uint32_t fourcc = buffer->dmabuf.fourcc;
	/* the same memory, alpha ignored */
	if (opaque && fourcc == ATL_FORMAT_ABGR8888)
		fourcc = ATL_FORMAT_XBGR8888;
	else if (opaque && fourcc == ATL_FORMAT_ARGB8888)
		fourcc = ATL_FORMAT_XRGB8888;
	GdkDmabufTextureBuilder *builder = gdk_dmabuf_texture_builder_new();
	gdk_dmabuf_texture_builder_set_display(builder, display);
	gdk_dmabuf_texture_builder_set_width(builder, buffer->width);
	gdk_dmabuf_texture_builder_set_height(builder, buffer->height);
	gdk_dmabuf_texture_builder_set_fourcc(builder, fourcc);
	gdk_dmabuf_texture_builder_set_modifier(builder, buffer->dmabuf.modifier);
	gdk_dmabuf_texture_builder_set_premultiplied(builder, TRUE);
	gdk_dmabuf_texture_builder_set_n_planes(builder, buffer->dmabuf.n_planes);
	int *fds = g_new(int, MAX_PLANES);
	for (int i = 0; i < MAX_PLANES; i++) {
		fds[i] = i < buffer->dmabuf.n_planes ? dup(buffer->dmabuf.fds[i]) : -1;
		if (i < buffer->dmabuf.n_planes) {
			gdk_dmabuf_texture_builder_set_fd(builder, i, fds[i]);
			gdk_dmabuf_texture_builder_set_stride(builder, i, buffer->dmabuf.strides[i]);
			gdk_dmabuf_texture_builder_set_offset(builder, i, buffer->dmabuf.offsets[i]);
		}
	}
	GError *error = NULL;
	GdkTexture *texture = gdk_dmabuf_texture_builder_build(builder, dmabuf_texture_free, fds, &error);
	g_object_unref(builder);
	if (!texture) {
		static gboolean warned = FALSE;
		if (!warned)
			fprintf(stderr, "ATL: SurfaceView buffers go to GTK as GL textures: %s\n", error->message);
		warned = TRUE;
		g_error_free(error);
		dmabuf_texture_free(fds);
		/* the next allocations will not do better */
		buffer->surface->no_dmabuf = TRUE;
	}
	return texture;
}

/* destroy callback of a GL texture: deletes the texture in the context it was made in */
static void gl_texture_free(gpointer data)
{
	GLuint texture_id = GPOINTER_TO_UINT(data);
	gdk_gl_context_make_current(import_context(NULL));
	glDeleteTextures(1, &texture_id);
	gdk_gl_context_clear_current();
}

/* without a dmabuf: the EGLImage imported into a GL texture in GDK's contexts */
static GdkTexture *buffer_gl_texture(struct atl_surface_buffer *buffer, gboolean opaque, GtkWidget *widget)
{
	static PFNGLEGLIMAGETARGETTEXTURE2DOESPROC glEGLImageTargetTexture2DOES = NULL;
	GdkGLContext *context = import_context(widget);
	GLuint texture_id;
	gdk_gl_context_make_current(context);
	glGenTextures(1, &texture_id);
	glBindTexture(GL_TEXTURE_2D, texture_id);
	if (!glEGLImageTargetTexture2DOES)
		glEGLImageTargetTexture2DOES = (PFNGLEGLIMAGETARGETTEXTURE2DOESPROC)eglGetProcAddress("glEGLImageTargetTexture2DOES");
	glEGLImageTargetTexture2DOES(GL_TEXTURE_2D, buffer->egl_image);
	glBindTexture(GL_TEXTURE_2D, 0);
	gdk_gl_context_clear_current();
	GdkGLTextureBuilder *builder = gdk_gl_texture_builder_new();
	gdk_gl_texture_builder_set_context(builder, context);
	gdk_gl_texture_builder_set_id(builder, texture_id);
	gdk_gl_texture_builder_set_format(builder, opaque ? GDK_MEMORY_R8G8B8X8 : GDK_MEMORY_R8G8B8A8_PREMULTIPLIED);
	gdk_gl_texture_builder_set_width(builder, buffer->width);
	gdk_gl_texture_builder_set_height(builder, buffer->height);
	GdkTexture *texture = gdk_gl_texture_builder_build(builder, gl_texture_free, GUINT_TO_POINTER(texture_id));
	g_object_unref(builder);
	return texture;
}

/*
 * Main thread. The texture of the buffer's current allocation, made the first time
 * the allocation is shown and kept: GTK's renderer imports it once, and the
 * compositor can be given the dmabuf (graphics offload). GTK treats a texture as
 * immutable; that holds here in the sense that matters: GTK never reads the buffer
 * while the app renders into it (the buffer is not free while GTK holds the texture),
 * and a new frame is always a different texture object than the one shown, so GTK
 * damages the widget as for a new texture.
 */
static GdkTexture *buffer_texture(struct atl_surface_buffer *buffer, SurfaceViewWidget *surface_view_widget)
{
	gboolean opaque = surface_view_widget->opaque;
	if (buffer->texture && (buffer->texture_allocation != buffer->allocation || buffer->texture_opaque != opaque)) {
		/* no one else holds it (the buffer was free), so this frees it */
		g_object_remove_toggle_ref(G_OBJECT(buffer->texture), buffer_texture_toggled, buffer);
		buffer->texture = NULL;
	}
	if (!buffer->texture) {
		GdkTexture *texture = NULL;
		if (!buffer->surface->no_dmabuf)
			texture = buffer_dmabuf_texture(buffer, opaque, gtk_widget_get_display(GTK_WIDGET(surface_view_widget)));
		if (!texture)
			texture = buffer_gl_texture(buffer, opaque, GTK_WIDGET(surface_view_widget));
		g_object_add_toggle_ref(G_OBJECT(texture), buffer_texture_toggled, buffer);
		g_object_unref(texture);
		buffer->texture = texture;
		buffer->texture_allocation = buffer->allocation;
		buffer->texture_opaque = opaque;
	}
	return buffer->texture;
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

static gboolean queue_texture(gpointer data);

static gboolean frame_rendered(int fd, GIOCondition condition, gpointer data)
{
	struct atl_surface_buffer *buffer = data;
	close(fd);
	buffer->rendered_fd = -1;
	return queue_texture(buffer);
}

static gboolean queue_texture(gpointer data)
{
	struct atl_surface_buffer *buffer = data;
	ATLSurface *atl_surface = buffer->surface;
	/*
	 * The app flushed its commands, they need not have run. GTK waits for the producer
	 * of a dmabuf only the first time it imports it, and the texture of a buffer is
	 * imported once (buffer_texture), so the frame is shown when the GPU is done with
	 * it: the main loop polls the frame's sync file meanwhile. Waiting on the main
	 * thread instead blocked it for a fifth of the time on Duolingo's home screen.
	 */
	if (buffer->rendered_fd >= 0) {
		atl_surface->dbg_fencewait++;
		g_unix_fd_add_full(G_PRIORITY_HIGH_IDLE + 20, buffer->rendered_fd, G_IO_IN, frame_rendered, buffer, NULL);
		return G_SOURCE_REMOVE;
	}
	if (buffer->rendered) {
		/* without sync files: the timeout only keeps a hung GPU from stopping the UI */
		eglClientWaitSync(atl_surface->egl_display, buffer->rendered, 0, 100000000); // 100ms
		eglDestroySync(atl_surface->egl_display, buffer->rendered);
		buffer->rendered = NULL;
	}
	if (atl_surface->destroyed) {
		g_object_unref(atl_surface);
		return G_SOURCE_REMOVE;
	}
	if (buffer != atl_surface->front_buffer) {
		/* the app has swapped again since: this frame is not shown */
		atl_surface->dbg_notfront++;
		release_buffer(buffer);
		return G_SOURCE_REMOVE;
	}
	SurfaceViewWidget *surface_view_widget = atl_surface->surface_view_widget;
	GdkTexture *texture = buffer_texture(buffer, surface_view_widget);
	/*
	 * GTK has not drawn the previous frame: the widget is hidden or covered, or the
	 * main thread is behind. The redraw asked for with that frame is still due and will
	 * show this one, so do not ask again for every frame (in Compose that is a pass
	 * through Java), only often enough to recover should that redraw have been lost.
	 */
	gint64 now = g_get_monotonic_time();
	gboolean redraw = !surface_view_widget->frame_callback || now - surface_view_widget->last_redraw > 250000; // 250ms
	atl_surface->dbg_shown++;
	if (redraw) {
		atl_surface->dbg_redraws++;
		surface_view_widget->last_redraw = now;
	}
	surface_view_widget->frame_callback_data = atl_surface->vsync;
	surface_view_widget->frame_callback = frame_callback;
	/* the reference to atl_surface taken with the swap is dropped in buffer_texture_toggled */
	buffer->in_gtk = TRUE;
	surface_view_widget_set_texture(surface_view_widget, g_object_ref(texture), TRUE, redraw && atl_surface->blocks);
	if (redraw && !atl_surface->blocks)
		redraw_later(surface_view_widget);
	return G_SOURCE_REMOVE;
}

/* app's thread: a fence after the frame's commands, then flush, so the commands run */
static void buffer_fence(struct atl_surface_buffer *buffer, EGLDisplay display)
{
	static PFNEGLDUPNATIVEFENCEFDANDROIDPROC dup_native_fence_fd = NULL;
	static int native_fences = -1;
	if (native_fences < 0) {
		const char *extensions = eglQueryString(display, EGL_EXTENSIONS);
		dup_native_fence_fd = (PFNEGLDUPNATIVEFENCEFDANDROIDPROC)eglGetProcAddress("eglDupNativeFenceFDANDROID");
		native_fences = extensions && strstr(extensions, "EGL_ANDROID_native_fence_sync") && dup_native_fence_fd;
	}
	if (native_fences) {
		EGLSync sync = eglCreateSync(display, EGL_SYNC_NATIVE_FENCE_ANDROID, NULL);
		/* the sync file exists once the commands are flushed */
		glFlush();
		if (sync != EGL_NO_SYNC) {
			buffer->rendered_fd = dup_native_fence_fd(display, sync);
			eglDestroySync(display, sync);
		}
	} else {
		buffer->rendered = eglCreateSync(display, EGL_SYNC_FENCE, NULL);
		glFlush();
	}
}

/*
 * Main thread. The app has no buffer for its frames: GTK holds them all. A buffer comes back
 * when GTK has drawn a newer frame, and a newer frame is only queued from a buffer, so when the
 * widget's last frames are still held by nodes that nothing draws again (a recording of a
 * view or of a Compose layer that was not invalidated, GTK's node of the last paint), the
 * view kept its last picture for good while the app went on rendering: Duolingo's chess
 * board stopped in the middle of an animation until a tap made something else redraw.
 * Drawing the widget again makes those nodes take the current frame and frees the others.
 */
static gboolean starved_redraw(gpointer data)
{
	ATLSurface *atl_surface = data;
	if (!atl_surface->destroyed && atl_surface->surface_view_widget)
		redraw_later(atl_surface->surface_view_widget);
	g_object_unref(atl_surface);
	return G_SOURCE_REMOVE;
}


/* DEBUG: the widget chain of a surface, main thread */
#include "../api-impl-jni/widgets/WrapperWidget.h"
static gboolean dbg_dump_chain(gpointer data)
{
	GtkWidget *w = data;
	GString *out = g_string_new("CHAIN");
	g_string_append_printf(out, " %p:", w);
	for (GtkWidget *x = w; x; x = gtk_widget_get_parent(x)) {
		const char *jname = "";
		char buf[160] = "";
		if (WRAPPER_IS_WIDGET(x) && WRAPPER_WIDGET(x)->jobj && WRAPPER_WIDGET(x)->jvm) {
			JNIEnv *env = NULL;
			(*WRAPPER_WIDGET(x)->jvm)->GetEnv(WRAPPER_WIDGET(x)->jvm, (void **)&env, JNI_VERSION_1_6);
			if (env) {
				jclass cls = (*env)->GetObjectClass(env, WRAPPER_WIDGET(x)->jobj);
				jclass ccls = (*env)->FindClass(env, "java/lang/Class");
				jmethodID gn = (*env)->GetMethodID(env, ccls, "getName", "()Ljava/lang/String;");
				jstring s = (*env)->CallObjectMethod(env, cls, gn);
				if (s) {
					const char *c = (*env)->GetStringUTFChars(env, s, NULL);
					snprintf(buf, sizeof(buf), "%s", c);
					(*env)->ReleaseStringUTFChars(env, s, c);
				}
				(*env)->ExceptionClear(env);
				jname = buf;
			}
		}
		g_string_append_printf(out, " <%s%s%s v%d cv%d m%d %dx%d op%.2f", G_OBJECT_TYPE_NAME(x), *jname ? "=" : "", jname,
		                       gtk_widget_get_visible(x), gtk_widget_get_child_visible(x), gtk_widget_get_mapped(x),
		                       gtk_widget_get_width(x), gtk_widget_get_height(x), gtk_widget_get_opacity(x));
		if (WRAPPER_IS_WIDGET(x)) {
			WrapperWidget *ww = WRAPPER_WIDGET(x);
			g_string_append_printf(out, " cd%d rec%d dirty%d a0%d nch%d", ww->have_custom_draw_method, ww->draw_recorded, ww->draw_dirty, ww->alpha_zero,
			                       ww->draw_children ? (int)ww->draw_children->len : -1);
		}
		g_string_append(out, ">");
	}
	fprintf(stderr, "%s\n", out->str);
	g_string_free(out, TRUE);
	g_object_unref(w);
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

	{
		static int dbg = -1;
		if (dbg < 0)
			dbg = getenv("DBG_FRAMES") != NULL;
		if (dbg) {
			atl_surface->dbg_swaps++;
			if (atl_surface->back_buffer == &atl_surface->buffers[MAX_BUFFERS])
				atl_surface->dbg_dropped++;
			gint64 now = g_get_monotonic_time();
			if (now - atl_surface->dbg_last > 2000000) {
				char held[256] = "";
				int pos = 0;
				for (int i = 0; i < atl_surface->n_buffers; i++) {
					struct atl_surface_buffer *b = &atl_surface->buffers[i];
					pos += snprintf(held + pos, sizeof(held) - pos, " %d:%s%s/%d", i, b->in_gtk ? "G" : "-", b == atl_surface->front_buffer ? "F" : b == atl_surface->back_buffer ? "B" : "", b->texture ? (int)G_OBJECT(b->texture)->ref_count : 0);
				}
				SurfaceViewWidget *w = atl_surface->surface_view_widget;
				fprintf(stderr, "FRAMES %p %dx%d swaps=%d dropped=%d notfront=%d fencewait=%d shown=%d redraws=%d snaps=%d cb=%d free=%d bufs:%s\n", atl_surface, native_window->width, native_window->height,
				        atl_surface->dbg_swaps, atl_surface->dbg_dropped, atl_surface->dbg_notfront, atl_surface->dbg_fencewait, atl_surface->dbg_shown, atl_surface->dbg_redraws, w ? w->dbg_snapshots : -1, w ? w->frame_callback != NULL : -1,
				        atl_surface->unused_buffers ? g_async_queue_length(atl_surface->unused_buffers) : -1, held);
				atl_surface->dbg_swaps = atl_surface->dbg_dropped = atl_surface->dbg_notfront = atl_surface->dbg_fencewait = atl_surface->dbg_shown = atl_surface->dbg_redraws = 0;
				if (w && w->dbg_snapshots == 0 && getenv("DBG_CHAIN"))
					g_idle_add(dbg_dump_chain, g_object_ref(w));
				if (w)
					w->dbg_snapshots = 0;
				atl_surface->dbg_last = now;
			}
		}
	}

	if (atl_surface->back_buffer && atl_surface->back_buffer != &atl_surface->buffers[MAX_BUFFERS])
		buffer_fence(atl_surface->back_buffer, display); // flushes
	else
		glFlush();
	if (atl_surface->back_buffer == &atl_surface->buffers[MAX_BUFFERS]) {
		/* a dropped frame: continue with a buffer GTK gave back meanwhile, if any */
		acquire_back_buffer(atl_surface, native_window, 0);
		gint64 now = g_get_monotonic_time();
		if (atl_surface->back_buffer == &atl_surface->buffers[MAX_BUFFERS] && now - atl_surface->last_starved_redraw > 100000) { // 100ms
			atl_surface->last_starved_redraw = now;
			g_idle_add_full(G_PRIORITY_HIGH_IDLE + 20, starved_redraw, g_object_ref(atl_surface), NULL);
		}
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
