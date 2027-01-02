#pragma once

#include <gst/gst.h>
#include <gst/video/video.h>

/* PipeWire cameras through GStreamer (docs/camera.md); no Java here */

struct atl_camera_info {
	char *serial;
	char *name;
	char *description;
	char *location; /* api.libcamera.location, "" when unknown */
	char *rotation; /* api.libcamera.rotation, "" when unknown */
	int width;      /* largest size, 0 when any size is possible or unknown */
	int height;
};

struct atl_camera_stream;

/* a GPtrArray of struct atl_camera_info */
GPtrArray *atl_camera_enumerate(void);

struct atl_camera_stream *atl_camera_stream_new(const char *serial, const char *name, int width, int height);
/* the next frame, NULL when none came in time */
GstSample *atl_camera_stream_pull(struct atl_camera_stream *stream, int timeout_ms);
gboolean atl_camera_stream_failed(struct atl_camera_stream *stream);
void atl_camera_stream_free(struct atl_camera_stream *stream);

/* the frame in format, cropped to the middle to the asked proportions and scaled (0 x 0: as it
 * is); out_info describes the returned buffer, NULL on failure */
GstBuffer *atl_camera_convert(GstSample *sample, GstVideoFormat format, int width, int height, GstVideoInfo *out_info);

/* a JPEG of the frame, cropped and scaled like atl_camera_convert, with orientation (clockwise
 * degrees) in Exif; NULL on failure */
GBytes *atl_camera_jpeg(GstSample *sample, int width, int height, int quality, int orientation);
