#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"
#include "jni.h"

#include "../generated_headers/android_view_inputmethod_InputMethodManager.h"

static jobject connection;
static GtkWidget *input_widget; /* the client widget of the context; not owned, only compared */
static gboolean input_active; /* between show or restart and hide */

static gboolean char_sequence_is_empty(JNIEnv *env, jobject text)
{
	if ((*env)->ExceptionCheck(env)) {
		atl_callback_exception(env);
		return FALSE;
	}
	if (!text)
		return TRUE;
	jstring string = J__CharSequence__toString(env, text);
	return !string || (*env)->GetStringLength(env, string) == 0;
}

/* Whether a cursor key for the view of widget is one its text cannot follow: Up or Left with the
 * cursor at the start of the text, Down or Right at its end, nothing selected. Android passes such
 * a key on to the focus search (Compose's text fields: consumed only if the selection changed,
 * else the root moves the focus), which is meant for hardware keys. Here cursor keys also come
 * from the on-screen keyboard (Phosh's sends them for a slide on its space bar, several per
 * slide); the field lost the focus, the text input ended and the keyboard closed under the
 * finger. While a view has an input connection, the caller drops these keys. */
gboolean atl_input_cursor_key_at_text_edge(GtkWidget *widget, guint keyval)
{
	gboolean back;

	switch (keyval) {
		case GDK_KEY_Up:
		case GDK_KEY_KP_Up:
		case GDK_KEY_Left:
		case GDK_KEY_KP_Left:
			back = TRUE;
			break;
		case GDK_KEY_Down:
		case GDK_KEY_KP_Down:
		case GDK_KEY_Right:
		case GDK_KEY_KP_Right:
			back = FALSE;
			break;
		default:
			return FALSE;
	}
	if (!input_active || !connection || !input_widget || (widget != input_widget && widget != gtk_widget_get_parent(input_widget)))
		return FALSE;
	JNIEnv *env = get_jni_env();
	if (!char_sequence_is_empty(env, J__InputConnection__getSelectedText(env, connection, 0)))
		return FALSE;
	jobject text = back ? J__InputConnection__getTextBeforeCursor(env, connection, 1, 0)
	                    : J__InputConnection__getTextAfterCursor(env, connection, 1, 0);
	return char_sequence_is_empty(env, text);
}

