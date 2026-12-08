#include <gtk/gtk.h>
#include <string.h>

#include "../util.h"
#include "WrapperWidget.h"

#include "../generated_headers/android_widget_CompoundButton.h"
#include "jni.h"

static void on_checked_state_changed(GObject *self, GParamSpec *pspec, WrapperWidget *wrapper)
{
	J__View__refreshDrawableState(get_jni_env(), wrapper->jobj);
}

JNIEXPORT jlong JNICALL Java_android_widget_CompoundButton_native_1constructor(JNIEnv *env, jobject this, jobject context, jobject attrs)
{
	GtkWidget *wrapper = g_object_ref(wrapper_widget_new());
	GtkWidget *box = gtk_box_new(GTK_ORIENTATION_HORIZONTAL, 0);
	GtkWidget *label = gtk_label_new("");
	gtk_widget_set_hexpand(label, TRUE);
	gtk_widget_set_halign(label, GTK_ALIGN_START);
	gtk_box_append(GTK_BOX(box), label);
	GtkWidget *switcher = gtk_switch_new();
	gtk_box_append(GTK_BOX(box), switcher);
	wrapper_widget_set_child(WRAPPER_WIDGET(wrapper), box);
	wrapper_widget_zoom_gtk_child(WRAPPER_WIDGET(wrapper));
	wrapper_widget_set_jobject(WRAPPER_WIDGET(wrapper), env, this);
	g_signal_connect(switcher, "notify::active", G_CALLBACK(on_checked_state_changed), wrapper);
	return _INTPTR(box);
}

JNIEXPORT void JNICALL Java_android_widget_CompoundButton_setChecked(JNIEnv *env, jobject this, jboolean checked)
{
	gtk_switch_set_active(GTK_SWITCH(gtk_widget_get_last_child(_PTR(_GET_LONG_FIELD(this, "widget")))), checked);
}

JNIEXPORT jboolean JNICALL Java_android_widget_CompoundButton_isChecked(JNIEnv *env, jobject this)
{
	return gtk_switch_get_active(GTK_SWITCH(gtk_widget_get_last_child(_PTR(_GET_LONG_FIELD(this, "widget")))));
}

static gboolean on_state_set(GtkSwitch *self, gboolean state, jobject listener)
{
	JNIEnv *env = get_jni_env();
	WrapperWidget *wrapper = WRAPPER_WIDGET(gtk_widget_get_parent(gtk_widget_get_parent(GTK_WIDGET(self))));
	J__CompoundButton__OnCheckedChangeListener__onCheckedChanged(env, listener, wrapper->jobj, state);
	return FALSE;
}

JNIEXPORT void JNICALL Java_android_widget_CompoundButton_setOnCheckedChangeListener(JNIEnv *env, jobject this, jobject listener)
{
	GtkSwitch *switcher = GTK_SWITCH(gtk_widget_get_last_child(_PTR(_GET_LONG_FIELD(this, "widget"))));

	g_signal_handlers_disconnect_matched(switcher, G_SIGNAL_MATCH_FUNC, 0, 0, NULL, on_state_set, NULL);

	if (listener) {
		g_signal_connect(switcher, "state-set", G_CALLBACK(on_state_set), _REF(listener));
	}
}

static gboolean gtk_click_idle(gpointer data)
{
	WrapperWidget *wrapper = data;
	JNIEnv *env = get_jni_env();
	if (wrapper->jobj) {
		J__CompoundButton__onGtkClick(env, wrapper->jobj);
		if ((*env)->ExceptionCheck(env))
			atl_callback_exception(env);
	}
	g_object_unref(wrapper);
	return G_SOURCE_REMOVE;
}

/* watches clicks in the capture phase without claiming them, so the GTK check button or switch
 * still toggles itself; the click listener runs after that, as on Android */
static void on_gtk_click_released(GtkGestureClick *gesture, int n_press, double x, double y, gpointer user_data)
{
	GtkWidget *widget = gtk_event_controller_get_widget(GTK_EVENT_CONTROLLER(gesture));
	if (!gtk_widget_contains(widget, x, y))
		return;
	g_idle_add(gtk_click_idle, g_object_ref(gtk_widget_get_parent(widget)));
}

/* CheckBox and RadioButton are a GtkCheckButton, the others a box with a GtkSwitch */
JNIEXPORT void JNICALL Java_android_widget_CompoundButton_nativeSetOnClickListener(JNIEnv *env, jobject this, jlong widget_ptr)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	if (g_object_get_data(G_OBJECT(widget), "atl-compound-click"))
		return;
	wrapper_widget_consume_touch_events(WRAPPER_WIDGET(gtk_widget_get_parent(widget)));
	GtkGesture *gesture = gtk_gesture_click_new();
	gtk_event_controller_set_propagation_phase(GTK_EVENT_CONTROLLER(gesture), GTK_PHASE_CAPTURE);
	g_signal_connect(gesture, "released", G_CALLBACK(on_gtk_click_released), NULL);
	gtk_widget_add_controller(widget, GTK_EVENT_CONTROLLER(gesture));
	g_object_set_data(G_OBJECT(widget), "atl-compound-click", gesture);
}

