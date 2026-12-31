#include <math.h>

#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"

#include "WrapperWidget.h"
#include "atl_rotate_box.h"

#include "../generated_headers/android_widget_PopupWindow.h"

JNIEXPORT jlong JNICALL Java_android_widget_PopupWindow_native_1constructor(JNIEnv *env, jobject this)
{
	GtkWidget *popover = g_object_ref(gtk_popover_new());
	gtk_widget_set_name(popover, "PopupWindow");
	/* autohiding works by the widget grabbing events, which is not something apps expect */
	gtk_popover_set_autohide(GTK_POPOVER(popover), false);
	/* Android's popup is a bare window: all there is to see is the content view with the
	 * background the app set (the frame is taken away in the style sheet) */
	gtk_popover_set_has_arrow(GTK_POPOVER(popover), FALSE);
	gtk_widget_add_css_class(popover, "ATL-popup-window");
	return _INTPTR(popover);
}

static void apply_content_size(GtkWidget *popover);

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1setContentView(JNIEnv *env, jobject this, jlong popover_ptr, jlong content_ptr)
{
	/* setContentView(null), as androidx's ListPopupWindow does when it is dismissed */
	if (!content_ptr) {
		gtk_popover_set_child(GTK_POPOVER(_PTR(popover_ptr)), NULL);
		return;
	}
	WrapperWidget *content = WRAPPER_WIDGET(gtk_widget_get_parent(GTK_WIDGET(_PTR(content_ptr))));
	/* a popover is its own surface, outside the window's box: its own box lays the content out in
	 * the app's pixels and draws it at the output's resolution */
	gtk_popover_set_child(GTK_POPOVER(_PTR(popover_ptr)), atl_rotate_box_new(GTK_WIDGET(content)));
	apply_content_size(GTK_WIDGET(_PTR(popover_ptr)));
}

/* a size in app pixels as a size request of the popover (GTK pixels); -1 (unset) stays */
static int to_popover_size(int size)
{
	return size < 0 ? -1 : (int)ceil(size / atl_display_scale());
}

/* Android puts the popup's top left corner at the anchor's bottom left corner plus the offsets
 * (Gravity.RIGHT/END: the right corners). GtkPopover aligns itself to the pointed rectangle by its
 * halign, and GDK slides it back into the window. x and y are app pixels, the offset is the
 * popover's (GTK pixels). gravity -1: showAtLocation, still approximated as centered below. */
static inline void set_offset(GtkPopover *popover, GtkWidget *anchor, int x, int y, int gravity)
{
	double scale = atl_display_scale();
	if (gravity == -1) {
		gtk_widget_set_halign(GTK_WIDGET(popover), GTK_ALIGN_FILL);
		gtk_popover_set_offset(popover, (x - gtk_widget_get_width(anchor) / 2) / scale, (y - gtk_widget_get_height(anchor)) / scale);
	} else {
		gboolean right = (gravity & 0x07) == 0x05; /* Gravity.RIGHT, also in Gravity.END */
		gtk_widget_set_halign(GTK_WIDGET(popover), right ? GTK_ALIGN_END : GTK_ALIGN_START);
		gtk_popover_set_offset(popover, round(x / scale), round(y / scale));
	}
	gtk_popover_set_pointing_to(popover, &(GdkRectangle){.x = 0, .y = 0, .width = gtk_widget_get_width(anchor), .height = gtk_widget_get_height(anchor)});
}

static void on_closed_cb(GtkWidget *popover, jobject this)
{
	g_signal_handlers_disconnect_matched(popover, G_SIGNAL_MATCH_FUNC | G_SIGNAL_MATCH_DATA, 0, 0, NULL, on_closed_cb, this);
	g_object_set_data(G_OBJECT(popover), "atl-closed-connected", NULL);
	JNIEnv *env = get_jni_env();
	J__PopupWindow__performDismiss(env, this);
	_UNREF(this);
	gtk_widget_unparent(popover);
}

