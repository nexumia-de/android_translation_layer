#include "atl_camera.h"

#include <libportal/portal.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>

static void ensure_gst(void)
{
	static gsize initialized = 0;
	if (g_once_init_enter(&initialized)) {
		GError *error = NULL;
		if (!gst_init_check(NULL, NULL, &error)) {
			fprintf(stderr, "ATL: camera: GStreamer: %s\n", error ? error->message : "cannot start");
			g_clear_error(&error);
		}
		g_once_init_leave(&initialized, 1);
	}
}

static XdpPortal *portal(void)
{
	static XdpPortal *instance;
	static gsize initialized = 0;
	if (g_once_init_enter(&initialized)) {
		GError *error = NULL;
		instance = xdp_portal_initable_new(&error);
		if (!instance) {
			fprintf(stderr, "ATL: camera: no portal: %s\n", error->message);
			g_error_free(error);
		}
		g_once_init_leave(&initialized, 1);
	}
	return instance;
}

/* a new PipeWire connection from the portal, -1 without the user's grant */
static int portal_remote(void)
{
	return portal() ? xdp_portal_open_pipewire_remote_for_camera(portal()) : -1;
}

gboolean atl_camera_portal_present(void)
{
	return portal() && xdp_portal_is_camera_present(portal());
}

gboolean atl_camera_portal_granted(void)
{
	/* the portal has no question for this; it refuses the connection without asking */
	int fd = portal_remote();
	if (fd < 0)
		return FALSE;
	close(fd);
	return TRUE;
}

struct access_request {
	GMutex lock;
	GCond answered;
	gboolean done;
};

static void access_answered(GObject *source, GAsyncResult *result, gpointer data)
{
	struct access_request *request = data;
	GError *error = NULL;
	if (!xdp_portal_access_camera_finish(XDP_PORTAL(source), result, &error)) {
		fprintf(stderr, "ATL: camera: access: %s\n", error ? error->message : "refused");
		g_clear_error(&error);
	}
	g_mutex_lock(&request->lock);
	request->done = TRUE;
	g_cond_signal(&request->answered);
	g_mutex_unlock(&request->lock);
}

/* libportal answers in the main context it was called from */
static gboolean access_on_main(gpointer data)
{
	xdp_portal_access_camera(portal(), NULL, XDP_CAMERA_FLAG_NONE, NULL, access_answered, data);
	return G_SOURCE_REMOVE;
}

void atl_camera_portal_request(void)
{
	if (!portal())
		return;
	struct access_request request = {0};
	g_mutex_init(&request.lock);
	g_cond_init(&request.answered);
	g_main_context_invoke(NULL, access_on_main, &request);
	g_mutex_lock(&request.lock);
	while (!request.done)
		g_cond_wait(&request.answered, &request.lock);
	g_mutex_unlock(&request.lock);
	g_mutex_clear(&request.lock);
	g_cond_clear(&request.answered);
}

static void info_free(gpointer data)
{
	struct atl_camera_info *info = data;
	g_free(info->serial);
	g_free(info->name);
	g_free(info->description);
	g_free(info->location);
	g_free(info->rotation);
	g_free(info);
}

/* the largest value of a caps field, G_MAXINT for an open range */
static int largest_value(const GValue *value)
{
	if (!value)
		return 0;
	if (G_VALUE_HOLDS_INT(value))
		return g_value_get_int(value);
	if (GST_VALUE_HOLDS_INT_RANGE(value))
		return gst_value_get_int_range_max(value);
	int largest = 0;
	if (GST_VALUE_HOLDS_LIST(value)) {
		for (guint i = 0; i < gst_value_list_get_size(value); i++)
			largest = MAX(largest, largest_value(gst_value_list_get_value(value, i)));
	}
	return largest;
}

static void largest_size(GstCaps *caps, int *width, int *height)
{
	*width = *height = 0;
	for (guint i = 0; caps && i < gst_caps_get_size(caps); i++) {
		GstStructure *structure = gst_caps_get_structure(caps, i);
		int w = largest_value(gst_structure_get_value(structure, "width"));
		int h = largest_value(gst_structure_get_value(structure, "height"));
		if (w > 0 && w < 32768 && h > 0 && h < 32768 && (gint64)w * h > (gint64)*width * *height) {
			*width = w;
			*height = h;
		}
	}
}

