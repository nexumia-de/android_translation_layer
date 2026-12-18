#ifndef OFF_SCREEN_RENDERER_H
#define OFF_SCREEN_RENDERER_H

#include <gtk/gtk.h>

/* main thread only: a GPU renderer for gsk_renderer_render_texture() (android_graphics_Bitmap.c) */
GskRenderer *atl_off_screen_renderer(void);

#endif
