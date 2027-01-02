#include <gtk/gtk.h>
#include <string.h>

#include "../defines.h"
#include "../util.h"
#include "../widgets/android_view_SurfaceView.h"

#include "atl_camera.h"

#define NATIVE(type, name) JNIEXPORT type JNICALL Java_android_hardware_camera2_AtlCameraNative_##name

NATIVE(jobjectArray, nativeEnumerate)(JNIEnv *env, jclass clazz, jboolean portal)
{
	enum { FIELDS = 7 };
	GPtrArray *cameras = atl_camera_enumerate(portal);
	jclass string_class = (*env)->FindClass(env, "java/lang/String");
	jobjectArray result = (*env)->NewObjectArray(env, cameras->len * FIELDS, string_class, NULL);
	for (guint i = 0; i < cameras->len; i++) {
		struct atl_camera_info *info = g_ptr_array_index(cameras, i);
		char width[16], height[16];
		g_snprintf(width, sizeof(width), "%d", info->width);
		g_snprintf(height, sizeof(height), "%d", info->height);
		const char *fields[FIELDS] = {info->serial, info->name, info->description, info->location, info->rotation, width, height};
		for (int j = 0; j < FIELDS; j++) {
			jstring string = (*env)->NewStringUTF(env, fields[j]);
			(*env)->SetObjectArrayElement(env, result, i * FIELDS + j, string);
			(*env)->DeleteLocalRef(env, string);
		}
	}
	g_ptr_array_unref(cameras);
	return result;
}

NATIVE(jlong, nativeOpen)(JNIEnv *env, jclass clazz, jstring serial_jstr, jstring name_jstr, jint width, jint height, jboolean portal)
{
	const char *serial = (*env)->GetStringUTFChars(env, serial_jstr, NULL);
	const char *name = (*env)->GetStringUTFChars(env, name_jstr, NULL);
	struct atl_camera_stream *stream = atl_camera_stream_new(serial, name, width, height, portal);
	(*env)->ReleaseStringUTFChars(env, serial_jstr, serial);
	(*env)->ReleaseStringUTFChars(env, name_jstr, name);
	return _INTPTR(stream);
}

NATIVE(jlong, nativeFrame)(JNIEnv *env, jclass clazz, jlong stream, jlong timeout_ms)
{
	return _INTPTR(atl_camera_stream_pull(_PTR(stream), timeout_ms));
}

NATIVE(jboolean, nativeFailed)(JNIEnv *env, jclass clazz, jlong stream)
{
	return atl_camera_stream_failed(_PTR(stream));
}

NATIVE(void, nativeClose)(JNIEnv *env, jclass clazz, jlong stream)
{
	atl_camera_stream_free(_PTR(stream));
}

NATIVE(void, nativeReleaseFrame)(JNIEnv *env, jclass clazz, jlong frame)
{
	gst_sample_unref(_PTR(frame));
}

/* a preview widget: the camera's thread hands textures to the main thread, which owns GTK */
struct preview {
	gint refs;
	GtkWidget *widget;
	GMutex lock;
	GdkTexture *pending; /* the newest frame not yet shown */
};

static void preview_unref(struct preview *preview)
{
	if (!g_atomic_int_dec_and_test(&preview->refs))
		return;
	g_clear_object(&preview->pending);
	g_object_unref(preview->widget);
	g_mutex_clear(&preview->lock);
	g_free(preview);
}

static gboolean preview_show(gpointer data)
{
	struct preview *preview = data;
	g_mutex_lock(&preview->lock);
	GdkTexture *texture = g_steal_pointer(&preview->pending);
	g_mutex_unlock(&preview->lock);
	if (texture) {
		if (gtk_widget_get_realized(preview->widget))
			surface_view_widget_set_texture(SURFACE_VIEW_WIDGET(preview->widget), texture, FALSE, TRUE);
		else
			g_object_unref(texture);
	}
	preview_unref(preview);
	return G_SOURCE_REMOVE;
}

static gboolean preview_release(gpointer data)
{
	preview_unref(data);
	return G_SOURCE_REMOVE;
}

NATIVE(jlong, nativeRefWidget)(JNIEnv *env, jclass clazz, jlong widget)
{
	struct preview *preview = g_new0(struct preview, 1);
	preview->refs = 1;
	preview->widget = g_object_ref(gtk_widget_get_first_child(GTK_WIDGET(_PTR(widget))));
	g_mutex_init(&preview->lock);
	return _INTPTR(preview);
}

NATIVE(void, nativeUnrefWidget)(JNIEnv *env, jclass clazz, jlong ref)
{
	/* the last reference may destroy the widget, which only the main thread may */
	g_idle_add_full(G_PRIORITY_DEFAULT, preview_release, _PTR(ref), NULL);
}

/* RGBA pixels turned clockwise by rotation degrees, then mirrored */
static GBytes *turn(const guint8 *source, int stride, int width, int height, int rotation, gboolean mirror, int *out_width, int *out_height)
{
	gboolean sideways = rotation == 90 || rotation == 270;
	int turned_width = sideways ? height : width;
	int turned_height = sideways ? width : height;
	guint32 *target = g_new(guint32, (gsize)turned_width * turned_height);
	for (int y = 0; y < turned_height; y++) {
		for (int x = 0; x < turned_width; x++) {
			int tx = mirror ? turned_width - 1 - x : x;
			int sx, sy;
			switch (rotation) {
				case 90: sx = y; sy = height - 1 - tx; break;
				case 180: sx = width - 1 - tx; sy = height - 1 - y; break;
				case 270: sx = width - 1 - y; sy = tx; break;
				default: sx = tx; sy = y; break;
			}
			memcpy(&target[(gsize)y * turned_width + x], source + (gsize)sy * stride + sx * 4, 4);
		}
	}
	*out_width = turned_width;
	*out_height = turned_height;
	return g_bytes_new_take(target, (gsize)turned_width * turned_height * 4);
}

