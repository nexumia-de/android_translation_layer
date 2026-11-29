#include <gtk/gtk.h>
#include <string.h>

#include "../defines.h"
#include "../util.h"

#include "../generated_headers/android_graphics_BitmapFactory.h"

struct _JavaInputStream {
	GInputStream parent_instance;

	jobject is;
	jbyteArray storage;
	int storage_size;
};

G_DECLARE_FINAL_TYPE(JavaInputStream, java_input_stream, ATL, JAVA_INPUT_STREAM, GInputStream);

static gssize java_input_stream_read(GInputStream *gstream, void *buffer, gsize count, GCancellable *cancellable, GError **error)
{
	JavaInputStream *stream = ATL_JAVA_INPUT_STREAM(gstream);
	JNIEnv *env = get_jni_env();

	count = MIN(count, stream->storage_size);

	jint ret = J__InputStream__read(env, stream->is, stream->storage, 0, count);
	if ((*env)->ExceptionCheck(env)) {
		/* BitmapFactory returns null on I/O errors instead of throwing */
		(*env)->ExceptionClear(env);
		g_set_error_literal(error, G_IO_ERROR, G_IO_ERROR_FAILED, "InputStream.read() threw");
		return -1;
	}
	if (ret <= 0) { // end of stream
		return 0;
	}
	count = ret;
	jbyte *storage_buf = (*env)->GetByteArrayElements(env, stream->storage, NULL);
	memcpy(buffer, storage_buf, count);
	(*env)->ReleaseByteArrayElements(env, stream->storage, storage_buf, 0);

	return count;
}

static void java_input_stream_class_init(JavaInputStreamClass *klass)
{
	klass->parent_class.read_fn = java_input_stream_read;
}

static void java_input_stream_init(JavaInputStream *self)
{
}

G_DEFINE_TYPE(JavaInputStream, java_input_stream, G_TYPE_INPUT_STREAM)

static GInputStream *java_input_stream_new(JNIEnv *env, jobject is, jbyteArray storage)
{
	JavaInputStream *stream = g_object_new(java_input_stream_get_type(), NULL);
	stream->is = is;
	stream->storage = storage;
	stream->storage_size = (*env)->GetArrayLength(env, storage);
	return &stream->parent_instance;
}

/* Reads the whole stream and decodes it with gdk_texture_new_from_bytes(). GTK decodes PNG, JPEG
 * and TIFF in process; gdk_pixbuf_new_from_stream() hands JPEG and PNG to glycin, which starts a
 * sandboxed loader process per image (inside Flatpak through the Flatpak portal). With several
 * decoder threads (Coil, Glide) those requests hang after the first images, so the image loader's
 * decode slots stay blocked and no further image ever appears. */
JNIEXPORT jlong JNICALL Java_android_graphics_BitmapFactory_nativeDecodeStream(JNIEnv *env, jclass, jobject is, jbyteArray storage, jobject outPadding, jobject opts)
{
	GInputStream *stream = java_input_stream_new(env, is, storage);
	GOutputStream *memory = g_memory_output_stream_new_resizable();
	GError *error = NULL;

	gssize size = g_output_stream_splice(memory, stream, G_OUTPUT_STREAM_SPLICE_CLOSE_TARGET, NULL, &error);
	g_object_unref(stream);
	if (size < 0) {
		g_warning("BitmapFactory: reading the stream failed: %s", error->message);
		g_error_free(error);
		g_object_unref(memory);
		return 0;
	}
	GBytes *bytes = g_memory_output_stream_steal_as_bytes(G_MEMORY_OUTPUT_STREAM(memory));
	g_object_unref(memory);

	GdkTexture *texture = NULL;
	if (g_bytes_get_size(bytes) > 0)
		texture = gdk_texture_new_from_bytes(bytes, &error);
	g_bytes_unref(bytes);
	if (!texture) {
		if (error) {
			g_warning("BitmapFactory: decoding failed: %s", error->message);
			g_error_free(error);
		}
		return 0;
	}
	return _INTPTR(texture);
}