static GtkWidget *content_or_popover(GtkWidget *popover)
{
	GtkWidget *child = gtk_popover_get_child(GTK_POPOVER(popover));
	return child ? child : popover;
}

/* A popup without a size yet (androidx's ListPopupWindow shows it with height 0 and gives the
 * size in update()) has nothing to show, and GDK refuses an empty surface: it is presented once
 * it has a size. */
static void present(JNIEnv *env, GtkPopover *popover, jobject this)
{
	GtkRequisition size;
	gtk_widget_get_preferred_size(content_or_popover(GTK_WIDGET(popover)), NULL, &size);
	if (size.width <= 0 || size.height <= 0)
		return;
	if (!g_object_get_data(G_OBJECT(popover), "atl-closed-connected")) {
		g_object_set_data(G_OBJECT(popover), "atl-closed-connected", GINT_TO_POINTER(1));
		g_signal_connect(popover, "closed", G_CALLBACK(on_closed_cb), _REF(this));
	}
	gtk_popover_present(popover);
	gtk_popover_popup(popover);
}

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1showAsDropDown(JNIEnv *env, jobject this, jlong popover_ptr, jlong anchor_ptr, jint x, jint y, jint gravity)
{
	GtkPopover *popover = GTK_POPOVER(_PTR(popover_ptr));
	WrapperWidget *anchor = WRAPPER_WIDGET(gtk_widget_get_parent(GTK_WIDGET(_PTR(anchor_ptr))));

	gtk_widget_insert_before(GTK_WIDGET(popover), GTK_WIDGET(anchor), NULL);
	set_offset(popover, GTK_WIDGET(anchor), x, y, gravity);
	present(env, popover, this);
}

/* The app sets the size of the content. GtkPopover adds its frame and arrow around its child, so
 * the size is requested for the child's box; it is kept on the popover for a content view set later. */
static void apply_content_size(GtkWidget *popover)
{
	GtkWidget *child = gtk_popover_get_child(GTK_POPOVER(popover));
	if (!child)
		return;
	int width = GPOINTER_TO_INT(g_object_get_data(G_OBJECT(popover), "atl-content-width")) - 1;
	int height = GPOINTER_TO_INT(g_object_get_data(G_OBJECT(popover), "atl-content-height")) - 1;
	gtk_widget_set_size_request(child, width, height);
}

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1setWidth(JNIEnv *env, jobject this, jlong popover_ptr, jint width)
{
	GtkWidget *popover = GTK_WIDGET(_PTR(popover_ptr));
	g_object_set_data(G_OBJECT(popover), "atl-content-width", GINT_TO_POINTER(to_popover_size(width) + 1));
	apply_content_size(popover);
}

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1setHeight(JNIEnv *env, jobject this, jlong popover_ptr, jint height)
{
	GtkWidget *popover = GTK_WIDGET(_PTR(popover_ptr));
	g_object_set_data(G_OBJECT(popover), "atl-content-height", GINT_TO_POINTER(to_popover_size(height) + 1));
	apply_content_size(popover);
}

JNIEXPORT jint JNICALL Java_android_widget_PopupWindow_native_1getWidth(JNIEnv *env, jobject this, jlong popover_ptr)
{
	GtkRequisition natural_size;
	gtk_widget_get_preferred_size(content_or_popover(GTK_WIDGET(_PTR(popover_ptr))), &natural_size, NULL);
	return round(natural_size.width * atl_display_scale());
}

JNIEXPORT jint JNICALL Java_android_widget_PopupWindow_native_1getHeight(JNIEnv *env, jobject this, jlong popover_ptr)
{
	GtkRequisition natural_size;
	gtk_widget_get_preferred_size(content_or_popover(GTK_WIDGET(_PTR(popover_ptr))), &natural_size, NULL);
	return round(natural_size.height * atl_display_scale());
}

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1setTouchable(JNIEnv *env, jobject this, jlong popover_ptr, jboolean touchable)
{
	GtkWidget *popover = GTK_WIDGET(_PTR(popover_ptr));
	gtk_widget_set_sensitive(popover, touchable);
}

