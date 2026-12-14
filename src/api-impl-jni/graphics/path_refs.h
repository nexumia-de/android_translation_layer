#ifndef PATH_REFS_H
#define PATH_REFS_H

#include <gsk/gsk.h>

/* see android_graphics_Path.c: a Path object's GskPath is referenced only through these */
GskPath *atl_path_ref(GskPath *path);
void atl_path_unref(GskPath *path);
GskPath *atl_path_for_gtk(GskPath *path, gboolean always);
gboolean atl_stroke_drawn_before(GskPath *gtk_path, const GskStroke *stroke);

/* see android_graphics_Path.c */
enum atl_path_shape {
	ATL_PATH_OTHER,
	ATL_PATH_RECT,
	ATL_PATH_ROUNDED_RECT,
};
enum atl_path_shape atl_path_get_shape(GskPath *path, GskRoundedRect *rect);

#endif
