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

/* The Camera portal, for the sandbox. With portal TRUE below, PipeWire is the connection it
 * gives, which only the user's grant opens */
gboolean atl_camera_portal_present(void);
gboolean atl_camera_portal_granted(void);
/* asks the user and waits for the answer; not on the main thread */
void atl_camera_portal_request(void);

/* a GPtrArray of struct atl_camera_info */
GPtrArray *atl_camera_enumerate(gboolean portal);

struct atl_camera_stream *atl_camera_stream_new(const char *serial, const char *name, int width, int height, gboolean portal);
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
