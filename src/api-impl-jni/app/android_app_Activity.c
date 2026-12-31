#include <gtk/gtk.h>
#include <libportal/portal.h>

#include <jni.h>
#include <string.h>

#include "../defines.h"
#include "../util.h"
#include "../generated_headers/android_app_Activity.h"
#include "../../main-executable/back_button.h"
#include "android_app_Activity.h"
#include "../widgets/atl_rotate_box.h"
#include "dialog.h"

extern GtkWindow *window;

static GList *activity_backlog = NULL;
static jobject activity_current = NULL;

static GtkWidget *get_decor_view(JNIEnv *env, jobject activity)
{
	jobject window_jobj = _GET_OBJ_FIELD(activity, "window", "Landroid/view/Window;");
	jobject decor_view_jobj = _GET_OBJ_FIELD(window_jobj, "decorView", "Landroid/view/ViewGroup;");
	GtkWidget *decor_view = GTK_WIDGET(_PTR(_GET_LONG_FIELD(decor_view_jobj, "widget")));
	return gtk_widget_get_parent(decor_view);
}

static void activity_close(JNIEnv *env, jobject activity)
{
	// in case some exception was left unhandled in native code, print it here so we don't confuse it with an exception thrown by onDestroy
	if ((*env)->ExceptionCheck(env)) {
		fprintf(stderr, "activity.onDestroy: seems there was a pending exception... :");
		atl_callback_exception(env);
	}

	GtkWidget *decor_view = get_decor_view(env, activity);
	GtkStack *stack = GTK_STACK(g_object_get_data(G_OBJECT(window), "activity-stack"));
	gtk_stack_remove(stack, decor_view);
	atl_queue_render(GTK_WIDGET(stack));

	/* -- run the activity's onDestroy -- */
	J__Activity__performDestroy(env, activity);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

static void activity_unfocus(JNIEnv *env, jobject activity)
{
	if (!_GET_BOOL_FIELD(activity, "paused")) {
		J__Activity__performPause(env, activity);
		if ((*env)->ExceptionCheck(env))
			atl_callback_exception(env);
	}

	J__Activity__performStop(env, activity);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);

	J__Activity__onWindowFocusChanged(env, activity, false);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

static void activity_focus(JNIEnv *env, jobject activity)
{
	if (_GET_BOOL_FIELD(activity, "finishing"))
		return;

	J__Activity__performStart(env, activity);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	if (_GET_BOOL_FIELD(activity, "finishing"))
		return;

	GtkWidget *decor_view = get_decor_view(env, activity);
	GtkStack *stack = GTK_STACK(g_object_get_data(G_OBJECT(window), "activity-stack"));
	gtk_stack_set_visible_child(stack, decor_view);
	atl_queue_render(GTK_WIDGET(stack));

	J__Activity__performResume(env, activity);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	if (_GET_BOOL_FIELD(activity, "finishing"))
		return;

	J__Activity__performPostResume(env, activity);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	if (_GET_BOOL_FIELD(activity, "finishing"))
		return;

	J__Activity__onWindowFocusChanged(env, activity, true);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
}

static void activity_update_current(JNIEnv *env)
{
	jobject activity_new = activity_backlog ? g_list_first(activity_backlog)->data : NULL;

	if (activity_current != activity_new) {
		if (activity_current)
			activity_unfocus(env, activity_current);
		activity_current = NULL;

		if (activity_new)
			activity_focus(env, activity_new);
		if (activity_new && _GET_BOOL_FIELD(activity_new, "finishing"))
			return;

		activity_current = activity_new;
	}

	if (activity_current != NULL) {
		jclass current_activity_class = (*env)->GetObjectClass(env, activity_current);
		jmethodID current_activity_on_back_pressed_method_id = (*env)->GetMethodID(env, current_activity_class, "onBackPressed", "()V");
		if ((*env)->ExceptionCheck(env))
			atl_callback_exception(env);

		if (g_list_length(activity_backlog) > 1 || _CACHED_METHOD(Activity__onBackPressed) != current_activity_on_back_pressed_method_id) {
			back_button_set_sensitive(true);
		} else {
			back_button_set_sensitive(false);
		}
	}
}

void activity_window_ready(void)
{
	JNIEnv *env = get_jni_env();

	for (GList *l = activity_backlog; l != NULL; l = l->next) {
		J__Activity__onWindowFocusChanged(env, l->data, true);
		if ((*env)->ExceptionCheck(env))
			atl_callback_exception(env);
	}
}

void current_activity_back_pressed(void)
{
	JNIEnv *env = get_jni_env();

	/* a showing dialog gets the back press first, like on Android */
	GtkWidget *dialog = atl_dialog_get_top();
	if (dialog) {
		jobject dialog_jobj = g_object_get_data(G_OBJECT(dialog), "dialog-jobject");
		jmethodID on_back_pressed = _METHOD(_CLASS(dialog_jobj), "onBackPressed", "()V");
		(*env)->CallVoidMethod(env, dialog_jobj, on_back_pressed);
		if ((*env)->ExceptionCheck(env))
			atl_callback_exception(env);
		return;
	}

	jclass current_activity_class = (*env)->GetObjectClass(env, activity_current);
	jmethodID current_activity_on_back_pressed_method_id = (*env)->GetMethodID(env, current_activity_class, "onBackPressed", "()V");
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);

	// Either a new activity was added to the backlog or the current activity's onBackPressed method was changed
	if (g_list_length(activity_backlog) > 1 || _CACHED_METHOD(Activity__onBackPressed) != current_activity_on_back_pressed_method_id) {
		J__Activity__onBackPressed(env, activity_current);
		if ((*env)->ExceptionCheck(env))
			atl_callback_exception(env);
	} else {
		back_button_set_sensitive(false);
	}
}