NATIVE(jboolean, nativeRender)(JNIEnv *env, jclass clazz, jlong frame, jlong ref, jint width, jint height, jint rotation, jboolean mirror)
{
	struct preview *preview = _PTR(ref);
	GstVideoInfo info;
	GstBuffer *buffer = atl_camera_convert(_PTR(frame), GST_VIDEO_FORMAT_RGBA, width, height, &info);
	if (!buffer)
		return JNI_FALSE;
	GstMapInfo map;
	if (!gst_buffer_map(buffer, &map, GST_MAP_READ)) {
		gst_buffer_unref(buffer);
		return JNI_FALSE;
	}
	int turned_width, turned_height;
	GBytes *bytes = turn(map.data, GST_VIDEO_INFO_PLANE_STRIDE(&info, 0), GST_VIDEO_INFO_WIDTH(&info), GST_VIDEO_INFO_HEIGHT(&info),
	                     rotation, mirror, &turned_width, &turned_height);
	gst_buffer_unmap(buffer, &map);
	gst_buffer_unref(buffer);
	GdkTexture *texture = gdk_memory_texture_new(turned_width, turned_height, GDK_MEMORY_R8G8B8A8, bytes, (gsize)turned_width * 4);
	g_bytes_unref(bytes);

	g_mutex_lock(&preview->lock);
	gboolean queued = preview->pending != NULL;
	g_clear_object(&preview->pending);
	preview->pending = texture;
	g_mutex_unlock(&preview->lock);
	if (!queued) {
		g_atomic_int_inc(&preview->refs);
		g_idle_add_full(G_PRIORITY_DEFAULT, preview_show, preview, NULL);
	}
	return JNI_TRUE;
}

/* a plane of the converted frame into a direct ByteBuffer without padding */
static void copy_plane(JNIEnv *env, jobject target, const GstVideoFrame *frame, int plane, int row_bytes, int rows)
{
	guint8 *out = (*env)->GetDirectBufferAddress(env, target);
	if (!out || (*env)->GetDirectBufferCapacity(env, target) < (jlong)row_bytes * rows)
		return;
	const guint8 *in = GST_VIDEO_FRAME_PLANE_DATA(frame, plane);
	for (int y = 0; y < rows; y++)
		memcpy(out + (gsize)y * row_bytes, in + (gsize)y * GST_VIDEO_FRAME_PLANE_STRIDE(frame, plane), row_bytes);
}

NATIVE(jboolean, nativeYuv)(JNIEnv *env, jclass clazz, jlong sample, jint width, jint height, jobject y, jobject u, jobject v)
{
	GstVideoInfo info;
	GstBuffer *buffer = atl_camera_convert(_PTR(sample), GST_VIDEO_FORMAT_I420, width, height, &info);
	if (!buffer)
		return JNI_FALSE;
	GstVideoFrame frame;
	gboolean mapped = gst_video_frame_map(&frame, &info, buffer, GST_MAP_READ);
	if (mapped) {
		copy_plane(env, y, &frame, 0, width, height);
		copy_plane(env, u, &frame, 1, (width + 1) / 2, (height + 1) / 2);
		copy_plane(env, v, &frame, 2, (width + 1) / 2, (height + 1) / 2);
		gst_video_frame_unmap(&frame);
	}
	gst_buffer_unref(buffer);
	return mapped;
}

NATIVE(jboolean, nativeRgba)(JNIEnv *env, jclass clazz, jlong sample, jint width, jint height, jobject rgba)
{
	GstVideoInfo info;
	GstBuffer *buffer = atl_camera_convert(_PTR(sample), GST_VIDEO_FORMAT_RGBA, width, height, &info);
	if (!buffer)
		return JNI_FALSE;
	GstVideoFrame frame;
	gboolean mapped = gst_video_frame_map(&frame, &info, buffer, GST_MAP_READ);
	if (mapped) {
		copy_plane(env, rgba, &frame, 0, width * 4, height);
		gst_video_frame_unmap(&frame);
	}
	gst_buffer_unref(buffer);
	return mapped;
}

NATIVE(jbyteArray, nativeJpeg)(JNIEnv *env, jclass clazz, jlong sample, jint width, jint height, jint quality, jint orientation)
{
	GBytes *jpeg = atl_camera_jpeg(_PTR(sample), width, height, quality, orientation);
	if (!jpeg)
		return NULL;
	gsize size;
	const jbyte *data = g_bytes_get_data(jpeg, &size);
	jbyteArray result = (*env)->NewByteArray(env, size);
	(*env)->SetByteArrayRegion(env, result, 0, size, data);
	g_bytes_unref(jpeg);
	return result;
}

NATIVE(jboolean, nativePortalPresent)(JNIEnv *env, jclass clazz)
{
	return atl_camera_portal_present();
}

NATIVE(jboolean, nativePortalGranted)(JNIEnv *env, jclass clazz)
{
	return atl_camera_portal_granted();
}

NATIVE(void, nativePortalRequest)(JNIEnv *env, jclass clazz)
{
	atl_camera_portal_request();
}