GPtrArray *atl_camera_enumerate(gboolean use_portal)
{
	ensure_gst();
	GPtrArray *cameras = g_ptr_array_new_with_free_func(info_free);
	GstDeviceProvider *provider = gst_device_provider_factory_get_by_name("pipewiredeviceprovider");
	if (!provider) {
		fprintf(stderr, "ATL: camera: GStreamer's PipeWire plugin is missing\n");
		return cameras;
	}
	int fd = use_portal ? portal_remote() : -1;
	if (use_portal && fd < 0) {
		gst_object_unref(provider);
		return cameras;
	}
	/* there is one provider for the process, and it connects anew for each list */
	static GMutex provider_lock;
	g_mutex_lock(&provider_lock);
	g_object_set(provider, "fd", fd, NULL);
	/* asks PipeWire once; without a connection the list is empty */
	GList *devices = gst_device_provider_get_devices(provider);
	g_object_set(provider, "fd", -1, NULL);
	g_mutex_unlock(&provider_lock);
	if (fd >= 0)
		close(fd);
	for (GList *l = devices; l; l = l->next) {
		GstDevice *device = l->data;
		if (!gst_device_has_classes(device, "Video/Source"))
			continue;
		GstStructure *properties = gst_device_get_properties(device);
		if (!properties)
			continue;
		const char *role = gst_structure_get_string(properties, "media.role");
		const char *serial = gst_structure_get_string(properties, "object.serial");
		const char *name = gst_structure_get_string(properties, "node.name");
		if (serial && name && (!role || !strcmp(role, "Camera"))) {
			struct atl_camera_info *info = g_new0(struct atl_camera_info, 1);
			const char *location = gst_structure_get_string(properties, "api.libcamera.location");
			const char *rotation = gst_structure_get_string(properties, "api.libcamera.rotation");
			info->serial = g_strdup(serial);
			info->name = g_strdup(name);
			info->description = gst_device_get_display_name(device);
			info->location = g_strdup(location ? location : "");
			info->rotation = g_strdup(rotation ? rotation : "");
			GstCaps *caps = gst_device_get_caps(device);
			largest_size(caps, &info->width, &info->height);
			if (caps)
				gst_caps_unref(caps);
			g_ptr_array_add(cameras, info);
		}
		gst_structure_free(properties);
	}
	static gboolean told_none;
	if (!cameras->len && !told_none) {
		fprintf(stderr, "ATL: camera: PipeWire shows no camera\n");
		told_none = TRUE;
	}
	g_list_free_full(devices, gst_object_unref);
	gst_object_unref(provider);
	return cameras;
}

struct atl_camera_stream {
	GstElement *pipeline;
	GstElement *sink;
	GstBus *bus;
	gboolean failed;
};

struct atl_camera_stream *atl_camera_stream_new(const char *serial, const char *name, int width, int height, gboolean use_portal)
{
	ensure_gst();
	int fd = use_portal ? portal_remote() : -1;
	if (use_portal && fd < 0) {
		fprintf(stderr, "ATL: camera: the portal gives no PipeWire connection\n");
		return NULL;
	}
	GError *error = NULL;
	/*
	 * decodebin: raw frames pass, a webcam's JPEG is decoded.
	 * always-copy: PipeWire's buffers can be unmapped while a sample is held
	 */
	GstElement *pipeline = gst_parse_launch("pipewiresrc name=source always-copy=true ! capsfilter name=filter ! decodebin ! "
	                                        "appsink name=sink max-buffers=1 drop=true sync=false caps=video/x-raw",
	                                        &error);
	if (!pipeline || error) {
		fprintf(stderr, "ATL: camera: %s\n", error ? error->message : "no pipeline");
		g_clear_error(&error);
		if (pipeline)
			gst_object_unref(pipeline);
		if (fd >= 0)
			close(fd);
		return NULL;
	}
	GstElement *source = gst_bin_get_by_name(GST_BIN(pipeline), "source");
	GstElement *filter = gst_bin_get_by_name(GST_BIN(pipeline), "filter");

	/* the node's name says which camera a stream is for (tests link by it) */
	char *node_name = g_strdup_printf("atl-camera.%s", name);
	GstStructure *properties = gst_structure_new("properties", "node.name", G_TYPE_STRING, node_name,
	                                             "media.role", G_TYPE_STRING, "Camera", NULL);
	g_object_set(source, "target-object", serial, "client-name", "atl-camera", "stream-properties", properties, NULL);
	gst_structure_free(properties);
	g_free(node_name);
	if (fd >= 0)
		g_object_set(source, "fd", fd, NULL);

	/* the asked size where the camera has it, else what it offers */
	char *wanted = g_strdup_printf("video/x-raw,width=%d,height=%d; video/x-raw; image/jpeg", width, height);
	GstCaps *caps = gst_caps_from_string(wanted);
	g_object_set(filter, "caps", caps, NULL);
	gst_caps_unref(caps);
	g_free(wanted);
	gst_object_unref(source);
	gst_object_unref(filter);