gboolean activity_backlog_empty(void)
{
	return activity_backlog == NULL;
}

#define KEYCODE_BACK 4

/* whether a back press would do something: a dialog shows, an activity is
 * below the current one, or the current one handles back or keys itself */
gboolean current_activity_back_available(void)
{
	JNIEnv *env = get_jni_env();

	if (atl_dialog_get_top())
		return TRUE;
	if (!activity_current)
		return FALSE;
	if (g_list_length(activity_backlog) > 1)
		return TRUE;
	jclass class = (*env)->GetObjectClass(env, activity_current);
	jclass activity_class = (*env)->FindClass(env, "android/app/Activity");
	static const char *const methods[][2] = {
		{"onBackPressed", "()V"},
		{"dispatchKeyEvent", "(Landroid/view/KeyEvent;)Z"},
		{"onKeyDown", "(ILandroid/view/KeyEvent;)Z"},
		{"onKeyUp", "(ILandroid/view/KeyEvent;)Z"},
	};
	gboolean overridden = FALSE;
	for (int i = 0; i < G_N_ELEMENTS(methods) && !overridden; i++)
		overridden = (*env)->GetMethodID(env, class, methods[i][0], methods[i][1]) != (*env)->GetMethodID(env, activity_class, methods[i][0], methods[i][1]);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	(*env)->DeleteLocalRef(env, activity_class);
	(*env)->DeleteLocalRef(env, class);
	return overridden;
}

/* KEYCODE_BACK down or up (action 0 or 1) from a key or the edge gesture,
 * like Android: the top dialog gets it first, else the current activity's
 * dispatchKeyEvent, whose default ends in onKeyUp -> onBackPressed.
 * Returns whether the app consumed it. */
gboolean current_activity_back_key(int action)
{
	JNIEnv *env = get_jni_env();
	GtkWidget *dialog = atl_dialog_get_top();
	jobject target = dialog ? g_object_get_data(G_OBJECT(dialog), "dialog-jobject") : activity_current;

	if (!target)
		return FALSE;
	jobject key_event = J_new__KeyEvent(env, (jlong)0, (jlong)0, action, KEYCODE_BACK, 0, 0);
	jmethodID dispatch = _METHOD(_CLASS(target), "dispatchKeyEvent", "(Landroid/view/KeyEvent;)Z");
	gboolean ret = (*env)->CallBooleanMethod(env, target, dispatch, key_event);
	if ((*env)->ExceptionCheck(env)) {
		atl_callback_exception(env);
		ret = FALSE;
	}
	(*env)->DeleteLocalRef(env, key_event);
	return ret;
}

