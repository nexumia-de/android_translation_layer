#include <stdio.h>
#include <string.h>
#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"
#include "gdk/gdk.h"
#include "glib.h"

#include "../generated_headers/android_graphics_Bitmap.h"
#include "off_screen_renderer.h"

JNIEXPORT jlong JNICALL Java_android_graphics_Bitmap_native_1create_1snapshot(JNIEnv *env, jclass class, jlong texture_ptr)
{
	GtkSnapshot *snapshot = gtk_snapshot_new();
	if (texture_ptr) {
		GdkTexture *texture = GDK_TEXTURE(_PTR(texture_ptr));
		gtk_snapshot_append_texture(snapshot, texture, &GRAPHENE_RECT_INIT(0, 0, gdk_texture_get_width(texture), gdk_texture_get_height(texture)));
		g_object_unref(texture);
	}
	return _INTPTR(snapshot);
}

extern GThread *main_thread_id;

#define SMALL_BITMAP_PIXELS (512 * 512)

/*
 * The GPU renderer for drawing nodes into textures on the main thread (large bitmaps, the content
 * of a RuntimeShader effect): one renderer, realised once for the default display and kept. GTK
 * keeps one GPU device per display, so it shares the device of the windows' renderers: the texture
 * it returns is already on the device that draws the window (no download, no upload), and no second
 * Vulkan device is created. The first dmabuf texture of a display makes GTK set up that display's
 * GL context; WebKit, GStreamer and SurfaceView use the same one. NULL if GTK has no renderer for
 * the display.
 */
GskRenderer *atl_off_screen_renderer(void)
{
	static GskRenderer *renderer;
	static gboolean tried;
	if (tried)
		return renderer;
	GdkDisplay *display = gdk_display_get_default();
	if (!display)
		return NULL;
	tried = TRUE;
	/* the renderer type GTK picks for a window on this display (GSK_RENDERER, Vulkan, GL, cairo) */
	GdkSurface *surface = gdk_surface_new_toplevel(display);
	GskRenderer *for_surface = gsk_renderer_new_for_surface(surface);
	GType type = for_surface ? G_OBJECT_TYPE(for_surface) : G_TYPE_INVALID;
	if (for_surface) {
		gsk_renderer_unrealize(for_surface);
		g_object_unref(for_surface);
	}
	gdk_surface_destroy(surface);
	if (type == G_TYPE_INVALID)
		return NULL;
	renderer = g_object_new(type, NULL);
	if (!gsk_renderer_realize_for_display(renderer, display, NULL))
		g_clear_object(&renderer);
	if (renderer)
		fprintf(stderr, "ATL: off-screen drawing uses %s on the default display\n", G_OBJECT_TYPE_NAME(renderer));
	return renderer;
}

JNIEXPORT jlong JNICALL Java_android_graphics_Bitmap_native_1create_1texture(JNIEnv *env, jclass class, jlong snapshot_ptr, jint width, jint height, jint stride, jint format)
{
	GtkSnapshot *snapshot = _PTR(snapshot_ptr);
	GskRenderNode *node = snapshot ? gtk_snapshot_free_to_node(snapshot) : NULL;
	GdkTexture *texture = NULL;
	if (node) {
		graphene_rect_t bounds = GRAPHENE_RECT_INIT(0, 0, width, height);
		GskRenderer *renderer = NULL;
		/*
		 * GTK may only be used from the main thread, so other threads draw with
		 * the cairo renderer. Small bitmaps take the cairo renderer on the main
		 * thread too: it is about as fast for them, and an app that only has
		 * small bitmaps does not need the GL context GTK sets up for the first
		 * dmabuf texture of a display (12 MB of GPU memory).
		 */
		if (g_thread_self() == main_thread_id && width * height > SMALL_BITMAP_PIXELS)
			renderer = atl_off_screen_renderer();
		if (renderer) {
			texture = gsk_renderer_render_texture(renderer, node, &bounds);
		} else {
			renderer = gsk_cairo_renderer_new();
			gsk_renderer_realize(renderer, NULL, NULL);
			texture = gsk_renderer_render_texture(renderer, node, &bounds);
			gsk_renderer_unrealize(renderer);
			g_object_unref(renderer);
		}
		gsk_render_node_unref(node);
	} else {
		if (format == -1) {
			format = GDK_MEMORY_R8G8B8A8;
			stride = width * 4;
		}
		GBytes *bytes = g_bytes_new_take(g_malloc0(height * stride), height * stride);
		texture = gdk_memory_texture_new(width, height, format, bytes, stride);
		g_bytes_unref(bytes);
	}

	return _INTPTR(texture);
}