	struct atl_camera_stream *stream = g_new0(struct atl_camera_stream, 1);
	stream->pipeline = pipeline;
	stream->sink = gst_bin_get_by_name(GST_BIN(pipeline), "sink");
	stream->bus = gst_element_get_bus(pipeline);
	GstStateChangeReturn state = gst_element_set_state(pipeline, GST_STATE_PLAYING);
	/* the source has connected with a copy of it */
	if (fd >= 0)
		close(fd);
	if (state == GST_STATE_CHANGE_FAILURE) {
		atl_camera_stream_failed(stream); /* prints why */
		atl_camera_stream_free(stream);
		return NULL;
	}
	return stream;
}

gboolean atl_camera_stream_failed(struct atl_camera_stream *stream)
{
	GstMessage *message;
	while ((message = gst_bus_pop_filtered(stream->bus, GST_MESSAGE_ERROR | GST_MESSAGE_EOS))) {
		if (GST_MESSAGE_TYPE(message) == GST_MESSAGE_ERROR) {
			GError *error = NULL;
			gst_message_parse_error(message, &error, NULL);
			fprintf(stderr, "ATL: camera: %s\n", error->message);
			g_error_free(error);
		}
		stream->failed = TRUE;
		gst_message_unref(message);
	}
	return stream->failed;
}

GstSample *atl_camera_stream_pull(struct atl_camera_stream *stream, int timeout_ms)
{
	GstSample *sample = NULL;
	g_signal_emit_by_name(stream->sink, "try-pull-sample", (GstClockTime)(timeout_ms * GST_MSECOND), &sample);
	return sample;
}

void atl_camera_stream_free(struct atl_camera_stream *stream)
{
	gst_element_set_state(stream->pipeline, GST_STATE_NULL);
	gst_object_unref(stream->sink);
	gst_object_unref(stream->bus);
	gst_object_unref(stream->pipeline);
	g_free(stream);
}

/* converters are costly to make and a session uses the same few */
struct converter {
	GstVideoInfo in;
	GstVideoInfo out;
	GstVideoConverter *convert;
};

#define CONVERTERS 6

static struct converter converters[CONVERTERS];
static int next_converter;
static GMutex converters_lock;

static GstVideoConverter *converter_for(const GstVideoInfo *in, const GstVideoInfo *out)
{
	for (int i = 0; i < CONVERTERS; i++) {
		if (converters[i].convert && gst_video_info_is_equal(&converters[i].in, in) && gst_video_info_is_equal(&converters[i].out, out))
			return converters[i].convert;
	}
	/* crop to the middle, to the asked proportions */
	int in_width = GST_VIDEO_INFO_WIDTH(in), in_height = GST_VIDEO_INFO_HEIGHT(in);
	int out_width = GST_VIDEO_INFO_WIDTH(out), out_height = GST_VIDEO_INFO_HEIGHT(out);
	int width = in_width, height = in_height;
	if ((gint64)in_width * out_height > (gint64)out_width * in_height)
		width = MAX(1, (int)((gint64)in_height * out_width / out_height));
	else
		height = MAX(1, (int)((gint64)in_width * out_height / out_width));
	GstStructure *config = gst_structure_new("config",
	                                         GST_VIDEO_CONVERTER_OPT_SRC_X, G_TYPE_INT, (in_width - width) / 2,
	                                         GST_VIDEO_CONVERTER_OPT_SRC_Y, G_TYPE_INT, (in_height - height) / 2,
	                                         GST_VIDEO_CONVERTER_OPT_SRC_WIDTH, G_TYPE_INT, width,
	                                         GST_VIDEO_CONVERTER_OPT_SRC_HEIGHT, G_TYPE_INT, height, NULL);
	struct converter *slot = &converters[next_converter];
	next_converter = (next_converter + 1) % CONVERTERS;
	if (slot->convert)
		gst_video_converter_free(slot->convert);
	slot->in = *in;
	slot->out = *out;
	slot->convert = gst_video_converter_new(in, out, config);
	return slot->convert;
}