void activity_close_all(void)
{
	GList *activities, *l;
	JNIEnv *env = get_jni_env();
	// local backup of the backlog
	activities = activity_backlog;
	// deactivate all activities
	activity_backlog = NULL;
	activity_update_current(env);
	// destroy all activities
	for (l = activities; l != NULL; l = l->next) {
		activity_close(env, l->data);
		_UNREF(l->data);
	}
	g_list_free(activities);
}

/* set under --instrument: as on Android, finishing the last activity does not end the process,
 * the instrumentation does (a test's tearDown() finishes its activity before the next test) */
gboolean atl_instrumentation_running;

static gboolean delayed_close_window(gpointer window)
{
	if (activity_backlog == NULL && !atl_instrumentation_running && GTK_IS_WINDOW(window))
		gtk_window_close(GTK_WINDOW(window));
	return G_SOURCE_REMOVE;
}

void activity_start(JNIEnv *env, jobject activity_object)
{
	if (activity_current)
		activity_unfocus(env, activity_current);
	activity_current = NULL;
	/* -- run the activity's onCreate -- */
	J__Activity__performCreate(env, activity_object, NULL);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);

	if (_GET_BOOL_FIELD(activity_object, "finishing")) { // finish() was called before the activity was created
		return;
	}

	J__Activity__onPostCreate(env, activity_object, NULL);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);

	activity_backlog = g_list_prepend(activity_backlog, _REF(activity_object));

	GtkWidget *decor_view = get_decor_view(env, activity_object);
	GtkStack *stack = GTK_STACK(g_object_get_data(G_OBJECT(window), "activity-stack"));
	gtk_stack_add_child(stack, decor_view);

	activity_update_current(env);
}

JNIEXPORT void JNICALL Java_android_app_Activity_nativeFinish(JNIEnv *env, jobject this, jlong window)
{
	GList *l;
	jobject removed_activity = NULL;
	for (l = activity_backlog; l != NULL; l = l->next) {
		if ((*env)->IsSameObject(env, this, l->data)) {
			removed_activity = l->data;
			activity_backlog = g_list_delete_link(activity_backlog, l);
			break;
		}
	}
	activity_update_current(env);
	if (removed_activity) {
		activity_close(env, removed_activity);
		_UNREF(removed_activity);
	}
	if (activity_backlog == NULL && window)
		g_idle_add(delayed_close_window, _PTR(window));
}

JNIEXPORT void JNICALL Java_android_app_Activity_nativeStartActivity(JNIEnv *env, jclass class, jobject activity)
{
	activity_start(env, activity);
}

JNIEXPORT jboolean JNICALL Java_android_app_Activity_nativeResumeActivity(JNIEnv *env, jclass class, jclass activity_class, jobject intent)
{
	GList *l;
	GList *activities_to_close = NULL;
	jboolean found = JNI_FALSE;
	for (l = activity_backlog; l != NULL; l = l->next) {
		if ((*env)->IsSameObject(env, activity_class, _CLASS(l->data))) {
			if (l != activity_backlog) {
				activities_to_close = activity_backlog;
				activity_backlog = l;
				l->prev->next = NULL;
				l->prev = NULL;
			}

			/* like Android, an activity never gets a new intent while resumed: onPause, onNewIntent,
			 * onResume. Login libraries read the browser's redirect in onResume, so DB Navigator
			 * waited forever with only onNewIntent. One below others is resumed by
			 * activity_update_current. */
			gboolean resumed = (*env)->IsSameObject(env, l->data, activity_current) && !_GET_BOOL_FIELD(l->data, "paused");
			if (resumed) {
				J__Activity__performPause(env, l->data);
				if ((*env)->ExceptionCheck(env))
					(*env)->ExceptionDescribe(env);
			}

			/* -- run the activity's onNewIntent -- */
			J__Activity__onNewIntent(env, l->data, intent);
			if ((*env)->ExceptionCheck(env))
				(*env)->ExceptionDescribe(env);

			if (resumed && !_GET_BOOL_FIELD(l->data, "finishing")) {
				J__Activity__performResume(env, l->data);
				if ((*env)->ExceptionCheck(env))
					(*env)->ExceptionDescribe(env);
				J__Activity__performPostResume(env, l->data);
				if ((*env)->ExceptionCheck(env))
					(*env)->ExceptionDescribe(env);
			}
			found = JNI_TRUE;
			break;
		}
	}
	activity_update_current(env);

	for (l = activities_to_close; l != NULL; l = l->next) {
		activity_close(env, l->data);
		_UNREF(l->data);
	}
	g_list_free(activities_to_close);

	return found;
}