JNIEXPORT jint JNICALL Java_android_graphics_Bitmap_native_1get_1width(JNIEnv *env, jclass class, jlong texture_ptr)
{
	return gdk_texture_get_width(GDK_TEXTURE(_PTR(texture_ptr)));
}

JNIEXPORT jint JNICALL Java_android_graphics_Bitmap_native_1get_1height(JNIEnv *env, jclass class, jlong texture_ptr)
{
	return gdk_texture_get_height(GDK_TEXTURE(_PTR(texture_ptr)));
}

JNIEXPORT jlong JNICALL Java_android_graphics_Bitmap_native_1erase_1color(JNIEnv *env, jclass class, jint color, jint width, jint height)
{
	GdkRGBA rgba = {
		.red = ((color >> 16) & 0xFF) / 255.f,
		.green = ((color >> 8) & 0xFF) / 255.f,
		.blue = ((color >> 0) & 0xFF) / 255.f,
		.alpha = ((color >> 24) & 0xFF) / 255.f,
	};
	graphene_rect_t bounds = GRAPHENE_RECT_INIT(0, 0, width, height);
	GtkSnapshot *snapshot = gtk_snapshot_new();
	gtk_snapshot_append_color(snapshot, &rgba, &bounds);
	return _INTPTR(snapshot);
}

JNIEXPORT void JNICALL Java_android_graphics_Bitmap_native_1recycle(JNIEnv *env, jclass class, jlong texture_ptr, jlong snapshot_ptr)
{
	if (texture_ptr)
		g_object_unref(GDK_TEXTURE(_PTR(texture_ptr)));
	if (snapshot_ptr)
		g_object_unref(GTK_SNAPSHOT(_PTR(snapshot_ptr)));
}

JNIEXPORT jlong JNICALL Java_android_graphics_Bitmap_native_1ref_1texture(JNIEnv *env, jclass class, jlong texture_ptr)
{
	return _INTPTR(g_object_ref(GDK_TEXTURE(_PTR(texture_ptr))));
}

JNIEXPORT void JNICALL Java_android_graphics_Bitmap_native_1get_1pixels(JNIEnv *env, jclass class, jlong texture_ptr, jintArray pixels, jint offset, jint stride, jint x, jint y, jint width, jint height)
{
	GdkTexture *texture = GDK_TEXTURE(_PTR(texture_ptr));
	int texture_width = gdk_texture_get_width(texture);
	int texture_height = gdk_texture_get_height(texture);
	if (x < 0 || y < 0 || width < 0 || height < 0 || x + width > texture_width || y + height > texture_height)
		return; /* Bitmap.getPixels checks the bounds first */
	jint *array = (*env)->GetIntArrayElements(env, pixels, NULL);
	if (x == 0 && y == 0 && width == texture_width && height == texture_height && stride >= width) {
		gdk_texture_download(texture, (guchar *)(array + offset), stride * 4);
	} else {
		/* a part of the bitmap, or rows that are not laid out one after another: download it all, copy the part row by row */
		guint32 *whole = g_malloc((gsize)texture_width * texture_height * 4);
		gdk_texture_download(texture, (guchar *)whole, texture_width * 4);
		for (int row = 0; row < height; row++)
			memcpy(array + offset + (gssize)row * stride, whole + (gsize)(y + row) * texture_width + x, (gsize)width * 4);
		g_free(whole);
	}
	(*env)->ReleaseIntArrayElements(env, pixels, array, 0);
}