JNIEXPORT jboolean JNICALL Java_android_widget_PopupWindow_native_1isTouchable(JNIEnv *env, jobject this, jlong popover_ptr)
{
	GtkWidget *popover = GTK_WIDGET(_PTR(popover_ptr));
	return gtk_widget_is_sensitive(popover);
}

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1setTouchModal(JNIEnv *env, jobject this, jlong popover_ptr, jboolean touch_modal)
{
	GtkPopover *popover = GTK_POPOVER(_PTR(popover_ptr));
	/* FIXME: we should only add grab (not autohide), however we need to remove it again in umap;
	 * GtkPopover is not final, so we should subclass it and check whether it's modal in map/unmap
	 * to add/remove grab, which is the desired part of what GtkPopover does with autohide enabled */
	gtk_popover_set_autohide(popover, touch_modal);
}

extern GtkWidget *window;

static void outside_controller_destroy(gpointer controller)
{
	gtk_widget_remove_controller(window, GTK_EVENT_CONTROLLER(controller));
}

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1setOutsideTouchable(JNIEnv *env, jobject this, jlong popover_ptr, jboolean outside_touchable)
{
	GtkWidget *popover = GTK_WIDGET(_PTR(popover_ptr));
	GtkEventController *controller = g_object_get_data(G_OBJECT(popover), "atl-outside-controller");

	if (outside_touchable && !controller) {
		controller = GTK_EVENT_CONTROLLER(gtk_gesture_click_new());
		gtk_event_controller_set_propagation_phase(controller, GTK_PHASE_CAPTURE);
		g_signal_connect_swapped(controller, "pressed", G_CALLBACK(gtk_popover_popdown), popover);
		g_object_set_data_full(G_OBJECT(popover), "atl-outside-controller", controller, outside_controller_destroy);
		gtk_widget_add_controller(window, controller);
	} else if (!outside_touchable && controller) {
		g_object_set_data(G_OBJECT(popover), "atl-outside-controller", NULL);
	}
}

JNIEXPORT jboolean JNICALL Java_android_widget_PopupWindow_native_1isShowing(JNIEnv *env, jobject this, jlong popover_ptr)
{
	return gtk_widget_get_visible(GTK_WIDGET(_PTR(popover_ptr)));
}

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1dismiss(JNIEnv *env, jobject this, jlong popover_ptr)
{
	gtk_popover_popdown(GTK_POPOVER(_PTR(popover_ptr)));
}

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1update(JNIEnv *env, jobject this, jlong popover_ptr, jlong anchor_ptr, jint x, jint y, jint width, jint height, jint gravity)
{
	GtkPopover *popover = GTK_POPOVER(_PTR(popover_ptr));
	WrapperWidget *anchor = WRAPPER_WIDGET(gtk_widget_get_parent(GTK_WIDGET(_PTR(anchor_ptr))));
	g_object_set_data(G_OBJECT(popover), "atl-content-width", GINT_TO_POINTER(to_popover_size(width) + 1));
	g_object_set_data(G_OBJECT(popover), "atl-content-height", GINT_TO_POINTER(to_popover_size(height) + 1));
	apply_content_size(GTK_WIDGET(popover));
	set_offset(popover, GTK_WIDGET(anchor), x, y, gravity);
	gtk_widget_insert_before(GTK_WIDGET(popover), GTK_WIDGET(anchor), NULL);
	present(env, popover, this);
}

static gboolean unref_popover_on_main(gpointer popover)
{
	g_object_unref(popover);
	return G_SOURCE_REMOVE;
}

JNIEXPORT void JNICALL Java_android_widget_PopupWindow_native_1destructor(JNIEnv *env, jobject this, jlong popover_ptr)
{
	/* PopupWindow.finalize runs on the FinalizerDaemon thread; disposing a GTK widget is
	 * for the main thread only (as in View's destructor) */
	g_main_context_invoke(NULL, unref_popover_on_main, _PTR(popover_ptr));
}