JNIEXPORT void JNICALL Java_android_app_Activity_nativeOpenURI(JNIEnv *env, jclass class, jstring uriString)
{
	static XdpPortal *portal = NULL;
	if (!portal) {
		portal = xdp_portal_new();
	}

	const char *uri = (*env)->GetStringUTFChars(env, uriString, NULL);
	xdp_portal_open_uri(portal, NULL, uri, XDP_OPEN_URI_FLAG_NONE, NULL, NULL, NULL);
	(*env)->ReleaseStringUTFChars(env, uriString, uri);
}

extern GtkWindow *window; // TODO: get this in a better way

struct filechooser_callback_data {
	jobject activity;
	jint request_code;
	jint action;
	gboolean multiple;
};

static void file_dialog_callback(GObject *source_object, GAsyncResult *res, gpointer data)
{
	struct filechooser_callback_data *d = data;
	GtkFileDialog *dialog = GTK_FILE_DIALOG(source_object);
	GFile *(*const finish_functions[])(GtkFileDialog *, GAsyncResult *, GError **) = {
		gtk_file_dialog_open_finish,
		gtk_file_dialog_save_finish,
		gtk_file_dialog_select_folder_finish,
	};
	JNIEnv *env = get_jni_env();

	/* the paths of the picked files; in a Flatpak they are in the document portal */
	GPtrArray *paths = g_ptr_array_new_with_free_func(g_free);
	if (d->multiple) {
		GListModel *files = gtk_file_dialog_open_multiple_finish(dialog, res, NULL);
		for (guint i = 0; files && i < g_list_model_get_n_items(files); i++) {
			GFile *file = g_list_model_get_item(files, i);
			char *path = g_file_get_path(file);
			if (path)
				g_ptr_array_add(paths, path);
			g_object_unref(file);
		}
		g_clear_object(&files);
	} else {
		GFile *file = finish_functions[d->action](dialog, res, NULL);
		char *path = file ? g_file_get_path(file) : NULL;
		if (path)
			g_ptr_array_add(paths, path);
		g_clear_object(&file);
	}

	jobjectArray array = NULL;
	if (paths->len) {
		array = (*env)->NewObjectArray(env, paths->len, (*env)->FindClass(env, "java/lang/String"), NULL);
		for (guint i = 0; i < paths->len; i++) {
			jstring path = _JSTRING(g_ptr_array_index(paths, i));
			(*env)->SetObjectArrayElement(env, array, i, path);
			(*env)->DeleteLocalRef(env, path);
		}
	}
	J__Activity__fileChooserResultCallback(env, d->activity, d->request_code, d->action, array);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	if (array)
		(*env)->DeleteLocalRef(env, array);
	g_ptr_array_unref(paths);
	_UNREF(d->activity);
	g_object_unref(dialog);
	free(d);
}