GstBuffer *atl_camera_convert(GstSample *sample, GstVideoFormat format, int width, int height, GstVideoInfo *out_info)
{
	GstVideoInfo in;
	GstCaps *caps = gst_sample_get_caps(sample);
	if (!caps || !gst_video_info_from_caps(&in, caps))
		return NULL;
	if (width <= 0 || height <= 0) {
		width = GST_VIDEO_INFO_WIDTH(&in);
		height = GST_VIDEO_INFO_HEIGHT(&in);
	}
	if (!gst_video_info_set_format(out_info, format, width, height))
		return NULL;
	/* a converter refuses to change these */
	out_info->fps_n = in.fps_n;
	out_info->fps_d = in.fps_d;
	out_info->interlace_mode = in.interlace_mode;
	if (GST_VIDEO_INFO_IS_YUV(out_info)) {
		/* as Android's camera and JPEG: BT.601, full range */
		out_info->colorimetry.range = GST_VIDEO_COLOR_RANGE_0_255;
		out_info->colorimetry.matrix = GST_VIDEO_COLOR_MATRIX_BT601;
	}

	GstVideoFrame source, target;
	if (!gst_video_frame_map(&source, &in, gst_sample_get_buffer(sample), GST_MAP_READ))
		return NULL;
	GstBuffer *buffer = gst_buffer_new_allocate(NULL, GST_VIDEO_INFO_SIZE(out_info), NULL);
	if (!gst_video_frame_map(&target, out_info, buffer, GST_MAP_WRITE)) {
		gst_video_frame_unmap(&source);
		gst_buffer_unref(buffer);
		return NULL;
	}
	g_mutex_lock(&converters_lock);
	GstVideoConverter *convert = converter_for(&source.info, out_info);
	if (convert)
		gst_video_converter_frame(convert, &source, &target);
	g_mutex_unlock(&converters_lock);
	gst_video_frame_unmap(&target);
	gst_video_frame_unmap(&source);
	if (!convert) {
		gst_buffer_unref(buffer);
		return NULL;
	}
	return buffer;
}

/* the APP1 segment that says how to turn the picture, to go right after the start of image */
static void exif_orientation(GByteArray *jpeg, int orientation)
{
	guint8 value = orientation == 90 ? 6 : orientation == 180 ? 3
	                                    : orientation == 270 ? 8 : 1;
	const guint8 segment[] = {
		0xff, 0xe1, 0x00, 0x22, 'E', 'x', 'i', 'f', 0x00, 0x00,
		'M', 'M', 0x00, 0x2a, 0x00, 0x00, 0x00, 0x08, /* TIFF header, big endian */
		0x00, 0x01,                                   /* one tag: Orientation, a SHORT */
		0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, value, 0x00, 0x00,
		0x00, 0x00, 0x00, 0x00, /* no further directory */
	};
	g_byte_array_append(jpeg, segment, sizeof(segment));
}

GBytes *atl_camera_jpeg(GstSample *sample, int width, int height, int quality, int orientation)
{
	GstVideoInfo info;
	GstBuffer *raw = atl_camera_convert(sample, GST_VIDEO_FORMAT_I420, width, height, &info);
	if (!raw)
		return NULL;
	GError *error = NULL;
	GstElement *pipeline = gst_parse_launch("appsrc name=source ! jpegenc name=encoder ! appsink name=sink sync=false", &error);
	if (!pipeline || error) {
		fprintf(stderr, "ATL: camera: %s\n", error ? error->message : "no JPEG encoder");
		g_clear_error(&error);
		if (pipeline)
			gst_object_unref(pipeline);
		gst_buffer_unref(raw);
		return NULL;
	}
	GstElement *source = gst_bin_get_by_name(GST_BIN(pipeline), "source");
	GstElement *encoder = gst_bin_get_by_name(GST_BIN(pipeline), "encoder");
	GstElement *sink = gst_bin_get_by_name(GST_BIN(pipeline), "sink");
	GstCaps *caps = gst_video_info_to_caps(&info);
	g_object_set(source, "caps", caps, NULL);
	gst_caps_unref(caps);
	g_object_set(encoder, "quality", CLAMP(quality, 1, 100), NULL);

	GBytes *result = NULL;
	gst_element_set_state(pipeline, GST_STATE_PLAYING);
	GstFlowReturn flow;
	g_signal_emit_by_name(source, "push-buffer", raw, &flow);
	g_signal_emit_by_name(source, "end-of-stream", &flow);
	GstSample *encoded = NULL;
	g_signal_emit_by_name(sink, "try-pull-sample", (GstClockTime)(10 * GST_SECOND), &encoded);
	GstMapInfo map;
	if (encoded && gst_buffer_map(gst_sample_get_buffer(encoded), &map, GST_MAP_READ)) {
		if (map.size > 2) {
			GByteArray *jpeg = g_byte_array_sized_new(map.size + 64);
			g_byte_array_append(jpeg, map.data, 2); /* start of image */
			exif_orientation(jpeg, orientation);
			g_byte_array_append(jpeg, map.data + 2, map.size - 2);
			result = g_byte_array_free_to_bytes(jpeg);
		}
		gst_buffer_unmap(gst_sample_get_buffer(encoded), &map);
	}
	if (!result)
		fprintf(stderr, "ATL: camera: the JPEG encoder gave nothing\n");
	if (encoded)
		gst_sample_unref(encoded);
	gst_element_set_state(pipeline, GST_STATE_NULL);
	gst_object_unref(source);
	gst_object_unref(encoder);
	gst_object_unref(sink);
	gst_object_unref(pipeline);
	gst_buffer_unref(raw);
	return result;
}
