#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"

#include "WrapperWidget.h"

#include "../generated_headers/android_widget_ScrollView.h"

/* set while Java moves the adjustments, so the change is not reported back */
static gboolean scrolling_from_java = FALSE;

/* GTK scrolled (mouse wheel, touchpad, keyboard, a range change): tell Java,
 * which keeps the position in View's scrollX/scrollY like Android */
static void adjustment_value_changed(GtkAdjustment *adjustment, WrapperWidget *wrapper)
{
	if (scrolling_from_java || !wrapper->jobj)
		return;
	GtkScrolledWindow *scrolled_window = GTK_SCROLLED_WINDOW(wrapper->child);
	JNIEnv *env = get_jni_env();
	J__ScrollView__onGtkScrollChanged(env, wrapper->jobj,
	                                  (jint)gtk_adjustment_get_value(gtk_scrolled_window_get_hadjustment(scrolled_window)),
	                                  (jint)gtk_adjustment_get_value(gtk_scrolled_window_get_vadjustment(scrolled_window)));
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

/* the range grew after Java scrolled (layout came later): move GTK to Java's position */
static void adjustment_changed(GtkAdjustment *adjustment, WrapperWidget *wrapper)
{
	if (!wrapper->jobj)
		return;
	JNIEnv *env = get_jni_env();
	gboolean vertical = adjustment == gtk_scrolled_window_get_vadjustment(GTK_SCROLLED_WINDOW(wrapper->child));
	double wanted = vertical ? J__View__getScrollY(env, wrapper->jobj) : J__View__getScrollX(env, wrapper->jobj);
	if (gtk_adjustment_get_value(adjustment) != wanted) {
		scrolling_from_java = TRUE;
		gtk_adjustment_set_value(adjustment, wanted);
		scrolling_from_java = FALSE;
	}
}

JNIEXPORT jlong JNICALL Java_android_widget_ScrollView_native_1constructor(JNIEnv *env, jobject this, jobject context, jobject attrs)
{
	GtkWidget *wrapper = g_object_ref(wrapper_widget_new());
	GtkWidget *scrolled_window = gtk_scrolled_window_new();
	GtkWidget *viewport = gtk_viewport_new(NULL, NULL);
	gtk_scrollable_set_vscroll_policy(GTK_SCROLLABLE(viewport), GTK_SCROLL_NATURAL);
	wrapper_widget_set_child(WRAPPER_WIDGET(wrapper), scrolled_window);
	gtk_scrolled_window_set_child(GTK_SCROLLED_WINDOW(scrolled_window), viewport);
	gtk_widget_set_name(scrolled_window, "ScrollView");
	/* touch drags and flings are done in Java like on Android (ScrollView.onTouchEvent),
	 * so that the children get taps and the app sees its scroll position */
	gtk_scrolled_window_set_kinetic_scrolling(GTK_SCROLLED_WINDOW(scrolled_window), FALSE);
	GtkAdjustment *hadjustment = gtk_scrolled_window_get_hadjustment(GTK_SCROLLED_WINDOW(scrolled_window));
	GtkAdjustment *vadjustment = gtk_scrolled_window_get_vadjustment(GTK_SCROLLED_WINDOW(scrolled_window));
	g_signal_connect(hadjustment, "value-changed", G_CALLBACK(adjustment_value_changed), wrapper);
	g_signal_connect(vadjustment, "value-changed", G_CALLBACK(adjustment_value_changed), wrapper);
	g_signal_connect(hadjustment, "changed", G_CALLBACK(adjustment_changed), wrapper);
	g_signal_connect(vadjustment, "changed", G_CALLBACK(adjustment_changed), wrapper);
	return _INTPTR(scrolled_window);
}

JNIEXPORT void JNICALL Java_android_widget_ScrollView_native_1scrollTo(JNIEnv *env, jobject this, jlong widget_ptr, jint x, jint y)
{
	GtkScrolledWindow *scrolled_window = _PTR(widget_ptr);
	scrolling_from_java = TRUE;
	gtk_adjustment_set_value(gtk_scrolled_window_get_hadjustment(scrolled_window), x);
	gtk_adjustment_set_value(gtk_scrolled_window_get_vadjustment(scrolled_window), y);
	scrolling_from_java = FALSE;
}

JNIEXPORT void JNICALL Java_android_widget_ScrollView_native_1addView(JNIEnv *env, jobject this, jlong widget_ptr, jlong child_ptr, jint index, jobject params)
{
	GtkScrolledWindow *widget = _PTR(widget_ptr);
	GtkWidget *viewport = gtk_scrolled_window_get_child(widget);
	GtkWidget *child = gtk_widget_get_parent(_PTR(child_ptr));

	gtk_viewport_set_child(GTK_VIEWPORT(viewport), child);
}

JNIEXPORT void JNICALL Java_android_widget_ScrollView_native_1removeView(JNIEnv *env, jobject this, jlong widget_ptr, jlong child_ptr)
{
	GtkScrolledWindow *widget = _PTR(widget_ptr);
	GtkWidget *viewport = gtk_scrolled_window_get_child(widget);

	gtk_viewport_set_child(GTK_VIEWPORT(viewport), NULL);
}