static void commit_cb(GtkIMContext *context, gchar *str, gpointer user_data)
{
	JNIEnv *env = get_jni_env();
	J__InputConnection__commitText(env, connection, _JSTRING(str), 1);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

static void retrieve_surrounding_cb(GtkIMContext *context, gpointer user_data)
{
	JNIEnv *env = get_jni_env();
	jobject before = J__InputConnection__getTextBeforeCursor(env, connection, 100, 0);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	jobject after = J__InputConnection__getTextAfterCursor(env, connection, 100, 0);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	jstring before_str = before ? J__CharSequence__toString(env, before) : NULL;
	jstring after_str = after ? J__CharSequence__toString(env, after) : NULL;
	const char *before_cstr = before_str ? (*env)->GetStringUTFChars(env, before_str, NULL) : "";
	const char *after_cstr = after_str ? (*env)->GetStringUTFChars(env, after_str, NULL) : "";
	char *text = g_strconcat(before_cstr, after_cstr, NULL);
	int cursor_index = strlen(before_cstr);
	gtk_im_context_set_surrounding_with_selection(context, text, -1, cursor_index, cursor_index);
	g_free(text);
	if (before_str)
		(*env)->ReleaseStringUTFChars(env, before_str, before_cstr);
	if (after_str)
		(*env)->ReleaseStringUTFChars(env, after_str, after_cstr);
}

static void delete_surrounding_cb(GtkIMContext *context, gint offset, gint n_chars, gpointer user_data)
{
	JNIEnv *env = get_jni_env();
	J__InputConnection__deleteSurroundingText(env, connection, -offset, offset + n_chars);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

JNIEXPORT jlong JNICALL Java_android_view_inputmethod_InputMethodManager_nativeInit(JNIEnv *env, jclass class)
{
	GtkIMContext *context = gtk_im_multicontext_new();
	g_signal_connect(context, "commit", G_CALLBACK(commit_cb), NULL);
	g_signal_connect(context, "retrieve-surrounding", G_CALLBACK(retrieve_surrounding_cb), NULL);
	g_signal_connect(context, "delete-surrounding", G_CALLBACK(delete_surrounding_cb), NULL);
	return _INTPTR(context);
}

static gboolean activate_osk(gpointer user_data)
{
	GtkIMContext *context = GTK_IM_CONTEXT(user_data);
	gtk_im_context_focus_in(context);
	gtk_im_context_activate_osk(context, NULL);
	return G_SOURCE_REMOVE;
}

#define TYPE_MASK_CLASS                       0x0000000f
#define TYPE_MASK_VARIATION                   0x00000ff0
#define TYPE_MASK_FLAGS                       0x00fff000

#define TYPE_CLASS_TEXT                       0x00000001
#define TYPE_CLASS_NUMBER                     0x00000002
#define TYPE_CLASS_PHONE                      0x00000003

#define TYPE_NUMBER_VARIATION_PASSWORD        0x00000010

#define TYPE_TEXT_VARIATION_URI               0x00000010
#define TYPE_TEXT_VARIATION_EMAIL_ADDRESS     0x00000020
#define TYPE_TEXT_VARIATION_PERSON_NAME       0x00000060
#define TYPE_TEXT_VARIATION_PASSWORD          0x00000080
#define TYPE_TEXT_VARIATION_VISIBLE_PASSWORD  0x00000090
#define TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS 0x000000d0
#define TYPE_TEXT_VARIATION_WEB_PASSWORD      0x000000e0

#define TYPE_TEXT_FLAG_AUTO_CORRECT           0x00008000
#define TYPE_TEXT_FLAG_AUTO_COMPLETE          0x00010000

static void set_input_type(GtkIMContext *context, jint input_type)
{
	GtkInputPurpose purpose = GTK_INPUT_PURPOSE_FREE_FORM;
	GtkInputHints hints = GTK_INPUT_HINT_NONE;
	switch (input_type & TYPE_MASK_CLASS) {
		case TYPE_CLASS_TEXT:
			switch (input_type & TYPE_MASK_VARIATION) {
				case TYPE_TEXT_VARIATION_URI:
					purpose = GTK_INPUT_PURPOSE_URL;
					break;
				case TYPE_TEXT_VARIATION_EMAIL_ADDRESS:
				case TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS:
					purpose = GTK_INPUT_PURPOSE_EMAIL;
					break;
				case TYPE_TEXT_VARIATION_PERSON_NAME:
					purpose = GTK_INPUT_PURPOSE_NAME;
					break;
				case TYPE_TEXT_VARIATION_PASSWORD:
				case TYPE_TEXT_VARIATION_VISIBLE_PASSWORD:
				case TYPE_TEXT_VARIATION_WEB_PASSWORD:
					purpose = GTK_INPUT_PURPOSE_PASSWORD;
					break;
				default:
					purpose = GTK_INPUT_PURPOSE_FREE_FORM;
					break;
			}
			switch (input_type & TYPE_MASK_FLAGS) {
				case TYPE_TEXT_FLAG_AUTO_CORRECT:
					hints |= GTK_INPUT_HINT_SPELLCHECK;
					break;
				case TYPE_TEXT_FLAG_AUTO_COMPLETE:
					hints |= GTK_INPUT_HINT_WORD_COMPLETION;
					break;
			}
			break;
		case TYPE_CLASS_NUMBER:
			switch (input_type & TYPE_MASK_VARIATION) {
				case TYPE_NUMBER_VARIATION_PASSWORD:
					purpose = GTK_INPUT_PURPOSE_PASSWORD;
					break;
				default:
					purpose = GTK_INPUT_PURPOSE_NUMBER;
					break;
			}
			break;
		case TYPE_CLASS_PHONE:
			purpose = GTK_INPUT_PURPOSE_PHONE;
			break;
		default:
			purpose = GTK_INPUT_PURPOSE_FREE_FORM;
			break;
	}
	g_object_set(G_OBJECT(context), "input-purpose", purpose, "input-hints", hints, NULL);
}

JNIEXPORT jboolean JNICALL Java_android_view_inputmethod_InputMethodManager_nativeShowSoftInput(JNIEnv *env, jobject this, jlong context_ptr, jlong widget_ptr, jobject new_connection, jint input_type)
{
	GtkWidget *widget = GTK_WIDGET(_PTR(widget_ptr));
	GtkIMContext *context = GTK_IM_CONTEXT(_PTR(context_ptr));
	gtk_im_context_set_client_widget(context, widget);
	input_widget = widget;
	input_active = TRUE;
	if (new_connection) {
		set_input_type(context, input_type);
		if (connection)
			_UNREF(connection);
		else // GtkIMContext needs a few Wayland cycles to become functional after setting the initial client widget, so schedule a retry after 10ms.
			g_timeout_add(10, activate_osk, context);
		connection = _REF(new_connection);
	}
	gtk_im_context_focus_in(context);
	return gtk_im_context_activate_osk(context, NULL);
}

/* a new connection for the same view: the keyboard stays as it is (shown or
 * dismissed); the old field's preedit is dropped, not committed into the new one */
JNIEXPORT void JNICALL Java_android_view_inputmethod_InputMethodManager_nativeRestartInput(JNIEnv *env, jobject this, jlong context_ptr, jlong widget_ptr, jobject new_connection, jint input_type)
{
	GtkIMContext *context = GTK_IM_CONTEXT(_PTR(context_ptr));
	gtk_im_context_reset(context);
	gtk_im_context_set_client_widget(context, GTK_WIDGET(_PTR(widget_ptr)));
	input_widget = GTK_WIDGET(_PTR(widget_ptr));
	set_input_type(context, input_type);
	if (connection)
		_UNREF(connection);
	connection = _REF(new_connection);
}

JNIEXPORT void JNICALL Java_android_view_inputmethod_InputMethodManager_nativeHideSoftInput(JNIEnv *env, jobject this, jlong context_ptr)
{
	GtkIMContext *context = GTK_IM_CONTEXT(_PTR(context_ptr));
	gtk_im_context_focus_out(context);
	input_active = FALSE;
}
