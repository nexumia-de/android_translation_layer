#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"

#include "WrapperWidget.h"

#include "../generated_headers/android_webkit_WebView.h"

/* The widget of a WebView is an empty box; the WebKitWebView goes into it
 * when the first page is loaded (android_webkit_WebView.c, in its own
 * library so that WebKit is only loaded then). */
JNIEXPORT jlong JNICALL Java_android_webkit_WebView_native_1constructor(JNIEnv *env, jobject this, jobject context, jobject attrs)
{
	GtkWidget *wrapper = g_object_ref(wrapper_widget_new());
	GtkWidget *box = gtk_box_new(GTK_ORIENTATION_VERTICAL, 0);
	wrapper_widget_set_child(WRAPPER_WIDGET(wrapper), box);
	wrapper_widget_set_jobject(WRAPPER_WIDGET(wrapper), env, this);
	wrapper_widget_register_invalidation_listener(WRAPPER_WIDGET(wrapper));
	/* At an output scale above 1 the window's box lays views out in the app's pixels and draws
	 * them scaled down (docs/hidpi.md). The page keeps GTK's size, enlarged like a GTK-styled
	 * widget: CSS pixels are dp and devicePixelRatio is the density, as in Android's WebView.
	 * Laid out in app pixels the page was three times as wide as on a phone and a third of
	 * the size (Doctolib: innerWidth 1116 at scale 3), and WebKit drew nine times the pixels. */
	wrapper_widget_zoom_gtk_child(WRAPPER_WIDGET(wrapper));
	return _INTPTR(box);
}
