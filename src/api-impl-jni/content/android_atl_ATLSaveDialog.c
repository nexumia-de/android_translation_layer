#include <gtk/gtk.h>
#include <string.h>

#include "../defines.h"
#include "../util.h"
#include "../generated_headers/android_atl_ATLSaveDialog.h"

extern GtkWindow *window;

struct save_dialog {
	jobject dialog;
	gboolean wait; // the caller runs the main loop until finished, then frees this
	gboolean finished;
};

static void save_dialog_callback(GObject *source, GAsyncResult *res, gpointer user_data)
{
	struct save_dialog *d = user_data;
	GFile *file = gtk_file_dialog_save_finish(GTK_FILE_DIALOG(source), res, NULL);
	char *path = file ? g_file_get_path(file) : NULL;
	JNIEnv *env = get_jni_env();
	J__ATLSaveDialog__finished(env, d->dialog, path ? _JSTRING(path) : NULL);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	g_free(path);
	if (file)
		g_object_unref(file);
	_UNREF(d->dialog);
	if (d->wait)
		d->finished = TRUE;
	else
		g_free(d);
}

/* Android's top folders of shared storage (Environment.DIRECTORY_*) and the XDG user directory for each */
static GUserDirectory xdg_directory(const char *folder)
{
	static const struct {
		const char *android;
		GUserDirectory xdg;
	} dirs[] = {
		{"DCIM", G_USER_DIRECTORY_PICTURES},
		{"Pictures", G_USER_DIRECTORY_PICTURES},
		{"Screenshots", G_USER_DIRECTORY_PICTURES},
		{"Movies", G_USER_DIRECTORY_VIDEOS},
		{"Music", G_USER_DIRECTORY_MUSIC},
		{"Podcasts", G_USER_DIRECTORY_MUSIC},
		{"Ringtones", G_USER_DIRECTORY_MUSIC},
		{"Alarms", G_USER_DIRECTORY_MUSIC},
		{"Notifications", G_USER_DIRECTORY_MUSIC},
		{"Audiobooks", G_USER_DIRECTORY_MUSIC},
		{"Recordings", G_USER_DIRECTORY_MUSIC},
		{"Documents", G_USER_DIRECTORY_DOCUMENTS},
	};
	for (size_t i = 0; folder && i < G_N_ELEMENTS(dirs); i++) {
		size_t len = strlen(dirs[i].android);
		if (!g_ascii_strncasecmp(folder, dirs[i].android, len) && (folder[len] == '\0' || folder[len] == '/'))
			return dirs[i].xdg;
	}
	return G_USER_DIRECTORY_DOWNLOAD;
}

JNIEXPORT void JNICALL Java_android_atl_ATLSaveDialog_nativeShow(JNIEnv *env, jobject this, jstring name_jstr, jstring mime_jstr, jstring folder_jstr, jboolean wait)
{
	GtkFileDialog *dialog = gtk_file_dialog_new();
	gtk_file_dialog_set_modal(dialog, TRUE);

	if (name_jstr) {
		const char *name = (*env)->GetStringUTFChars(env, name_jstr, NULL);
		gtk_file_dialog_set_initial_name(dialog, name);
		(*env)->ReleaseStringUTFChars(env, name_jstr, name);
	}
	if (mime_jstr) {
		const char *mime = (*env)->GetStringUTFChars(env, mime_jstr, NULL);
		if (*mime && !strchr(mime, '*')) {
			GtkFileFilter *filter = gtk_file_filter_new();
			gtk_file_filter_add_mime_type(filter, mime);
			gtk_file_filter_set_name(filter, mime);
			gtk_file_dialog_set_default_filter(dialog, filter);
			g_object_unref(filter);
		}
		(*env)->ReleaseStringUTFChars(env, mime_jstr, mime);
	}
	const char *folder = folder_jstr ? (*env)->GetStringUTFChars(env, folder_jstr, NULL) : NULL;
	/* in a Flatpak the host's user-dirs.dirs is visible, the folders themselves are not: the portal opens them on the host */
	const char *dir = g_get_user_special_dir(xdg_directory(folder));
	if (dir) {
		GFile *initial_folder = g_file_new_for_path(dir);
		gtk_file_dialog_set_initial_folder(dialog, initial_folder);
		g_object_unref(initial_folder);
	}
	if (folder)
		(*env)->ReleaseStringUTFChars(env, folder_jstr, folder);

	struct save_dialog *d = g_new0(struct save_dialog, 1);
	d->dialog = _REF(this);
	d->wait = wait;
	gtk_file_dialog_save(dialog, window, NULL, save_dialog_callback, d);
	g_object_unref(dialog);
	if (wait) {
		while (!d->finished)
			g_main_context_iteration(NULL, TRUE);
		g_free(d);
	}
}
