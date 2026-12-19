#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"

#include "../generated_headers/android_atl_FloatingActionMode.h"

/* The toolbar of an action mode (FloatingActionMode.java): a popover without autohide (a touch
 * elsewhere still reaches the app, which ends the mode) with a row of buttons for the menu's items.
 * Items that do not fit the window's width go into an overflow list behind a "more" button, as in
 * Android's floating toolbar. */

#define MODE_KEY "atl-action-mode"
#define INDEX_KEY "atl-action-item"

static void item_clicked(GtkButton *button, GtkWidget *popover)
{
	jobject this = g_object_get_data(G_OBJECT(popover), MODE_KEY);
	if (!this)
		return;
	int index = GPOINTER_TO_INT(g_object_get_data(G_OBJECT(button), INDEX_KEY));
	JNIEnv *env = get_jni_env();
	J__FloatingActionMode__itemClicked(env, this, index);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

/* the mode builds the toolbar again with the overflow list open or closed: a popover whose
 * content changes size by itself (a revealer) was taken down or not redrawn under ATL, while
 * building it anew and presenting it, as native_show does, works */
static void overflow_clicked(GtkButton *button, GtkWidget *popover)
{
	jobject this = g_object_get_data(G_OBJECT(popover), MODE_KEY);
	if (!this)
		return;
	JNIEnv *env = get_jni_env();
	J__FloatingActionMode__overflowClicked(env, this);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

static void unref_mode(gpointer data)
{
	JNIEnv *env = get_jni_env();
	_UNREF((jobject)data);
}

JNIEXPORT jlong JNICALL Java_android_atl_FloatingActionMode_native_1create(JNIEnv *env, jobject this, jlong view_ptr)
{
	GtkWidget *popover = g_object_ref_sink(gtk_popover_new());
	gtk_widget_set_name(popover, "FloatingActionMode");
	gtk_widget_add_css_class(popover, "menu");
	gtk_popover_set_autohide(GTK_POPOVER(popover), FALSE);
	gtk_popover_set_has_arrow(GTK_POPOVER(popover), FALSE);
	gtk_popover_set_position(GTK_POPOVER(popover), GTK_POS_TOP);
	g_object_set_data_full(G_OBJECT(popover), MODE_KEY, _REF(this), unref_mode);
	/* the view's wrapper is the anchor: its coordinates are the view's */
	GtkWidget *anchor = gtk_widget_get_parent(GTK_WIDGET(_PTR(view_ptr)));
	gtk_widget_insert_before(popover, anchor, NULL);
	return _INTPTR(popover);
}

static GtkWidget *item_button(GtkWidget *popover, const char *title, gboolean enabled, int index)
{
	GtkWidget *button = gtk_button_new_with_label(title);
	gtk_widget_add_css_class(button, "flat");
	gtk_widget_set_sensitive(button, enabled);
	gtk_widget_set_focusable(button, FALSE);
	g_object_set_data(G_OBJECT(button), INDEX_KEY, GINT_TO_POINTER(index));
	g_signal_connect(button, "clicked", G_CALLBACK(item_clicked), popover);
	return button;
}

static int natural_width(GtkWidget *widget)
{
	int natural;
	gtk_widget_measure(widget, GTK_ORIENTATION_HORIZONTAL, -1, NULL, &natural, NULL, NULL);
	return natural;
}

JNIEXPORT void JNICALL Java_android_atl_FloatingActionMode_native_1show(JNIEnv *env, jobject this, jlong popover_ptr, jstring title_jstr,
                                                                        jobjectArray items, jbooleanArray enabled_arr,
                                                                        jint x, jint y, jint width, jint height, jboolean floating,
                                                                        jboolean overflow_open)
{
	GtkPopover *popover = GTK_POPOVER(_PTR(popover_ptr));
	GtkWidget *anchor = gtk_widget_get_parent(GTK_WIDGET(popover));
	if (!anchor)
		return;

	/* the window's width in GTK pixels bounds the row */
	GtkWidget *root = GTK_WIDGET(gtk_widget_get_root(anchor));
	int max_width = (root ? gtk_widget_get_width(root) : 360) - 24;

	GtkWidget *box = gtk_box_new(GTK_ORIENTATION_VERTICAL, 0);
	GtkWidget *row = gtk_box_new(GTK_ORIENTATION_HORIZONTAL, 0);
	gtk_box_append(GTK_BOX(box), row);
	GtkWidget *overflow = NULL;
	int used = 0;

	if (title_jstr) {
		const char *title = (*env)->GetStringUTFChars(env, title_jstr, NULL);
		GtkWidget *label = gtk_label_new(title);
		(*env)->ReleaseStringUTFChars(env, title_jstr, title);
		gtk_label_set_ellipsize(GTK_LABEL(label), PANGO_ELLIPSIZE_END);
		gtk_widget_set_margin_start(label, 8);
		gtk_widget_set_margin_end(label, 8);
		gtk_widget_add_css_class(label, "heading");
		gtk_box_append(GTK_BOX(row), label);
		used += MIN(natural_width(label), max_width / 3);
	}

	int n = (*env)->GetArrayLength(env, items);
	jboolean *enabled = (*env)->GetBooleanArrayElements(env, enabled_arr, NULL);
	/* room for the "more" button, should it be needed */
	GtkWidget *more = gtk_button_new();
	gtk_button_set_icon_name(GTK_BUTTON(more), "view-more-symbolic");
	gtk_widget_add_css_class(more, "flat");
	gtk_widget_set_focusable(more, FALSE);
	int more_width = natural_width(more);
	for (int i = 0; i < n; i++) {
		jstring item_jstr = (*env)->GetObjectArrayElement(env, items, i);
		const char *title = (*env)->GetStringUTFChars(env, item_jstr, NULL);
		GtkWidget *button = item_button(GTK_WIDGET(popover), title, enabled[i], i);
		(*env)->ReleaseStringUTFChars(env, item_jstr, title);
		(*env)->DeleteLocalRef(env, item_jstr);
		int w = natural_width(button);
		int reserve = (i < n - 1) ? more_width : 0;
		if (!overflow && (used + w + reserve <= max_width || used == 0)) {
			gtk_box_append(GTK_BOX(row), button);
			used += w;
			continue;
		}
		if (!overflow) {
			overflow = gtk_box_new(GTK_ORIENTATION_VERTICAL, 0);
			gtk_widget_set_visible(overflow, overflow_open);
			gtk_box_append(GTK_BOX(box), overflow);
			gtk_box_append(GTK_BOX(row), more);
			g_signal_connect(more, "clicked", G_CALLBACK(overflow_clicked), popover);
		}
		gtk_label_set_xalign(GTK_LABEL(gtk_button_get_child(GTK_BUTTON(button))), 0);
		gtk_box_append(GTK_BOX(overflow), button);
	}
	(*env)->ReleaseBooleanArrayElements(env, enabled_arr, enabled, JNI_ABORT);
	if (!overflow) {
		g_object_ref_sink(more);
		g_object_unref(more);
	}

	gtk_popover_set_child(popover, box);
	/* a floating toolbar goes above the content (GTK flips it below when there is no room there);
	 * a primary mode's toolbar along the top of its view */
	if (floating) {
		gtk_popover_set_position(popover, GTK_POS_TOP);
		gtk_popover_set_pointing_to(popover, &(GdkRectangle){.x = x, .y = y, .width = MAX(width, 1), .height = MAX(height, 1)});
	} else {
		gtk_popover_set_position(popover, GTK_POS_BOTTOM);
		gtk_popover_set_pointing_to(popover, &(GdkRectangle){.x = x, .y = y, .width = MAX(width, 1), .height = 1});
	}
	if (!gtk_widget_get_visible(GTK_WIDGET(popover)))
		gtk_popover_popup(popover);
	else
		gtk_popover_present(popover);
}

JNIEXPORT void JNICALL Java_android_atl_FloatingActionMode_native_1hide(JNIEnv *env, jobject this, jlong popover_ptr)
{
	gtk_popover_popdown(GTK_POPOVER(_PTR(popover_ptr)));
}

JNIEXPORT void JNICALL Java_android_atl_FloatingActionMode_native_1destroy(JNIEnv *env, jobject this, jlong popover_ptr)
{
	GtkWidget *popover = GTK_WIDGET(_PTR(popover_ptr));
	gtk_popover_popdown(GTK_POPOVER(popover));
	/* a click handler running now still finds the popover; the mode is gone */
	g_object_set_data(G_OBJECT(popover), MODE_KEY, NULL);
	if (gtk_widget_get_parent(popover))
		gtk_widget_unparent(popover);
	/* finish() may run from one of its buttons' click handlers: let the emission end first */
	g_idle_add_once((GSourceOnceFunc)g_object_unref, popover);
}
