#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"

#include "WrapperWidget.h"

#include "../generated_headers/android_widget_EditText.h"

static void changed_cb(GtkEditable *self)
{
	WrapperWidget *wrapper = WRAPPER_WIDGET(gtk_widget_get_parent(GTK_WIDGET(self)));
	JNIEnv *env = get_jni_env();

	const char *text = gtk_editable_get_text(self);
	jobject text_obj = J_new__SpannableStringBuilder(env, _JSTRING(text));
	J__TextView__onWidgetTextChanged(env, wrapper->jobj, text_obj);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

static int chars_to_utf16_index(const char *text, int chars);

/* Typed, pasted or committed text on its way into the field: the app's InputFilters
 * (TextView.setFilters) may change or drop it, as on Android. ING's amount field keeps its
 * cursor position from inside its filter and crashed when the filter was never called. */
static void insert_text_cb(GtkEditable *editable, const char *text, int length, int *position, gpointer data)
{
	GtkWidget *parent = gtk_widget_get_parent(GTK_WIDGET(editable));
	if (!parent || !WRAPPER_IS_WIDGET(parent) || !WRAPPER_WIDGET(parent)->jobj)
		return;
	JNIEnv *env = get_jni_env();
	const char *current = gtk_editable_get_text(editable);
	char *typed = g_strndup(text, length < 0 ? strlen(text) : length);
	int at = chars_to_utf16_index(current, *position);
	jstring current_jstr = _JSTRING(current);
	jstring typed_jstr = _JSTRING(typed);
	g_free(typed);
	jstring out = J__TextView__filterTyped(env, WRAPPER_WIDGET(parent)->jobj, current_jstr, typed_jstr, at, at);
	(*env)->DeleteLocalRef(env, current_jstr);
	(*env)->DeleteLocalRef(env, typed_jstr);
	if ((*env)->ExceptionCheck(env)) {
		atl_callback_exception(env);
		return;
	}
	if (!out)
		return;
	const char *replacement = (*env)->GetStringUTFChars(env, out, NULL);
	g_signal_handlers_block_by_func(editable, insert_text_cb, data);
	if (*replacement)
		gtk_editable_insert_text(editable, replacement, -1, position);
	g_signal_handlers_unblock_by_func(editable, insert_text_cb, data);
	(*env)->ReleaseStringUTFChars(env, out, replacement);
	(*env)->DeleteLocalRef(env, out);
	g_signal_stop_emission_by_name(editable, "insert-text");
}

static void on_activate(GtkText *gtk_text)
{
	WrapperWidget *wrapper = WRAPPER_WIDGET(gtk_widget_get_parent(GTK_WIDGET(gtk_text)));
	JNIEnv *env = get_jni_env();

	J__TextView__onEditorAction(env, wrapper->jobj, 0);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

/* Up and Down in the one line GtkText shows: to the start and to the end of the text, with Shift
 * selecting, as AOSP's ArrowKeyMovementMethod does on the first and on the last line. GtkText binds
 * neither key, so GTK moved the focus to another widget instead; with that the text input ended
 * and the on-screen keyboard closed (Phosh's keyboard sends these keys for a vertical slide on its
 * space bar).
 * QUIRK: at the start (Up) or the end (Down) Android lets the key go on to the focus search; here
 * it stays in the field, as leaving the field would close the keyboard. Tab still moves the focus. */
static gboolean on_text_key_pressed(GtkEventControllerKey *controller, guint keyval, guint keycode, GdkModifierType state, GtkText *gtk_text)
{
	gboolean up = keyval == GDK_KEY_Up || keyval == GDK_KEY_KP_Up;
	gboolean down = keyval == GDK_KEY_Down || keyval == GDK_KEY_KP_Down;
	int start, end;

	if ((!up && !down) || (state & (GDK_CONTROL_MASK | GDK_ALT_MASK)))
		return FALSE;
	if (state & GDK_SHIFT_MASK) {
		/* the selection's fixed end is the one the cursor is not at */
		int cursor = gtk_editable_get_position(GTK_EDITABLE(gtk_text));
		gtk_editable_get_selection_bounds(GTK_EDITABLE(gtk_text), &start, &end);
		gtk_editable_select_region(GTK_EDITABLE(gtk_text), cursor == start ? end : start, up ? 0 : -1);
	} else {
		gtk_editable_set_position(GTK_EDITABLE(gtk_text), up ? 0 : -1);
	}
	return TRUE;
}

JNIEXPORT jlong JNICALL Java_android_widget_EditText_native_1constructor(JNIEnv *env, jobject this, jobject context, jobject attrs)
{
	GtkWidget *wrapper = g_object_ref(wrapper_widget_new());
	GtkWidget *gtk_text = gtk_text_new();
	wrapper_widget_set_child(WRAPPER_WIDGET(wrapper), gtk_text);
	wrapper_widget_set_jobject(WRAPPER_WIDGET(wrapper), env, this);
	wrapper_widget_register_invalidation_listener(WRAPPER_WIDGET(wrapper));
	g_signal_connect(gtk_text, "changed", G_CALLBACK(changed_cb), NULL);
	g_signal_connect(gtk_text, "insert-text", G_CALLBACK(insert_text_cb), NULL);
	g_signal_connect(gtk_text, "activate", G_CALLBACK(on_activate), NULL);
	GtkEventController *keys = gtk_event_controller_key_new();
	g_signal_connect(keys, "key-pressed", G_CALLBACK(on_text_key_pressed), gtk_text);
	gtk_widget_add_controller(gtk_text, keys);
	return _INTPTR(gtk_text);
}

JNIEXPORT jstring JNICALL Java_android_widget_EditText_native_1getText(JNIEnv *env, jobject this, jlong widget_ptr)
{
	GtkText *gtk_text = GTK_TEXT(_PTR(widget_ptr));
	const char *text = gtk_entry_buffer_get_text(gtk_text_get_buffer(gtk_text));
	return _JSTRING(text);
}

JNIEXPORT void JNICALL Java_android_widget_EditText_native_1setText(JNIEnv *env, jobject this, jlong widget_ptr, jstring text_jstr)
{
	const char *gtk_text = (*env)->GetStringUTFChars(env, text_jstr, NULL);
	jsize length = (*env)->GetStringUTFLength(env, text_jstr);
	gtk_entry_buffer_set_text(gtk_text_get_buffer(GTK_TEXT(_PTR(widget_ptr))), gtk_text, length);
	(*env)->ReleaseStringUTFChars(env, text_jstr, gtk_text);
}

JNIEXPORT void JNICALL Java_android_widget_EditText_native_1setHint(JNIEnv *env, jobject this, jlong widget_ptr, jstring text_jstr)
{
	const char *text = (*env)->GetStringUTFChars(env, text_jstr, NULL);
	gtk_text_set_placeholder_text(GTK_TEXT(_PTR(widget_ptr)), text);
	(*env)->ReleaseStringUTFChars(env, text_jstr, text);
}

JNIEXPORT jstring JNICALL Java_android_widget_EditText_native_1getHint(JNIEnv *env, jobject this, jlong widget_ptr)
{
	GtkText *gtk_text = GTK_TEXT(_PTR(widget_ptr));
	const char *text = gtk_text_get_placeholder_text(gtk_text);
	return _JSTRING(text);
}

JNIEXPORT void JNICALL Java_android_widget_EditText_native_1setInputKind(JNIEnv *env, jobject this, jlong widget_ptr, jboolean visible, jint input_type)
{
	GtkText *gtk_text = GTK_TEXT(_PTR(widget_ptr));
	GtkInputPurpose purpose = GTK_INPUT_PURPOSE_FREE_FORM;
	int variation = input_type & 0xff0; // InputType.TYPE_MASK_VARIATION

	gtk_text_set_visibility(gtk_text, visible);
	switch (input_type & 0xf) { // InputType.TYPE_MASK_CLASS
		case 1: // text
			if (variation == 0x10)
				purpose = GTK_INPUT_PURPOSE_URL;
			else if (variation == 0x20 || variation == 0xd0)
				purpose = GTK_INPUT_PURPOSE_EMAIL;
			break;
		case 2: // number
			purpose = visible ? GTK_INPUT_PURPOSE_NUMBER : GTK_INPUT_PURPOSE_PIN;
			break;
		case 3: // phone
			purpose = GTK_INPUT_PURPOSE_PHONE;
			break;
	}
	if (!visible && purpose != GTK_INPUT_PURPOSE_PIN)
		purpose = GTK_INPUT_PURPOSE_PASSWORD;
	gtk_text_set_input_purpose(gtk_text, purpose);
}

JNIEXPORT void JNICALL Java_android_widget_EditText_native_1setTextSize(JNIEnv *env, jobject this, jlong widget_ptr, jfloat size)
{
	GtkText *gtk_text = GTK_TEXT(_PTR(widget_ptr));
	PangoAttrList *old_attrs = gtk_text_get_attributes(gtk_text);
	PangoAttrList *attrs = old_attrs ? pango_attr_list_copy(old_attrs) : pango_attr_list_new();
	pango_attr_list_change(attrs, pango_attr_size_new_absolute(size * PANGO_SCALE)); // pixels, as TextView
	gtk_text_set_attributes(gtk_text, attrs); // also used for the placeholder (hint)
	pango_attr_list_unref(attrs);
}

/* Java indices count UTF-16 code units, GtkEditable positions count characters */
static int utf16_index_to_chars(const char *text, int index)
{
	int chars = 0;
	for (const char *p = text; *p && index > 0; p = g_utf8_next_char(p), chars++)
		index -= g_utf8_get_char(p) > 0xffff ? 2 : 1;
	return chars;
}

static int chars_to_utf16_index(const char *text, int chars)
{
	int index = 0;
	for (const char *p = text; *p && chars > 0; p = g_utf8_next_char(p), chars--)
		index += g_utf8_get_char(p) > 0xffff ? 2 : 1;
	return index;
}

JNIEXPORT void JNICALL Java_android_widget_EditText_native_1setSelection(JNIEnv *env, jobject this, jlong widget_ptr, jint start, jint end)
{
	GtkEditable *editable = GTK_EDITABLE(_PTR(widget_ptr));
	const char *text = gtk_editable_get_text(editable);
	/* the cursor is at the second position, as Android's selection end */
	gtk_editable_select_region(editable, utf16_index_to_chars(text, start), utf16_index_to_chars(text, end));
}

JNIEXPORT jint JNICALL Java_android_widget_EditText_native_1getSelectionBound(JNIEnv *env, jobject this, jlong widget_ptr, jboolean end)
{
	GtkEditable *editable = GTK_EDITABLE(_PTR(widget_ptr));
	int bounds[2];
	gtk_editable_get_selection_bounds(editable, &bounds[0], &bounds[1]);
	return chars_to_utf16_index(gtk_editable_get_text(editable), bounds[end ? 1 : 0]);
}