JNIEXPORT void JNICALL Java_android_app_Activity_nativeFileChooser(JNIEnv *env, jobject this, jint action, jobjectArray mime_types, jstring initial_name_jstring, jboolean multiple, jint request_code)
{
	const char *chooser_title = ((char *[]){"Open File", "Save File", "Select Folder"})[action];
	GtkFileDialog *dialog = gtk_file_dialog_new();
	gtk_file_dialog_set_title(GTK_FILE_DIALOG(dialog), multiple ? "Open Files" : chooser_title);

	/* EXTRA_MIME_TYPES or the intent's type ("image/*" works as a GTK MIME pattern); none: all files */
	if (mime_types && (*env)->GetArrayLength(env, mime_types) > 0) {
		GtkFileFilter *filter = gtk_file_filter_new();
		GString *name = g_string_new("");
		for (int i = 0; i < (*env)->GetArrayLength(env, mime_types); i++) {
			jstring type_jstring = (*env)->GetObjectArrayElement(env, mime_types, i);
			const char *type = (*env)->GetStringUTFChars(env, type_jstring, NULL);
			gtk_file_filter_add_mime_type(filter, type);
			g_string_append_printf(name, "%s%s", i ? ", " : "", type);
			(*env)->ReleaseStringUTFChars(env, type_jstring, type);
			(*env)->DeleteLocalRef(env, type_jstring);
		}
		gtk_file_filter_set_name(filter, name->str);
		g_string_free(name, TRUE);
		GListStore *filters = g_list_store_new(GTK_TYPE_FILE_FILTER);
		g_list_store_append(filters, filter);
		gtk_file_dialog_set_filters(GTK_FILE_DIALOG(dialog), G_LIST_MODEL(filters));
		gtk_file_dialog_set_default_filter(GTK_FILE_DIALOG(dialog), filter);
		g_object_unref(filters);
		g_object_unref(filter);
	}
	const char *initial_name = initial_name_jstring ? (*env)->GetStringUTFChars(env, initial_name_jstring, NULL) : NULL;
	if (initial_name) {
		if (action == 1 /*GTK_FILE_CHOOSER_ACTION_SAVE*/)
			gtk_file_dialog_set_initial_name(GTK_FILE_DIALOG(dialog), initial_name);
		(*env)->ReleaseStringUTFChars(env, initial_name_jstring, initial_name);
	}

	struct filechooser_callback_data *callback_data = malloc(sizeof(struct filechooser_callback_data));
	callback_data->activity = _REF(this);
	callback_data->request_code = request_code;
	callback_data->action = action;
	callback_data->multiple = action == 0 && multiple;
	if (callback_data->multiple) {
		gtk_file_dialog_open_multiple(dialog, window, NULL, file_dialog_callback, callback_data);
		return;
	}
	void (*const file_dialog_functions[])(GtkFileDialog *, GtkWindow *, GCancellable *, GAsyncReadyCallback, gpointer) = {
		gtk_file_dialog_open,
		gtk_file_dialog_save,
		gtk_file_dialog_select_folder,
	};
	file_dialog_functions[action](dialog, window, NULL, file_dialog_callback, callback_data);
}

JNIEXPORT jboolean JNICALL Java_android_app_Activity_isInMultiWindowMode(JNIEnv *env, jobject this)
{
	return !gtk_window_is_maximized(window);
}

JNIEXPORT jboolean JNICALL Java_android_app_Activity_isTaskRoot(JNIEnv *env, jobject this)
{
	jobject root_activity = activity_backlog ? g_list_last(activity_backlog)->data : NULL;
	// NULL means that we are currently creating the root activity, so no other activity can exist yet
	return root_activity == NULL || (*env)->IsSameObject(env, this, root_activity);
}

/* the window was resized: every started activity gets onConfigurationChanged */
void activities_screen_size_changed(JNIEnv *env)
{
	for (GList *l = activity_backlog; l != NULL; l = l->next) {
		jobject activity = l->data;
		(*env)->CallVoidMethod(env, activity, (*env)->GetMethodID(env, _CACHED_CLASS(Activity), "atlScreenSizeChanged", "()V"));
		if ((*env)->ExceptionCheck(env))
			atl_callback_exception(env);
	}
}

JNIEXPORT void JNICALL Java_android_app_Activity_nativeSetRotated(JNIEnv *env, jclass clazz, jboolean rotated)
{
	atl_window_set_rotated(rotated);
}