JNIEXPORT void JNICALL Java_android_graphics_Bitmap_native_1copy_1to_1buffer(JNIEnv *env, jclass class, jlong texture_ptr, jobject buffer, jint memory_format, jint stride)
{
	GdkTexture *texture = GDK_TEXTURE(_PTR(texture_ptr));
	GdkTextureDownloader *downloader = gdk_texture_downloader_new(texture);
	gdk_texture_downloader_set_format(downloader, memory_format);
	jarray array_ref;
	jbyte *array;
	guchar *data = get_nio_buffer(env, buffer, &array_ref, &array);
	gdk_texture_downloader_download_into(downloader, data, stride);
	release_nio_buffer(env, array_ref, array);
	gdk_texture_downloader_free(downloader);
}

JNIEXPORT jbyteArray JNICALL Java_android_graphics_Bitmap_native_1save_1to_1png(JNIEnv *env, jclass class, jlong texture_ptr)
{
	GdkTexture *texture = GDK_TEXTURE(_PTR(texture_ptr));
	GBytes *bytes = gdk_texture_save_to_png_bytes(texture);
	jbyteArray result = (*env)->NewByteArray(env, g_bytes_get_size(bytes));
	gsize size;
	gconstpointer data = g_bytes_get_data(bytes, &size);
	(*env)->SetByteArrayRegion(env, result, 0, size, data);
	g_bytes_unref(bytes);
	return result;
}

/* the bitmap as a JPEG (format 0) or WebP (format 1) file, or NULL if gdk-pixbuf cannot write it */
JNIEXPORT jbyteArray JNICALL Java_android_graphics_Bitmap_native_1compress(JNIEnv *env, jclass class, jlong texture_ptr, jint format, jint quality)
{
	GdkTexture *texture = GDK_TEXTURE(_PTR(texture_ptr));
	int width = gdk_texture_get_width(texture);
	int height = gdk_texture_get_height(texture);
	gboolean alpha = format != 0; /* JPEG has none: transparent pixels come out black, as on Android */
	int channels = alpha ? 4 : 3;
	gsize stride = (gsize)width * channels;
	guchar *pixels = g_malloc(stride * height);
	GdkTextureDownloader *downloader = gdk_texture_downloader_new(texture);
	gdk_texture_downloader_set_format(downloader, alpha ? GDK_MEMORY_R8G8B8A8 : GDK_MEMORY_R8G8B8);
	gdk_texture_downloader_download_into(downloader, pixels, stride);
	gdk_texture_downloader_free(downloader);
	GdkPixbuf *pixbuf = gdk_pixbuf_new_from_data(pixels, GDK_COLORSPACE_RGB, alpha, 8, width, height, stride, NULL, NULL);
	gchar *buffer = NULL;
	gsize size = 0;
	char quality_str[8];
	snprintf(quality_str, sizeof(quality_str), "%d", quality);
	gboolean ok = gdk_pixbuf_save_to_buffer(pixbuf, &buffer, &size, format == 0 ? "jpeg" : "webp", NULL, "quality", quality_str, NULL);
	g_object_unref(pixbuf);
	g_free(pixels);
	if (!ok || !buffer)
		return NULL;
	jbyteArray result = (*env)->NewByteArray(env, size);
	(*env)->SetByteArrayRegion(env, result, 0, size, (jbyte *)buffer);
	g_free(buffer);
	return result;
}

JNIEXPORT void JNICALL Java_android_graphics_Bitmap_native_1set_1pixels(JNIEnv *env, jclass class, jlong snapshot_ptr, jintArray pixels, jint offset, jint stride, jint x, jint y, jint width, jint height)
{
	GtkSnapshot *snapshot = GTK_SNAPSHOT(_PTR(snapshot_ptr));
	gpointer data = g_malloc0(height * stride * 4);
	jint *array = (*env)->GetIntArrayElements(env, pixels, NULL);
	memcpy(data, array + offset, height * stride * 4);
	(*env)->ReleaseIntArrayElements(env, pixels, array, 0);
	GBytes *bytes = g_bytes_new_take(data, height * stride * 4);
	/* Android colour ints (0xAARRGGBB, not premultiplied) are B, G, R, A bytes in memory */
	GdkTexture *texture = gdk_memory_texture_new(width, height, GDK_MEMORY_B8G8R8A8, bytes, stride * 4);
	g_bytes_unref(bytes);
	gtk_snapshot_append_texture(snapshot, texture, &GRAPHENE_RECT_INIT(x, y, width, height));
	g_object_unref(texture);
}