JNIEXPORT void JNICALL Java_android_widget_CompoundButton_native_1setText(JNIEnv *env, jobject this, jlong widget_ptr, jstring text)
{
	GtkLabel *label = GTK_LABEL(gtk_widget_get_first_child(_PTR(widget_ptr)));
	const char *nativeText = (*env)->GetStringUTFChars(env, text, NULL);
	gtk_label_set_text(label, nativeText);
	(*env)->ReleaseStringUTFChars(env, text, nativeText);
}

/* CheckBox and RadioButton are GtkCheckButtons. Each tint becomes a CSS class with a rule for the
 * indicator child ("check" or "radio"), added once to a display-wide provider (a Switch has no
 * indicator and keeps GTK's look) */
JNIEXPORT void JNICALL Java_android_widget_CompoundButton_native_1setButtonTint(JNIEnv *env, jobject this, jlong widget_ptr, jint checked, jint unchecked)
{
	static GtkCssProvider *provider = NULL;
	static GString *rules = NULL;
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	if (!GTK_IS_CHECK_BUTTON(widget))
		return;
	if (!provider) {
		provider = gtk_css_provider_new();
		rules = g_string_new(NULL);
		gtk_style_context_add_provider_for_display(gtk_widget_get_display(widget), GTK_STYLE_PROVIDER(provider), GTK_STYLE_PROVIDER_PRIORITY_APPLICATION);
	}
	char *class_name = g_strdup_printf("ATL-button-tint-%08x-%08x", (guint32)checked, (guint32)unchecked);
	char *selector = g_strdup_printf(".%s ", class_name);
	if (!strstr(rules->str, selector)) {
		/* #rrggbbaa, no floats: printf would follow the locale's decimal separator. The theme
		 * colours the indicator with a background image, so the shorthand is needed */
		for (int i = 0; i < 2; i++) {
			const char *node = i ? "radio" : "check";
			g_string_append_printf(rules,
			    ".%s > %s:checked { background: #%06x%02x; border-color: #%06x%02x; color: white; box-shadow: none; }\n"
			    ".%s > %s:not(:checked) { background: transparent; border-color: #%06x%02x; box-shadow: none; }\n",
			    class_name, node, checked & 0xffffff, (guint32)checked >> 24, checked & 0xffffff, (guint32)checked >> 24,
			    class_name, node, unchecked & 0xffffff, (guint32)unchecked >> 24);
		}
		gtk_css_provider_load_from_string(provider, rules->str);
	}
	char *old_class = g_object_get_data(G_OBJECT(widget), "tint_class");
	if (old_class)
		gtk_widget_remove_css_class(widget, old_class);
	gtk_widget_add_css_class(widget, class_name);
	g_object_set_data_full(G_OBJECT(widget), "tint_class", class_name, g_free);
	g_free(selector);
}

/* the generic CompoundButton is a box with a label and a GtkSwitch; a subclass drawing itself only
 * keeps the (hidden) switch for its checked state */
JNIEXPORT void JNICALL Java_android_widget_CompoundButton_native_1hideButton(JNIEnv *env, jobject this, jlong widget_ptr)
{
	GtkWidget *box = GTK_WIDGET(_PTR(widget_ptr));
	for (GtkWidget *child = gtk_widget_get_first_child(box); child; child = gtk_widget_get_next_sibling(child))
		gtk_widget_set_visible(child, FALSE);
}

/* an app's icon instead of the GtkCheckButton's indicator; paintable 0 brings the indicator back */
JNIEXPORT void JNICALL Java_android_widget_CompoundButton_native_1setButtonDrawable(JNIEnv *env, jobject this, jlong widget_ptr, jlong paintable_ptr)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	if (!GTK_IS_CHECK_BUTTON(widget))
		return;
	GdkPaintable *paintable = _PTR(paintable_ptr);
	GtkWidget *picture = g_object_get_data(G_OBJECT(widget), "button_picture");
	for (GtkWidget *child = gtk_widget_get_first_child(widget); child; child = gtk_widget_get_next_sibling(child)) {
		const char *name = gtk_widget_get_css_name(child);
		if (!strcmp(name, "check") || !strcmp(name, "radio"))
			gtk_widget_set_visible(child, paintable == NULL);
	}
	if (!paintable) {
		if (picture)
			gtk_widget_set_visible(picture, FALSE);
		return;
	}
	if (!picture) {
		picture = gtk_picture_new();
		gtk_picture_set_content_fit(GTK_PICTURE(picture), GTK_CONTENT_FIT_SCALE_DOWN);
		gtk_widget_set_hexpand(picture, TRUE);
		gtk_widget_set_halign(picture, GTK_ALIGN_CENTER);
		gtk_widget_set_valign(picture, GTK_ALIGN_CENTER);
		gtk_widget_insert_after(picture, widget, NULL);
		g_object_set_data(G_OBJECT(widget), "button_picture", picture);
	}
	gtk_picture_set_paintable(GTK_PICTURE(picture), paintable);
	gtk_widget_set_visible(picture, TRUE);
}
