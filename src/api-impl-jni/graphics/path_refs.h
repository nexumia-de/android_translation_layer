#ifndef PATH_REFS_H
#define PATH_REFS_H

#include <gsk/gsk.h>

/* see android_graphics_Path.c: a Path object's GskPath is referenced only through these */
GskPath *atl_path_ref(GskPath *path);
void atl_path_unref(GskPath *path);
GskPath *atl_path_for_gtk(GskPath *path, gboolean always);

#endif
