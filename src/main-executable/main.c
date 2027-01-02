// for dladdr
#define _GNU_SOURCE

#include <cairo-svg.h>
#include <gdk/wayland/gdkwayland.h>
#include <gio/gdesktopappinfo.h>
#include <math.h>
#include <gtk/gtk.h>
#include <libportal/portal.h>

#include "../api-impl-jni/defines.h"
#include "../api-impl-jni/util.h"
#include "../api-impl-jni/app/android_app_Activity.h"
#include "../api-impl-jni/content/android_content_Context.h"

#include "actions.h"
#include "android_apps.h"
#include "app_info.h"
#include "../api-impl-jni/widgets/atl_rotate_box.h"
#include "back_button.h"
#include "host_locale.h"
#include "navigation.h"
#include "libc_bio_path_overrides.h"
#include "memory.h"
#include "prompt_page.h"

#include <dlfcn.h>
#include <glib/gstdio.h>
#include <errno.h>
#include <ftw.h>
#include <libgen.h>
#include <locale.h>
#include <stdbool.h>
#include <stdio.h>
#include <string.h>
#include <sys/prctl.h>
#include <sys/resource.h>
#include <sys/stat.h>
#include <unistd.h>

#ifndef DEFFILEMODE
	#define DEFFILEMODE (S_IRUSR | S_IWUSR | S_IRGRP | S_IWGRP | S_IROTH | S_IWOTH) /* 0666*/
#endif

#ifdef __x86_64__
	#define NATIVE_ARCH "x86_64"
#elifdef __i386__
	#define NATIVE_ARCH "x86"
#elifdef __aarch64__
	#define NATIVE_ARCH "arm64-v8a"
#elifdef __arm__
	#define NATIVE_ARCH "armeabi-v7a"
#else
	#error unknown native architecture
#endif

GtkWidget *window;
char *apk_path;

// standard Gtk Application stuff, more or less

gboolean app_exit(GtkWindow *self, JNIEnv *env) // TODO: do more cleanup?
{
	activity_close_all();
	/* a foreground service keeps running: keep the window hidden, to show again on the next launch */
	if (foreground_service_running()) {
		gtk_widget_set_visible(GTK_WIDGET(self), FALSE);
		return true;
	}
	return false;
}

// this is the equivalent of /data/data/com.example.app/
char *app_data_dir = NULL;
char *get_app_data_dir()
{
	return app_data_dir;
}

char *construct_classpath(char *prefix, char **cp_array, size_t len)
{
	size_t result_len = strlen(prefix);
	for (int i = 0; i < len; i++) {
		if (cp_array[i])
			result_len += strlen(cp_array[i]) + 1; // the 1 is for either : or the final \0
	}

	char *result = malloc(result_len);
	strcpy(result, prefix);
	for (int i = 0; i < len; i++) {
		if (cp_array[i]) {
			if (i > 0)
				strcat(result, ":");
			strcat(result, cp_array[i]);
		}
	}

	return result;
}

#define JDWP_ARG    "-XjdwpOptions:transport=dt_socket,server=y,suspend=y,address="
#define SDK_INT_ARG "-DBuild.VERSION.SDK_INT="

extern char *atl_process_name;

/* the memory of the original command line, which /proc/<pid>/cmdline shows */
static char *argv_area = NULL;
static size_t argv_area_size = 0;

static void remember_argv_area(int argc, char **argv)
{
	if (argc < 1 || !argv[0])
		return;
	char *end = argv[0];
	/* the kernel lays the arguments out one after another; stop at a gap */
	for (int i = 0; i < argc && argv[i] == end; i++)
		end = argv[i] + strlen(argv[i]) + 1;
	argv_area = argv[0];
	argv_area_size = end - argv[0];
}

/* Android's zygote sets argv[0] of an app process to its process name (Process.setArgV0), and
 * apps read it back from /proc/<pid>/cmdline to tell their main process from others. Bumble does
 * that in Java below SDK 28 and skips its whole Application.onCreate when the name is not its
 * package name. The path override in libc_bio_path_overrides.c only covers native code, so write
 * the name over the command line, padded with NULs, as Android does. GLib works on its own copy of
 * the arguments, and prgname is copied in main. */
static void set_argv0(const char *name)
{
	if (!argv_area || argv_area_size < 2)
		return;
	size_t len = MIN(strlen(name), argv_area_size - 1);
	memcpy(argv_area, name, len);
	memset(argv_area + len, 0, argv_area_size - len);
}

/* for /proc/self/cmdline (see libc_bio_path_overrides.c); before any app code runs */
static void set_process_name(JNIEnv *env)
{
	jclass application_class = (*env)->FindClass(env, "android/app/Application");
	jmethodID get_process_name = application_class ? (*env)->GetStaticMethodID(env, application_class, "getProcessName", "()Ljava/lang/String;") : NULL;
	jstring name = get_process_name ? (*env)->CallStaticObjectMethod(env, application_class, get_process_name) : NULL;
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
		(*env)->ExceptionClear(env);
		return;
	}
	if (name) {
		const char *chars = (*env)->GetStringUTFChars(env, name, NULL);
		atl_process_name = g_strdup(chars);
		set_argv0(atl_process_name);
		(*env)->ReleaseStringUTFChars(env, name, chars);
	}
}

/* The kernel's name of the process (/proc/<pid>/comm), which ps, top, btop and Resources show, is
 * the name of its main thread, and ART calls that thread "main", so every app was called "main".
 * Android's zygote renames it after the process; name it after the app's label, cut to the
 * kernel's 15 bytes at a character boundary. Must run on the main thread. */
static bool set_comm(const char *name)
{
	char comm[16];
	size_t len = 0;

	/* JNI's modified UTF-8 is not valid UTF-8 for characters beyond the BMP (emoji) */
	if (!name || !g_utf8_validate(name, -1, NULL))
		return false;
	for (const char *p = name; *p; p = g_utf8_next_char(p)) {
		size_t next = g_utf8_next_char(p) - name;
		if (next > sizeof(comm) - 1)
			break;
		len = next;
	}
	memcpy(comm, name, len);
	comm[len] = '\0';
	/* a newline would break tools that read /proc/<pid>/stat line by line */
	for (char *c = comm; *c; c++)
		if ((unsigned char)*c < 0x20)
			*c = ' ';
	g_strstrip(comm);
	if (!*comm)
		return false;
	if (prctl(PR_SET_NAME, comm, 0, 0, 0))
		perror("prctl(PR_SET_NAME)");
	return true;
}

/* the host's locales as BCP 47 tags, read before main() sets LC_ALL (see host_locale.c) */
static char *host_language_tags;

JNIEnv *create_vm(char *api_impl_jar, char *apk_classpath, char *framework_res_apk, char *test_runner_jar, char *api_impl_natives_dir, char *app_lib_dir, char *sdk_int, char **extra_jvm_options)
{
	JavaVM *jvm;
	JNIEnv *env;
	JavaVMInitArgs args = {
		.version = JNI_VERSION_1_6,
		.nOptions = 5,
	};
	JavaVMOption *options;

	int option_counter = args.nOptions;

	char jdwp_option_string[sizeof(JDWP_ARG) + 5] = JDWP_ARG;          // 5 chars for port number, NULL byte is counted by sizeof
	char sdk_int_option_string[sizeof(SDK_INT_ARG) + 2] = SDK_INT_ARG; // 2 chars for SDK_INT, NULL byte is counted by sizeof

	const char *jdwp_port = getenv("JDWP_LISTEN");

	/* CheckJNI checks every JNI call, and ATL makes many per frame; Android
	 * enables it only for debuggable apps */
	const bool check_jni = getenv("ATL_CHECK_JNI") != NULL;

	if (check_jni)
		args.nOptions += 1;
	args.nOptions += 2; /* heap head room */
	if (jdwp_port)
		args.nOptions += 2;
	if (sdk_int)
		args.nOptions += 1;
	if (host_language_tags)
		args.nOptions += 2;
	if (extra_jvm_options)
		args.nOptions += g_strv_length(extra_jvm_options);
	options = malloc(sizeof(JavaVMOption) * args.nOptions);

	if (getenv("RUN_FROM_BUILDDIR")) {
		options[0].optionString = construct_classpath("-Djava.library.path=", (char *[]){"./", app_lib_dir}, 2);
	} else {
		options[0].optionString = construct_classpath("-Djava.library.path=", (char *[]){api_impl_natives_dir, app_lib_dir}, 2);
	}

	// ATLPaths relies on the first element in java.class.path being api-impl.jar
	options[1].optionString = construct_classpath("-Djava.class.path=", (char *[]){api_impl_jar, framework_res_apk, test_runner_jar}, 3);
	// ATLLoadedApp relies on the first element in atl.app.class.path being the main apk
	options[2].optionString = construct_classpath("-Datl.app.class.path=", (char *[]){apk_classpath}, 1);
	options[3].optionString = construct_classpath("-Datl.app.library.path=", (char *[]){api_impl_natives_dir, app_lib_dir}, 2);
	/* map the boot image at the address it was compiled for: its pages then
	 * stay clean, file-backed and shared between ATL processes instead of
	 * being patched into a private copy in every process (Android's zygote
	 * shares one relocated copy instead); ATL_RELOCATE_BOOT_IMAGE=1 restores
	 * ART's default */
	options[4].optionString = getenv("ATL_RELOCATE_BOOT_IMAGE") ? "-Xrelocate" : "-Xnorelocate";
	if (check_jni)
		options[option_counter++].optionString = "-Xcheck:jni";
	/* ART's defaults leave 0.5 to 2 MB of the heap free after a collection, so an app
	 * that allocates collects all the time (Duolingo: 171 collections in 9 minutes).
	 * Android phones set dalvik.vm.heapminfree/heapmaxfree instead. ART doubles both
	 * for the foreground app: 4 to 32 MB of head room. The -X options given on the
	 * command line come later and win. See docs/performance.md. */
	options[option_counter++].optionString = "-XX:HeapMinFree=2m";
	options[option_counter++].optionString = "-XX:HeapMaxFree=16m";
	if (jdwp_port) {
		strncat(jdwp_option_string, jdwp_port, 5); // 5 chars is enough for a port number, and won't overflow our array
		options[option_counter++].optionString = "-XjdwpProvider:internal";
		options[option_counter++].optionString = jdwp_option_string;
	}

	if (sdk_int) {
		strncat(sdk_int_option_string, sdk_int, 2); // 2 chars should be enough for the foreseeable future, and won't overflow our array
		options[option_counter++].optionString = sdk_int_option_string;
		/* bionic_translation answers ro.build.version.sdk with it, so native code sees the same level */
		setenv("BIONIC_SDK_INT", sdk_int_option_string + sizeof(SDK_INT_ARG) - 1, 1);
	}

	/* Android's runtime sets user.locale from persist.sys.locale; Locale.getDefault() and so
	 * the app's Configuration follow it. atl.locales is the whole list for LocaleList. An
	 * -X -Duser.locale=<tag> on the command line comes later and wins. */
	char *locale_option = NULL, *locales_option = NULL;
	if (host_language_tags) {
		char *first = g_strndup(host_language_tags, strcspn(host_language_tags, ","));
		locale_option = g_strconcat("-Duser.locale=", first, NULL);
		locales_option = g_strconcat("-Datl.locales=", host_language_tags, NULL);
		g_free(first);
		options[option_counter++].optionString = locale_option;
		options[option_counter++].optionString = locales_option;
	}

	while (extra_jvm_options && *extra_jvm_options) {
		options[option_counter++].optionString = *(extra_jvm_options++);
	}

	args.options = options;
	args.ignoreUnrecognized = JNI_FALSE;

	int ret = JNI_CreateJavaVM(&jvm, (void **)&env, &args);
	if (ret < 0) {
		fprintf(stderr, "Unable to Launch JVM\n");
	} else {
		fprintf(stderr, "JVM launched successfully\n");
		/* CloseGuard records a stack trace at every guarded open (streams, Inflater,
		 * cursors) to report the ones never closed. Android turns it off for apps
		 * (ActivityThread) unless StrictMode asks for it; ATL_CLOSE_GUARD=1 keeps it. */
		if (!getenv("ATL_CLOSE_GUARD")) {
			jclass close_guard = (*env)->FindClass(env, "dalvik/system/CloseGuard");
			jmethodID set_enabled = close_guard ? (*env)->GetStaticMethodID(env, close_guard, "setEnabled", "(Z)V") : NULL;
			if (set_enabled)
				(*env)->CallStaticVoidMethod(env, close_guard, set_enabled, JNI_FALSE);
			if ((*env)->ExceptionCheck(env))
				(*env)->ExceptionClear(env);
		}
	}

	free(options);
	g_free(locale_option);
	g_free(locales_option);
	return env;
}

void icon_override(GtkWidget *window, GList *icon_list)
{
	GdkSurface *window_surface = gtk_native_get_surface(GTK_NATIVE(window));
	// set app icon as window icon; this is a noop on Wayland because there is currently no way to set a window icon on Wayland
	gdk_toplevel_set_icon_list(GDK_TOPLEVEL(window_surface), icon_list);
}

/*
 * There is no way to get a nice clean callback for when the window is ready to be used for stuff
 * that requires non-zero dimensions, so we just check periodically
 */
gboolean hacky_on_window_focus_changed_callback(JNIEnv *env)
{
	if (gtk_widget_get_width(window) != 0) {
		activity_window_ready();
		return G_SOURCE_REMOVE;
	}

	return G_SOURCE_CONTINUE;
}

struct dynamic_launcher_callback_data {
	char *desktop_file_id;
	char *desktop_entry;
};
static void remove_launcher_icons(const char *app_data_dir_base, const char *package_name);

/* dbus-broker (unlike dbus-daemon) only reads service files again when asked to */
static void reload_dbus_config(void)
{
	GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);
	if (!bus)
		return;
	GError *err = NULL;
	GVariant *reply = g_dbus_connection_call_sync(bus, "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus",
	                                              "ReloadConfig", NULL, NULL, 0, -1, NULL, &err);
	if (reply)
		g_variant_unref(reply);
	else {
		fprintf(stderr, "could not reload the D-Bus configuration: %s\n", err->message);
		g_clear_error(&err);
	}
	g_object_unref(bus);
}

/* outside a sandbox, ATL writes the launcher itself: no dialog (the user already chose to install,
 * in the app store or by running --install), and with actions, which the portal's Install() rejects.
 * Exits. */
static void install_launcher_file(XdpPortal *portal, const char *package_name, const char *app_label, GVariant *icon_serialized,
                                  const char *app_data_dir_base, GString *desktop_entry)
{
	char *desktop_file_id = g_strdup_printf("%s.desktop", package_name);
	/* a launcher made through the portal by an earlier install */
	xdp_portal_dynamic_launcher_uninstall(portal, desktop_file_id, NULL);

	remove_launcher_icons(app_data_dir_base, package_name);
	GString *keys = g_string_new("");
	g_string_append_printf(keys, "Name=%s\n", app_label);
	GIcon *icon = icon_serialized ? g_icon_deserialize(icon_serialized) : NULL;
	if (icon && G_IS_BYTES_ICON(icon)) {
		gsize size;
		const char *data = g_bytes_get_data(g_bytes_icon_get_bytes(G_BYTES_ICON(icon)), &size);
		const char *extension = "png";
		if (size >= 4 && !memcmp(data, "RIFF", 4))
			extension = "webp";
		else if (size >= 1 && data[0] == '<')
			extension = "svg";
		char *icons_dir = g_build_filename(app_data_dir_base, "_launcher_icons_", NULL);
		g_mkdir_with_parents(icons_dir, 0755);
		char *icon_name = g_strdup_printf("%s.%s", package_name, extension);
		char *icon_path = g_build_filename(icons_dir, icon_name, NULL);
		GError *err = NULL;
		if (g_file_set_contents(icon_path, data, size, &err)) {
			g_string_append_printf(keys, "Icon=%s\n", icon_path);
		} else {
			fprintf(stderr, "could not write the launcher icon %s: %s\n", icon_path, err->message);
			g_clear_error(&err);
		}
		g_free(icon_path);
		g_free(icon_name);
		g_free(icons_dir);
	}
	if (icon)
		g_object_unref(icon);
	/* into [Desktop Entry], which ends where the action's group starts */
	char *action_group = strstr(desktop_entry->str, "\n[Desktop Action ");
	g_string_insert(desktop_entry, action_group ? action_group - desktop_entry->str : desktop_entry->len, keys->str);
	g_string_free(keys, TRUE);

	char *applications_dir = g_build_filename(g_get_user_data_dir(), "applications", NULL);
	g_mkdir_with_parents(applications_dir, 0755);
	char *desktop_file_path = g_build_filename(applications_dir, desktop_file_id, NULL);
	printf("installing %s\n\n%s\n", desktop_file_path, desktop_entry->str);
	GError *err = NULL;
	if (!g_file_set_contents(desktop_file_path, desktop_entry->str, -1, &err)) {
		fprintf(stderr, "could not write the launcher %s: %s\n", desktop_file_path, err->message);
		exit(1);
	}
	char *update_desktop_database = g_strdup_printf("update-desktop-database %s", applications_dir);
	printf("running: `%s`\n", update_desktop_database);
	system(update_desktop_database);
	/* not exit(): its cleanup crashed the runtime's still running JIT thread (SIGSEGV),
	 * and the installing app store would take the status as a failed install */
	fflush(NULL);
	_exit(0);
}

static void dynamic_launcher_ready_callback(GObject *portal, GAsyncResult *res, gpointer user_data)
{
	struct dynamic_launcher_callback_data *data = user_data;
	GError *err = NULL;
	GVariant *result = xdp_portal_dynamic_launcher_prepare_install_finish(XDP_PORTAL(portal), res, &err);
	if (!result) {
		/* exit status 2 tells PackageInstaller that the user said no */
		if (g_error_matches(err, G_IO_ERROR, G_IO_ERROR_CANCELLED)) {
			fprintf(stderr, "cancelled\n");
			exit(2);
		}
		fprintf(stderr, "failed to prepare dynamic launcher: %s\n", err ? err->message : "unknown error");
		exit(1);
	}
	const char *token;
	g_variant_lookup(result, "token", "s", &token);
	xdp_portal_dynamic_launcher_install(XDP_PORTAL(portal), token, data->desktop_file_id, data->desktop_entry, &err);
	g_free(data->desktop_file_id);
	g_free(data->desktop_entry);
	g_free(data);
	if (err) {
		fprintf(stderr, "failed to install dynamic launcher: %s\n", err->message);
		exit(1);
	}
	// run update-desktop-database to add the new x-scheme-handler entries to ~/.local/share/applications/mimeinfo.cache
	char *update_desktop_database = g_strdup_printf("update-desktop-database %s/applications", g_get_user_data_dir());
	printf("running: `%s`\n", update_desktop_database);
	system(update_desktop_database);
	g_free(update_desktop_database);

	exit(0);
}

static cairo_status_t cairo_write_func_gstring(void *closure, const unsigned char *data, unsigned int length)
{
	GString *str = closure;
	g_string_append_len(str, (gchar *)data, length);
	return CAIRO_STATUS_SUCCESS;
}

// this is exported by the shim bionic linker
void dl_parse_library_path(const char *path, char *delim);

#define REL_DEX_INSTALL_PATH              "../java/dex"

#define REL_API_IMPL_JAR_INSTALL_PATH     "android_translation_layer/api-impl.jar"
#define REL_API_IMPL_NATIVES_INSTALL_PATH "android_translation_layer/natives"
#define REL_FRAMEWORK_RES_INSTALL_PATH    "android_translation_layer/framework-res.apk"
#define REL_TEST_RUNNER_JAR_INSTALL_PATH  "android_translation_layer/test_runner.jar"

#define API_IMPL_JAR_PATH_LOCAL           "./api-impl.jar"
#define FRAMEWORK_RES_PATH_LOCAL          "./res/framework-res/framework-res.apk"
#define TEST_RUNNER_JAR_PATH_LOCAL        "./test_runner.jar"

struct jni_callback_data {
	char *apk_main_activity_class;
	char *apk_instrumentation_class;
	uint32_t window_width;
	uint32_t window_height;
	gboolean install;
	gboolean install_internal;
	gboolean install_ask;
	gboolean install_flatpak;
	char *installer_name;
	char *installer_id;
	gboolean unattended;
	char *uninstall_flatpak;
	char *app_info;
	gboolean android_apps;
	char *network;
	char *bluetooth;
	char *prgname;
	char **extra_jvm_options;
	char **extra_string_keys;
	char *sdk_int;
	gboolean uninstall;
	gboolean dbus_activated;
	gboolean compile_only;
};

static char *uri_option = NULL;

/* the installed apk and its data directory, for the launcher's "uninstall" action */
static char *uninstall_apk_path = NULL;
static char *uninstall_data_dir = NULL;
static gboolean uninstall_allowed = FALSE;
static char *uninstall_data_dir_base = NULL;

static void remove_launcher_icons(const char *app_data_dir_base, const char *package_name)
{
	const char *extensions[] = {"png", "webp", "svg"};
	for (int i = 0; i < ARRAY_SIZE(extensions); i++) {
		char *icon_name = g_strdup_printf("%s.%s", package_name, extensions[i]);
		char *icon_path = g_build_filename(app_data_dir_base, "_launcher_icons_", icon_name, NULL);
		remove(icon_path);
		g_free(icon_path);
		g_free(icon_name);
	}
}

static int remove_entry(const char *path, const struct stat *sb, int typeflag, struct FTW *ftwbuf)
{
	if (remove(path))
		fprintf(stderr, "uninstall: can't remove %s (%m)\n", path);
	return 0;
}

static void remove_recursively(const char *path)
{
	struct stat st;
	if (!lstat(path, &st))
		nftw(path, remove_entry, 16, FTW_DEPTH | FTW_PHYS);
}

/* removes what --install created: the apk with its splits, the app's data and cache, the D-Bus
 * service file and the launcher; the same as PackageInstaller.uninstallPackage */
static void uninstall_package(GApplication *app)
{
	const char *app_id = g_application_get_application_id(app);
	printf("uninstalling %s (%s)\n", app_id, uninstall_apk_path);

	remove_recursively(uninstall_apk_path);
	char *splits = g_strdup_printf("%s.splits", uninstall_apk_path);
	remove_recursively(splits);
	g_free(splits);
	remove_recursively(uninstall_data_dir);
	char *cache_dir = g_build_filename(g_get_user_cache_dir(), "android_translation_layer", app_id, NULL);
	remove_recursively(cache_dir);
	g_free(cache_dir);
	char *service_name = g_strdup_printf("%s.service", app_id);
	char *service_path = g_build_filename(g_get_user_data_dir(), "dbus-1", "services", service_name, NULL);
	remove_recursively(service_path);
	g_free(service_path);
	g_free(service_name);
	reload_dbus_config();

	remove_launcher_icons(uninstall_data_dir_base, app_id);
	char *desktop_file_id = g_strdup_printf("%s.desktop", app_id);
	char *desktop_file_path = g_build_filename(g_get_user_data_dir(), "applications", desktop_file_id, NULL);
	remove(desktop_file_path);
	g_free(desktop_file_path);
	/* a launcher made through the portal (in a sandbox, or by an older ATL) */
	XdpPortal *portal = xdp_portal_new();
	xdp_portal_dynamic_launcher_uninstall(portal, desktop_file_id, NULL);
	g_free(desktop_file_id);
	g_object_unref(portal);
	char *update_desktop_database = g_strdup_printf("update-desktop-database %s/applications", g_get_user_data_dir());
	system(update_desktop_database);
	g_free(update_desktop_database);
}

static void uninstall_cancelled(struct prompt_page *page, gpointer user_data)
{
	gtk_window_destroy(page->window);
	g_free(page);
	g_application_release(G_APPLICATION(user_data));
}

static void uninstall_confirmed(struct prompt_page *page, gpointer user_data)
{
	uninstall_package(G_APPLICATION(user_data));
	fflush(NULL);
	_exit(0); // the app's runtime may be running, see install_launcher_file
}

/* asks first, like Android; the label and icon come from the launcher */
static void ask_uninstall(GApplication *app)
{
	if (!uninstall_allowed) {
		fprintf(stderr, "uninstall: %s is not an installed apk\n", uninstall_apk_path);
		return;
	}
	const char *app_id = g_application_get_application_id(app);
	char *desktop_file = g_strdup_printf("applications/%s.desktop", app_id);
	GKeyFile *key_file = g_key_file_new();
	char *label = NULL;
	char *icon_path = NULL;
	if (g_key_file_load_from_data_dirs(key_file, desktop_file, NULL, G_KEY_FILE_NONE, NULL)) {
		label = g_key_file_get_locale_string(key_file, G_KEY_FILE_DESKTOP_GROUP, G_KEY_FILE_DESKTOP_KEY_NAME, NULL, NULL);
		icon_path = g_key_file_get_string(key_file, G_KEY_FILE_DESKTOP_GROUP, G_KEY_FILE_DESKTOP_KEY_ICON, NULL);
	}
	g_key_file_free(key_file);
	g_free(desktop_file);

	g_application_hold(app);
	/* libadwaita's style would also restyle the running app */
	struct prompt_page *page = prompt_page_new(GTK_APPLICATION(app), "Uninstall App", NULL, label ? label : app_id, app_id, !window);
	if (icon_path && g_path_is_absolute(icon_path)) {
		GdkPaintable *icon = prompt_page_icon_from_file(GTK_WIDGET(page->window), icon_path);
		prompt_page_set_icon(page, icon);
		g_object_unref(icon);
	}
	g_free(icon_path);
	g_free(label);
	prompt_page_set_message(page, "Do you want to uninstall this app? Its data will be removed too.");
	prompt_page_set_buttons(page, "_Cancel", "_Uninstall", TRUE, uninstall_cancelled, uninstall_confirmed, app);
	gtk_window_present(page->window);
}

#define FLATPAK_APP_PREFIX "de.nexumia.atl."

static char *flatpak_user_dir(void)
{
	const char *dir = g_getenv("FLATPAK_USER_DIR");
	return dir ? g_strdup(dir) : g_build_filename(g_get_user_data_dir(), "flatpak", NULL);
}

/* the user's answer to "Allow internet?" (docs/hardening-roadmap.md, phase 4): a Flatpak user
 * override, the file Flatseal edits too. 1 allowed, 0 denied, -1 not answered yet */
static int flatpak_network_answer(const char *package_name)
{
	char *dir = flatpak_user_dir();
	char *id = g_strconcat(FLATPAK_APP_PREFIX, package_name, NULL);
	char *path = g_build_filename(dir, "overrides", id, NULL);
	int answer = -1;
	GKeyFile *key_file = g_key_file_new();
	if (g_key_file_load_from_file(key_file, path, G_KEY_FILE_NONE, NULL)) {
		char **shared = g_key_file_get_string_list(key_file, "Context", "shared", NULL, NULL);
		for (int i = 0; shared && shared[i]; i++) {
			if (!strcmp(shared[i], "network"))
				answer = 1;
			else if (!strcmp(shared[i], "!network"))
				answer = 0;
		}
		g_strfreev(shared);
	}
	g_key_file_free(key_file);
	g_free(path);
	g_free(id);
	g_free(dir);
	return answer;
}

static gboolean permissions_contain(const char *permissions, const char *permission)
{
	char **list = g_strsplit(permissions ? permissions : "", ";", -1);
	gboolean found = g_strv_contains((const char *const *)list, permission);
	g_strfreev(list);
	return found;
}

/* a file make-app-flatpak put into the app's Flatpak */
static char *flatpak_installed_file(const char *package_name, const char *name)
{
	char *dir = flatpak_user_dir();
	char *id = g_strconcat(FLATPAK_APP_PREFIX, package_name, NULL);
	char *path = g_build_filename(dir, "app", id, "current", "active", "files", "share", "atl", name, NULL);
	g_free(id);
	g_free(dir);
	return path;
}

/* the base apk inside the app's Flatpak */
static char *flatpak_installed_apk(const char *package_name)
{
	return flatpak_installed_file(package_name, "apk0.apk");
}

/* the first line of a file make-app-flatpak put into the app's Flatpak, NULL if there is none */
static char *flatpak_installed_line(const char *package_name, const char *name)
{
	char *path = flatpak_installed_file(package_name, name);
	char *contents = NULL;
	if (g_file_get_contents(path, &contents, NULL, NULL)) {
		char *newline = strchr(contents, '\n');
		if (newline)
			*newline = '\0';
	}
	g_free(path);
	return contents;
}

static gboolean scale_css_px(const GMatchInfo *match, GString *result, gpointer user_data)
{
	char *number = g_match_info_fetch(match, 1);
	g_string_append_printf(result, "%gpx", g_ascii_strtod(number, NULL) * atl_display_scale());
	g_free(number);
	return FALSE;
}

/* ATL's style sheet styles the app's content, which the window's box lays out in the app's pixels
 * (see atl_rotate_box.c): its px sizes are multiplied by the density scale */
static void load_stylesheet(GtkCssProvider *provider, const char *resource)
{
	GBytes *bytes = g_resources_lookup_data(resource, 0, NULL);
	if (!bytes) {
		gtk_css_provider_load_from_resource(provider, resource);
		return;
	}
	char *css = g_strndup(g_bytes_get_data(bytes, NULL), g_bytes_get_size(bytes));
	GRegex *regex = g_regex_new("([0-9]+(?:\\.[0-9]+)?)px", 0, 0, NULL);
	char *scaled = g_regex_replace_eval(regex, css, -1, 0, 0, scale_css_px, NULL, NULL);
	gtk_css_provider_load_from_string(provider, scaled ? scaled : css);
	g_free(scaled);
	g_regex_unref(regex);
	g_free(css);
	g_bytes_unref(bytes);
}

/* the launcher icon: the apk's own file, or the adaptive or vector Drawable rendered into an SVG */
static GBytes *app_icon_bytes(JNIEnv *env, jobject application_object, const char *app_icon_path)
{
	if (app_icon_path) {
		/* we can import the icon as-is */
		extract_from_apk(app_icon_path, app_icon_path);
		char *app_icon_path_full = g_strdup_printf("%s/%s", app_data_dir, app_icon_path);
		GMappedFile *icon_file = g_mapped_file_new(app_icon_path_full, FALSE, NULL);
		g_free(app_icon_path_full);
		if (icon_file) {
			GBytes *icon_bytes = g_mapped_file_get_bytes(icon_file);
			g_mapped_file_unref(icon_file);
			return icon_bytes;
		}
	}
	/* the icon is a generalized Drawable, let's render it into an SVG */
	_SET_STATIC_BOOL_FIELD(_CACHED_CLASS(VectorDrawable), "direct_draw_override", true);
	GdkPaintable *icon_paintable = _PTR(J__Application__get_app_icon_paintable(env, application_object));
	GString *svg_string = g_string_new("");
	cairo_surface_t *svg_surface = cairo_svg_surface_create_for_stream(cairo_write_func_gstring, svg_string, 108, 108);
	cairo_t *cr = cairo_create(svg_surface);
	GdkSnapshot *snapshot = gtk_snapshot_new();
	gdk_paintable_snapshot(icon_paintable, snapshot, 108, 108);
	GskRenderNode *node = gtk_snapshot_to_node(snapshot);
	if (node) {
		gsk_render_node_draw(node, cr);
		gsk_render_node_unref(node);
	}
	g_object_unref(snapshot);
	cairo_destroy(cr);
	cairo_surface_destroy(svg_surface);
	return g_string_free_to_bytes(svg_string);
}

static const char *icon_extension(GBytes *icon_bytes)
{
	gsize size;
	const char *data = g_bytes_get_data(icon_bytes, &size);
	if (size >= 4 && !memcmp(data, "RIFF", 4))
		return "webp";
	if (size >= 1 && data[0] == '<')
		return "svg";
	return "png";
}

/* An app installed from a file runs with the SDK level app stores give the apps they install (they
 * run with --sdk-int 26, also given by --sdk-int), or its own minSdkVersion if that is higher. Without one ATL reports the
 * app's minSdkVersion, and F-Droid (minSdk 24) then aborted at start ("You need to use a
 * Theme.AppCompat theme"); see docs/installing-apps.md. */
#define INSTALL_DEFAULT_SDK_INT 26

static char *default_sdk_int(JNIEnv *env, jobject application_object, const char *requested)
{
	int requested_sdk = requested ? atoi(requested) : INSTALL_DEFAULT_SDK_INT;
	int min_sdk = J__Application__get_min_sdk_version(env, application_object);
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
		min_sdk = 0;
	}
	return g_strdup_printf("%d", MAX(min_sdk, requested_sdk));
}

static char *jstring_dup(JNIEnv *env, jstring str)
{
	char *copy = str ? g_strdup(_CSTRING(str)) : NULL;
	if ((*env)->ExceptionCheck(env))
		(*env)->ExceptionDescribe(env);
	return copy;
}

/* --install-flatpak (docs/hardening-roadmap.md, phase 2): the apk becomes its own Flatpak
 * de.nexumia.atl.<package> on the ATL engine. Name, icon, URL schemes and permissions come from the
 * apk, read without running any of its code, since this runs outside the sandbox the app gets;
 * make-app-flatpak builds and installs the Flatpak. Exits with its status. */
static void install_flatpak(struct jni_callback_data *d, JNIEnv *env, jobject application_object, GFile **files, int nfiles,
                            gboolean data_dir_existed)
{
	char *package_name = jstring_dup(env, J__Context__getPackageName(env, application_object));
	char *label = jstring_dup(env, J__Application__get_app_label(env, application_object));
	char *icon_path = jstring_dup(env, J__Application__get_app_icon_path(env, application_object));
	char *mime_types = jstring_dup(env, J__Application__get_supported_mime_types(env, application_object));
	char *permissions = jstring_dup(env, J__Application__get_requested_permissions(env, application_object));
	if (!package_name) {
		fprintf(stderr, "install-flatpak: the apk has no package name\n");
		exit(1);
	}
	/* like Android: only signed, unchanged apks, and an update keeps the signer; exit status 3 */
	char *installed = flatpak_installed_apk(package_name);
	int state = J__Application__get_install_state_for(env, application_object, _JSTRING(installed));
	g_free(installed);
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
		state = 5;
	}
	if (state == 4 || state == 5) { // INSTALL_CONFLICT, INSTALL_INVALID
		fprintf(stderr, "install-flatpak: %s\n", state == 4 ? "the installed app is signed by someone else"
		                                                      : "the apk is not signed or was changed after signing");
		fflush(NULL);
		_exit(3);
	}

	GError *err = NULL;
	char *tmp_dir = g_dir_make_tmp("atl-install-XXXXXX", &err);
	if (!tmp_dir) {
		fprintf(stderr, "install-flatpak: %s\n", err->message);
		exit(1);
	}
	GBytes *icon_bytes = app_icon_bytes(env, application_object, icon_path);
	char *icon_name = g_strdup_printf("icon.%s", icon_extension(icon_bytes));
	char *icon_file = g_build_filename(tmp_dir, icon_name, NULL);
	g_free(icon_name);
	gsize icon_size;
	const char *icon_data = g_bytes_get_data(icon_bytes, &icon_size);
	gboolean have_icon = icon_size > 0 && g_file_set_contents(icon_file, icon_data, icon_size, NULL);
	g_bytes_unref(icon_bytes);

	/* the arguments ATL gets when the app starts, like those --install writes into the launcher */
	GString *atl_args = g_string_new("");
	if (d->apk_main_activity_class)
		g_string_append_printf(atl_args, "-l %s ", d->apk_main_activity_class);
	if (d->window_width)
		g_string_append_printf(atl_args, "-w %d ", d->window_width);
	if (d->window_height)
		g_string_append_printf(atl_args, "-h %d ", d->window_height);
	/* app stores ask for 26; an app that needs more (Instagram: minSdk 28, its native code aborts
	 * below) gets its minSdkVersion */
	char *sdk_int = default_sdk_int(env, application_object, d->sdk_int);
	g_string_append_printf(atl_args, "--sdk-int %s ", sdk_int);
	g_free(sdk_int);

	const char *helper = getenv("ATL_MAKE_FLATPAK");
	if (!helper)
		helper = INSTALL_LIBEXECDIR "/android-translation-layer/make-app-flatpak";
	GPtrArray *argv = g_ptr_array_new_with_free_func(g_free);
	g_ptr_array_add(argv, g_strdup(helper));
	g_ptr_array_add(argv, g_strdup("-p"));
	g_ptr_array_add(argv, g_strdup(package_name));
	g_ptr_array_add(argv, g_strdup("-n"));
	g_ptr_array_add(argv, g_strdup(label && *label ? label : package_name));
	if (have_icon) {
		g_ptr_array_add(argv, g_strdup("-i"));
		g_ptr_array_add(argv, g_strdup(icon_file));
	}
	if (atl_args->len) {
		g_ptr_array_add(argv, g_strdup("-a"));
		g_ptr_array_add(argv, g_strdup(atl_args->str));
	}
	if (mime_types) {
		g_ptr_array_add(argv, g_strdup("-m"));
		g_ptr_array_add(argv, g_strdup(mime_types));
	}
	if (permissions && *permissions) {
		g_ptr_array_add(argv, g_strdup("-P"));
		g_ptr_array_add(argv, g_strdup(permissions));
	}
	/* for the legacy permission review: apps made for Android before 6 */
	g_ptr_array_add(argv, g_strdup("-T"));
	g_ptr_array_add(argv, g_strdup_printf("%d", J__Application__get_target_sdk_version(env, application_object)));
	char *version = jstring_dup(env, J__Application__get_version_name(env, application_object));
	if (version && *version) {
		g_ptr_array_add(argv, g_strdup("-V"));
		g_ptr_array_add(argv, version);
	} else {
		g_free(version);
	}
	if (d->network) {
		g_ptr_array_add(argv, g_strdup("-N"));
		g_ptr_array_add(argv, g_strdup(!strcmp(d->network, "yes") ? "yes" : "no"));
	}
	if (d->bluetooth) {
		g_ptr_array_add(argv, g_strdup("-B"));
		g_ptr_array_add(argv, g_strdup(!strcmp(d->bluetooth, "yes") ? "yes" : "no"));
	}
	/* the installer of record; an install from a file has none */
	if (d->installer_id) {
		g_ptr_array_add(argv, g_strdup("-I"));
		g_ptr_array_add(argv, g_strdup(d->installer_id));
	}
	for (int i = 0; i < nfiles; i++)
		g_ptr_array_add(argv, g_file_get_path(files[i]));
	g_ptr_array_add(argv, NULL);
	g_string_free(atl_args, TRUE);

	printf("install-flatpak: running %s for %s\n", helper, package_name);
	int status = 1;
	int wait_status;
	if (!g_spawn_sync(NULL, (char **)argv->pdata, NULL, G_SPAWN_CHILD_INHERITS_STDIN, NULL, NULL, NULL, NULL, &wait_status, &err)) {
		fprintf(stderr, "install-flatpak: %s\n", err->message);
		g_clear_error(&err);
	} else if (g_spawn_check_wait_status(wait_status, &err)) {
		status = 0;
	} else {
		fprintf(stderr, "install-flatpak: %s\n", err->message);
		g_clear_error(&err);
	}
	g_ptr_array_free(argv, TRUE);

	remove_recursively(tmp_dir);
	/* the host data directory ATL made for reading the apk; the app keeps its data in its sandbox */
	if (!data_dir_existed)
		remove_recursively(app_data_dir);
	fflush(NULL);
	_exit(status); // the runtime is loaded, see install_launcher_file
}

/* --install-ask, for opening an apk file: asks first, like Android's package installer, then
 * installs it like PackageInstaller does: as <package>.apk, through --install */
#define INSTALL_ASK_DESKTOP_ID "com.gitlab.android_translation_layer.install"

/* Application.get_install_state */
enum install_state {
	INSTALL_NEW,
	INSTALL_UPDATE,
	INSTALL_REINSTALL,
	INSTALL_DOWNGRADE,
	INSTALL_CONFLICT,
	INSTALL_INVALID,
};

struct install_request {
	struct prompt_page *page;
	struct jni_callback_data *d;
	char *package_name;
	GFile *apk;
	/* --install-flatpak: all apks given, the base first */
	GFile **files;
	int nfiles;
	char *app_data_dir_base;
	char *staging_dir;
	char *staged_apk;
	/* the --sdk-int for an app installed from a file, see default_sdk_int() */
	char *default_sdk_int;
	gboolean updating;
	/* "Allow internet?" on the page: the question, and the answer (-1 none yet) */
	GtkWidget *network_question;
	int network_answer;
	/* the data directory made for the opened file, which is not the installed app's */
	gboolean remove_data_dir;
	/* an update without the page (may_update_unattended), told by a notification */
	gboolean unattended;
	char *label;
	char *version;
};

static void install_ask_exit(struct install_request *r, int status)
{
	if (r->staging_dir)
		remove_recursively(r->staging_dir);
	if (r->remove_data_dir)
		remove_recursively(app_data_dir);
	fflush(NULL);
	_exit(status); // the app's runtime is loaded, see install_launcher_file
}

/* exit status 2 like --install when the user said no */
static void install_ask_cancelled(struct prompt_page *page, gpointer user_data)
{
	install_ask_exit(user_data, 2);
}

/* exit status 3: refused (signer, version, not signed), for the installer service */
static void install_ask_refused(struct prompt_page *page, gpointer user_data)
{
	install_ask_exit(user_data, 3);
}

static void install_ask_done(struct prompt_page *page, gpointer user_data)
{
	install_ask_exit(user_data, 0);
}

static void install_ask_failed(struct prompt_page *page, gpointer user_data)
{
	install_ask_exit(user_data, 1);
}

static void install_ask_open(struct prompt_page *page, gpointer user_data)
{
	struct install_request *r = user_data;
	char *desktop_id = r->d->install_flatpak ? g_strdup_printf(FLATPAK_APP_PREFIX "%s.desktop", r->package_name)
	                                         : g_strdup_printf("%s.desktop", r->package_name);
	GDesktopAppInfo *app_info = g_desktop_app_info_new(desktop_id);
	if (!app_info) { // GIO's list of launchers may not know it yet
		char *flatpak_dir = flatpak_user_dir();
		char *path = r->d->install_flatpak ? g_build_filename(flatpak_dir, "exports", "share", "applications", desktop_id, NULL)
		                                   : g_build_filename(g_get_user_data_dir(), "applications", desktop_id, NULL);
		g_free(flatpak_dir);
		app_info = g_desktop_app_info_new_from_filename(path);
		g_free(path);
	}
	g_free(desktop_id);
	if (app_info) {
		GdkAppLaunchContext *context = gdk_display_get_app_launch_context(gtk_widget_get_display(GTK_WIDGET(page->window)));
		GError *err = NULL;
		if (!g_app_info_launch(G_APP_INFO(app_info), NULL, G_APP_LAUNCH_CONTEXT(context), &err)) {
			fprintf(stderr, "install: could not open %s: %s\n", r->package_name, err->message);
			g_error_free(err);
		}
		g_object_unref(context);
		g_object_unref(app_info);
		/* the launcher is D-Bus activatable, send the request before we exit */
		GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);
		if (bus) {
			g_dbus_connection_flush_sync(bus, NULL, NULL);
			g_object_unref(bus);
		}
	}
	install_ask_exit(r, 0);
}

static void install_ask_show_failure(struct install_request *r, const char *reason)
{
	fprintf(stderr, "install: %s\n", reason);
	/* no page to show it on; the app store hears that it failed */
	if (r->unattended)
		install_ask_exit(r, 1);
	prompt_page_set_message(r->page, "The app could not be installed.");
	prompt_page_set_buttons(r->page, "_Close", NULL, FALSE, install_ask_failed, NULL, r);
}

/* like Android after an update without asking: a notification says what changed */
static void notify_updated(struct install_request *r)
{
	GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);
	if (!bus)
		return;
	const char *store = r->d->installer_name ? r->d->installer_name : "An app store";
	char *summary = g_strdup_printf("%s updated", r->label);
	char *body = r->version ? g_strdup_printf("%s updated it to version %s.", store, r->version) : g_strdup_printf("%s updated it.", store);
	GVariantBuilder hints;
	g_variant_builder_init(&hints, G_VARIANT_TYPE("a{sv}"));
	g_variant_builder_add(&hints, "{sv}", "desktop-entry", g_variant_new_string(INSTALL_ASK_DESKTOP_ID));
	GError *err = NULL;
	GVariant *reply = g_dbus_connection_call_sync(bus, "org.freedesktop.Notifications", "/org/freedesktop/Notifications",
	                                              "org.freedesktop.Notifications", "Notify",
	                                              g_variant_new("(susssasa{sv}i)", "Android apps", 0, "system-software-update",
	                                                            summary, body, NULL, &hints, -1),
	                                              G_VARIANT_TYPE("(u)"), G_DBUS_CALL_FLAGS_NONE, 5000, NULL, &err);
	if (reply) {
		g_variant_unref(reply);
	} else {
		fprintf(stderr, "install: no notification: %s\n", err->message);
		g_error_free(err);
	}
	g_free(summary);
	g_free(body);
	g_object_unref(bus);
}

static void install_ask_installed(GObject *source, GAsyncResult *res, gpointer user_data)
{
	struct install_request *r = user_data;
	GError *err = NULL;
	if (!g_subprocess_wait_check_finish(G_SUBPROCESS(source), res, &err)) {
		install_ask_show_failure(r, err->message);
		g_error_free(err);
		return;
	}
	if (r->unattended)
		notify_updated(r);
	/* an app store asked through the installer service: it shows its own Open button */
	if (r->d->installer_name)
		install_ask_exit(r, 0);
	prompt_page_set_message(r->page, r->updating ? "App updated." : "App installed.");
	prompt_page_set_buttons(r->page, "_Done", "_Open", FALSE, install_ask_done, install_ask_open, r);
}

/* the --sdk-int in the launcher of the installed app, e.g. from the app store that installed it */
static char *installed_launcher_sdk_int(const char *package_name)
{
	char *desktop_file = g_strdup_printf("%s/applications/%s.desktop", g_get_user_data_dir(), package_name);
	GKeyFile *key_file = g_key_file_new();
	char *exec = NULL;
	if (g_key_file_load_from_file(key_file, desktop_file, G_KEY_FILE_NONE, NULL))
		exec = g_key_file_get_string(key_file, G_KEY_FILE_DESKTOP_GROUP, G_KEY_FILE_DESKTOP_KEY_EXEC, NULL);
	g_key_file_free(key_file);
	g_free(desktop_file);
	char **argv = NULL;
	char *sdk_int = NULL;
	if (exec && g_shell_parse_argv(exec, NULL, &argv, NULL)) {
		for (int i = 0; argv[i] && argv[i + 1]; i++) {
			if (!strcmp(argv[i], "--sdk-int")) {
				sdk_int = g_strdup(argv[i + 1]);
				break;
			}
		}
		g_strfreev(argv);
	}
	g_free(exec);
	return sdk_int;
}

static void install_ask_copied(GObject *source, GAsyncResult *res, gpointer user_data)
{
	struct install_request *r = user_data;
	GError *err = NULL;
	if (!g_file_copy_finish(G_FILE(source), res, &err)) {
		install_ask_show_failure(r, err->message);
		g_error_free(err);
		return;
	}
	/* the installed app starts with -w/-h when this one got them, like one an app store installs */
	char *width = g_strdup_printf("%d", r->d->window_width);
	char *height = g_strdup_printf("%d", r->d->window_height);
	/* an update keeps the SDK level the app ran at, e.g. the one its app store gave it */
	char *sdk_int = r->d->sdk_int ? g_strdup(r->default_sdk_int) : r->updating ? installed_launcher_sdk_int(r->package_name) : NULL;
	if (!sdk_int)
		sdk_int = g_strdup(r->default_sdk_int);
	const char *argv[10] = {r->d->prgname, "--install"};
	int argc = 2;
	if (r->d->window_width && r->d->window_height) {
		argv[argc++] = "-w";
		argv[argc++] = width;
		argv[argc++] = "-h";
		argv[argc++] = height;
	}
	if (sdk_int) {
		argv[argc++] = "--sdk-int";
		argv[argc++] = sdk_int;
	}
	argv[argc++] = r->staged_apk;
	printf("install: running %s --install%s%s for %s\n", r->d->prgname, sdk_int ? " --sdk-int " : "", sdk_int ? sdk_int : "", r->staged_apk);
	GSubprocess *install = g_subprocess_newv(argv, G_SUBPROCESS_FLAGS_NONE, &err);
	g_free(width);
	g_free(height);
	g_free(sdk_int);
	if (!install) {
		install_ask_show_failure(r, err->message);
		g_error_free(err);
		return;
	}
	g_subprocess_wait_check_async(install, NULL, install_ask_installed, r);
	g_object_unref(install);
}

/* --install-ask --install-flatpak: the apks stay where they are while --install-flatpak copies them */
static void install_ask_confirmed_flatpak(struct install_request *r)
{
	GPtrArray *argv = g_ptr_array_new_with_free_func(g_free);
	g_ptr_array_add(argv, g_strdup(r->d->prgname));
	g_ptr_array_add(argv, g_strdup("--install-flatpak"));
	if (r->d->window_width) {
		g_ptr_array_add(argv, g_strdup("-w"));
		g_ptr_array_add(argv, g_strdup_printf("%d", r->d->window_width));
	}
	if (r->d->window_height) {
		g_ptr_array_add(argv, g_strdup("-h"));
		g_ptr_array_add(argv, g_strdup_printf("%d", r->d->window_height));
	}
	g_ptr_array_add(argv, g_strdup("--sdk-int"));
	g_ptr_array_add(argv, g_strdup(r->default_sdk_int));
	if (r->network_answer >= 0)
		g_ptr_array_add(argv, g_strdup(r->network_answer ? "--network=yes" : "--network=no"));
	if (r->d->installer_id) {
		g_ptr_array_add(argv, g_strdup("--installer-id"));
		g_ptr_array_add(argv, g_strdup(r->d->installer_id));
	}
	for (int i = 0; i < r->nfiles; i++)
		g_ptr_array_add(argv, g_file_get_path(r->files[i]));
	g_ptr_array_add(argv, NULL);
	GError *err = NULL;
	GSubprocess *install = g_subprocess_newv((const char *const *)argv->pdata, G_SUBPROCESS_FLAGS_NONE, &err);
	g_ptr_array_free(argv, TRUE);
	if (!install) {
		install_ask_show_failure(r, err->message);
		g_error_free(err);
		return;
	}
	g_subprocess_wait_check_async(install, NULL, install_ask_installed, r);
	g_object_unref(install);
}

static void install_ask_confirmed(struct prompt_page *page, gpointer user_data)
{
	struct install_request *r = user_data;
	prompt_page_set_busy(page, r->updating ? "Updating…" : "Installing…");
	if (r->network_question)
		gtk_widget_set_sensitive(r->network_question, FALSE);
	if (r->d->install_flatpak) {
		install_ask_confirmed_flatpak(r);
		return;
	}
	char *sessions_dir = g_build_filename(r->app_data_dir_base, "_installer_sessions_", NULL);
	g_mkdir_with_parents(sessions_dir, 0755);
	r->staging_dir = g_build_filename(sessions_dir, "ask-XXXXXX", NULL);
	g_free(sessions_dir);
	if (!g_mkdtemp(r->staging_dir)) {
		g_clear_pointer(&r->staging_dir, g_free);
		install_ask_show_failure(r, "could not create a staging directory");
		return;
	}
	/* other apps find a package as <package>.apk, and its data directory is named after it */
	char *apk_name = g_strdup_printf("%s.apk", r->package_name);
	r->staged_apk = g_build_filename(r->staging_dir, apk_name, NULL);
	g_free(apk_name);
	GFile *dest = g_file_new_for_path(r->staged_apk);
	g_file_copy_async(r->apk, dest, G_FILE_COPY_NONE, G_PRIORITY_DEFAULT, NULL, NULL, NULL, install_ask_copied, r);
	g_object_unref(dest);
}

/* the action waits until every question on the page has an answer */
static void update_install_action(struct install_request *r)
{
	gboolean answered = !r->network_question || r->network_answer >= 0;
	if (r->page->action)
		gtk_widget_set_sensitive(r->page->action, answered);
}

static void network_answered(int answer, gpointer user_data)
{
	struct install_request *r = user_data;
	r->network_answer = answer;
	update_install_action(r);
}

/* Internet is asked, never granted by default (docs/hardening-roadmap.md, phase 4): no answer is
 * preselected, and the action waits for one */
static void ask_network(struct install_request *r)
{
	r->network_question = prompt_page_add_question(r->page, "Allow internet?",
	                                               "Allow internet", "The app can connect to any server",
	                                               "No internet", "The app works offline only",
	                                               network_answered, r);
	update_install_action(r);
}

#define UPDATE_WITHOUT_ASKING "atl.update-without-asking"

/* the user's switch "Update apps without asking" in the app store's App info (src/main-executable/app_info.c):
 * an entry in the permission store table the permission service uses, which apps cannot reach */
static gboolean store_may_update_without_asking(const char *installer_id)
{
	GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);
	if (!bus)
		return FALSE;
	char *app_id = g_strconcat(FLATPAK_APP_PREFIX, installer_id, NULL);
	GVariant *reply = g_dbus_connection_call_sync(bus, "org.freedesktop.impl.portal.PermissionStore",
	                                              "/org/freedesktop/impl/portal/PermissionStore",
	                                              "org.freedesktop.impl.portal.PermissionStore", "GetPermission",
	                                              g_variant_new("(sss)", "de.nexumia.atl", UPDATE_WITHOUT_ASKING, app_id),
	                                              G_VARIANT_TYPE("(as)"), G_DBUS_CALL_FLAGS_NONE, 5000, NULL, NULL);
	gboolean yes = FALSE;
	if (reply) {
		const char **value;
		g_variant_get(reply, "(^a&s)", &value);
		yes = value[0] && !strcmp(value[0], "yes");
		g_free(value);
		g_variant_unref(reply);
	}
	g_free(app_id);
	g_object_unref(bus);
	return yes;
}

/* every permission the new apk requests was requested by the installed one: the update gets no
 * Flatpak permission and no question the installed app did not have */
static gboolean permissions_subset(const char *requested, const char *installed)
{
	char **new_list = g_strsplit(requested ? requested : "", ";", -1);
	char **old_list = g_strsplit(installed ? installed : "", "\n", -1);
	gboolean subset = TRUE;
	for (int i = 0; new_list[i] && subset; i++)
		subset = !*new_list[i] || g_strv_contains((const char *const *)old_list, new_list[i]);
	g_strfreev(new_list);
	g_strfreev(old_list);
	return subset;
}

/* An app store asked for no user action (PackageInstaller.SessionParams.setRequireUserAction).
 * Like Android 12+, only an update by the store that installed the app; on top, the user allowed
 * it for this store, and the update asks for nothing new (docs/installing-apps.md, "Updates
 * without asking"). Prints why not. */
static gboolean may_update_unattended(struct install_request *r, JNIEnv *env, jobject application_object, enum install_state state)
{
	struct jni_callback_data *d = r->d;
	const char *reason = NULL;
	char *installer = NULL, *permissions = NULL, *installed_permissions = NULL, *installed_target = NULL;
	if (!d->unattended || !d->install_flatpak || !d->installer_id)
		return FALSE;
	if (state != INSTALL_UPDATE || !J__Application__get_install_signers_checked(env, application_object)) {
		reason = "not an update of a verified installed app";
		goto out;
	}
	if (r->network_question) {
		reason = "internet not answered yet";
		goto out;
	}
	installer = flatpak_installed_line(r->package_name, "installer");
	if (!installer || strcmp(installer, d->installer_id)) {
		reason = "installed by someone else";
		goto out;
	}
	if (!store_may_update_without_asking(d->installer_id)) {
		reason = "not allowed for this app store";
		goto out;
	}
	permissions = jstring_dup(env, J__Application__get_requested_permissions(env, application_object));
	char *path = flatpak_installed_file(r->package_name, "permissions");
	gboolean have_list = g_file_get_contents(path, &installed_permissions, NULL, NULL);
	g_free(path);
	if (!have_list || !permissions_subset(permissions, installed_permissions)) {
		reason = "new permissions";
		goto out;
	}
	installed_target = flatpak_installed_line(r->package_name, "target-sdk");
	if (!installed_target || J__Application__get_target_sdk_version(env, application_object) < atoi(installed_target)) {
		reason = "lower target SDK";
		goto out;
	}
out:
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
		reason = "error";
	}
	if (reason)
		printf("install: asking, no update without asking: %s\n", reason);
	else
		printf("install: updating without asking\n");
	g_free(installer);
	g_free(permissions);
	g_free(installed_permissions);
	g_free(installed_target);
	return !reason;
}

static void ask_install(GtkApplication *app, struct jni_callback_data *d, JNIEnv *env, jobject application_object, GFile **files,
                        int nfiles, const char *package_name, const char *app_icon_path, const char *app_data_dir_base,
                        gboolean data_dir_existed)
{
	struct install_request *r = g_new0(struct install_request, 1);
	r->d = d;
	r->package_name = g_strdup(package_name);
	r->apk = g_object_ref(files[0]);
	r->default_sdk_int = default_sdk_int(env, application_object, d->sdk_int);
	/* the array is GApplication's, freed after open() */
	r->files = g_new(GFile *, nfiles);
	for (int i = 0; i < nfiles; i++)
		r->files[i] = g_object_ref(files[i]);
	r->nfiles = nfiles;
	r->network_answer = -1;
	r->app_data_dir_base = g_strdup(app_data_dir_base);
	char *installed_data_dir = g_strdup_printf("%s/%s.apk_/", app_data_dir_base, package_name);
	r->remove_data_dir = !data_dir_existed && strcmp(app_data_dir, installed_data_dir);
	g_free(installed_data_dir);

	jstring label_jstr = J__Application__get_app_label(env, application_object);
	jstring version_jstr = J__Application__get_version_name(env, application_object);
	enum install_state state;
	if (d->install_flatpak) {
		char *installed = flatpak_installed_apk(package_name);
		state = J__Application__get_install_state_for(env, application_object, _JSTRING(installed));
		g_free(installed);
	} else {
		state = J__Application__get_install_state(env, application_object);
	}
	jstring installed_version_jstr = J__Application__get_installed_version_name(env, application_object);
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
		state = INSTALL_NEW;
	}
	const char *label = label_jstr ? _CSTRING(label_jstr) : NULL;
	const char *version = version_jstr ? _CSTRING(version_jstr) : NULL;
	const char *installed_version = installed_version_jstr ? _CSTRING(installed_version_jstr) : NULL;

	char *details;
	if (state == INSTALL_UPDATE && version && installed_version)
		details = g_strdup_printf("%s\nVersion %s → %s", package_name, installed_version, version);
	else if (version)
		details = g_strdup_printf("%s\nVersion %s", package_name, version);
	else
		details = g_strdup(package_name);
	r->page = prompt_page_new(app, "Install App", NULL, label && *label ? label : package_name, details, TRUE);
	g_free(details);

	GdkPaintable *icon = NULL;
	if (app_icon_path) {
		extract_from_apk(app_icon_path, app_icon_path);
		char *icon_file = g_build_filename(app_data_dir, app_icon_path, NULL);
		icon = prompt_page_icon_from_file(GTK_WIDGET(r->page->window), icon_file);
		g_free(icon_file);
	} else { // a Drawable, as for the launcher
		_SET_STATIC_BOOL_FIELD(_CACHED_CLASS(VectorDrawable), "direct_draw_override", true);
		icon = _PTR(J__Application__get_app_icon_paintable(env, application_object));
		if (icon)
			g_object_ref(icon);
	}
	if (icon) {
		prompt_page_set_icon(r->page, icon);
		g_object_unref(icon);
	}

	r->updating = state == INSTALL_UPDATE || state == INSTALL_REINSTALL;
	switch (state) {
		case INSTALL_NEW:
			if (d->installer_name) {
				char *message = g_strdup_printf("%s wants to install this app. Do you want to install it?", d->installer_name);
				prompt_page_set_message(r->page, message);
				g_free(message);
			} else {
				prompt_page_set_message(r->page, "Do you want to install this app?");
			}
			prompt_page_set_buttons(r->page, "_Cancel", "_Install", FALSE, install_ask_cancelled, install_ask_confirmed, r);
			break;
		case INSTALL_UPDATE:
			if (d->installer_name) {
				char *message = g_strdup_printf("%s wants to update this app. Do you want to update it? Its data stays.", d->installer_name);
				prompt_page_set_message(r->page, message);
				g_free(message);
			} else {
				prompt_page_set_message(r->page, "Do you want to update this app? Its data stays.");
			}
			prompt_page_set_buttons(r->page, "_Cancel", "_Update", FALSE, install_ask_cancelled, install_ask_confirmed, r);
			break;
		case INSTALL_REINSTALL:
			prompt_page_set_message(r->page, "This version is already installed. Do you want to install it again? Its data stays.");
			prompt_page_set_buttons(r->page, "_Cancel", "_Reinstall", FALSE, install_ask_cancelled, install_ask_confirmed, r);
			break;
		case INSTALL_DOWNGRADE: {
			char *message = g_strdup_printf("A newer version (%s) is already installed. Uninstall it first to install this one.",
			                                installed_version ? installed_version : "?");
			prompt_page_set_message(r->page, message);
			g_free(message);
			prompt_page_set_buttons(r->page, "_Close", NULL, FALSE, install_ask_refused, NULL, r);
			break;
		}
		case INSTALL_CONFLICT:
			prompt_page_set_message(r->page, "An app with this package name is already installed, signed by someone else. "
			                                 "Uninstall it first to install this one.");
			prompt_page_set_buttons(r->page, "_Close", NULL, FALSE, install_ask_refused, NULL, r);
			break;
		case INSTALL_INVALID:
			prompt_page_set_message(r->page, "This APK is not signed or was changed after signing, so it cannot be installed.");
			prompt_page_set_buttons(r->page, "_Close", NULL, FALSE, install_ask_refused, NULL, r);
			break;
	}
	/* asked once per app: an update keeps the answer, App info changes it */
	if (d->install_flatpak && (state == INSTALL_NEW || state == INSTALL_UPDATE || state == INSTALL_REINSTALL)) {
		char *permissions = jstring_dup(env, J__Application__get_requested_permissions(env, application_object));
		/* a new install asks even if an override was left behind by a removal outside
		 * --uninstall-flatpak (flatpak uninstall, GNOME Software) */
		if (permissions_contain(permissions, "android.permission.INTERNET") &&
		    (state == INSTALL_NEW || flatpak_network_answer(package_name) < 0))
			ask_network(r);
		g_free(permissions);
	}
	if (may_update_unattended(r, env, application_object, state)) {
		r->unattended = TRUE;
		r->label = g_strdup(label && *label ? label : package_name);
		r->version = g_strdup(version);
		install_ask_confirmed(r->page, r);
		return;
	}
	gtk_window_present(r->page->window);
	/* Phosh shows the installer's name and icon for the window */
	GdkSurface *surface = gtk_native_get_surface(GTK_NATIVE(r->page->window));
	if (GDK_IS_WAYLAND_TOPLEVEL(surface))
		gdk_wayland_toplevel_set_application_id(GDK_WAYLAND_TOPLEVEL(surface), INSTALL_ASK_DESKTOP_ID);
}

static gboolean uninstall_pending = FALSE;
static gboolean app_starting = FALSE;

static void action_uninstall(GSimpleAction *action, GVariant *parameter, gpointer user_data)
{
	GApplication *app = G_APPLICATION(user_data);
	ask_uninstall(app);
	if (uninstall_pending) { // the hold from open(), which did not start the app
		uninstall_pending = FALSE;
		g_application_release(app);
	}
}

static GMutex dbus_request_mutex;
static GCond dbus_request_cond;
enum dbus_request {
	DBUS_REQUEST_NONE,
	DBUS_REQUEST_OTHER,
	DBUS_REQUEST_UNINSTALL,
	DBUS_REQUEST_APP_INFO,
};
static enum dbus_request dbus_request = DBUS_REQUEST_NONE;
/* the launcher's activation token from the Activate we answer ourselves (see dbus_request_filter) */
static char *dbus_activation_token = NULL;

/* runs in GDBus' worker thread; only looks at the request, which is still dispatched as usual */
static GDBusMessage *dbus_request_filter(GDBusConnection *connection, GDBusMessage *message, gboolean incoming, gpointer user_data)
{
	if (!incoming || g_dbus_message_get_message_type(message) != G_DBUS_MESSAGE_TYPE_METHOD_CALL ||
	    g_strcmp0(g_dbus_message_get_interface(message), "org.freedesktop.Application"))
		return message;
	enum dbus_request request = DBUS_REQUEST_OTHER;
	GVariant *body = g_dbus_message_get_body(message);
	if (!g_strcmp0(g_dbus_message_get_member(message), "ActivateAction") && body &&
	    g_variant_is_of_type(body, G_VARIANT_TYPE("(sava{sv})"))) {
		const char *action_name;
		g_variant_get_child(body, 0, "&s", &action_name);
		if (!strcmp(action_name, "uninstall"))
			request = DBUS_REQUEST_UNINSTALL;
		else if (!strcmp(action_name, "app-info"))
			request = DBUS_REQUEST_APP_INFO;
	}
	g_mutex_lock(&dbus_request_mutex);
	if (dbus_request == DBUS_REQUEST_NONE)
		dbus_request = request;
	g_cond_signal(&dbus_request_cond);
	g_mutex_unlock(&dbus_request_mutex);
	/* Activate is what the launcher sends to start the app, which this process does anyway, and
	 * activate() ignores it while the app starts. Answer it here: dispatched as usual, the answer
	 * would wait until the app has started, and on the first start after an engine update (dex2oat,
	 * about a minute) Phosh gives up after 25 s and shows "Failed to launch". */
	if (!g_strcmp0(g_dbus_message_get_member(message), "Activate") && body &&
	    g_variant_is_of_type(body, G_VARIANT_TYPE("(a{sv})"))) {
		/* GtkApplication would hand this token to GDK in before_emit, but the message is dropped
		 * below: keep it for the first window, or Phosh never learns that the app is up and keeps
		 * its splash screen over the window */
		g_autoptr(GVariant) platform_data = g_variant_get_child_value(body, 0);
		const char *token = NULL;
		if (!g_variant_lookup(platform_data, "activation-token", "&s", &token))
			g_variant_lookup(platform_data, "desktop-startup-id", "&s", &token);
		g_mutex_lock(&dbus_request_mutex);
		if (token && !dbus_activation_token && g_utf8_validate(token, -1, NULL))
			dbus_activation_token = g_strdup(token);
		g_mutex_unlock(&dbus_request_mutex);
	}
	if (!g_strcmp0(g_dbus_message_get_member(message), "Activate") &&
	    !(g_dbus_message_get_flags(message) & G_DBUS_MESSAGE_FLAGS_NO_REPLY_EXPECTED)) {
		GDBusMessage *reply = g_dbus_message_new_method_reply(message);
		g_dbus_connection_send_message(connection, reply, G_DBUS_SEND_MESSAGE_FLAGS_NONE, NULL, NULL);
		g_object_unref(reply);
		g_object_unref(message);
		return NULL;
	}
	return message;
}

/* D-Bus activation starts us for whatever was asked of the app (activate it, open a URI, run a
 * launcher action), but the request only arrives once we own the bus name. Own it before the app
 * starts and wait briefly for the request, so the launcher's "uninstall" action does not start the
 * app first (which it might not survive). */
static enum dbus_request dbus_activation_request(GApplication *app)
{
	GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);
	if (!bus)
		return DBUS_REQUEST_NONE;
	guint filter = g_dbus_connection_add_filter(bus, dbus_request_filter, NULL, NULL);
	/* a UnifiedPush distributor may have started us with a call to the connector: export it before
	 * the name is ours, the app's Context answers or drops the calls it queued */
	unifiedpush_export_connector(bus);
	GVariant *reply = g_dbus_connection_call_sync(bus, "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus",
	                                              "RequestName", g_variant_new("(su)", g_application_get_application_id(app), G_BUS_NAME_OWNER_FLAGS_NONE),
	                                              G_VARIANT_TYPE("(u)"), 0, -1, NULL, NULL);
	if (reply)
		g_variant_unref(reply);
	gint64 end_time = g_get_monotonic_time() + 500 * G_TIME_SPAN_MILLISECOND;
	g_mutex_lock(&dbus_request_mutex);
	while (dbus_request == DBUS_REQUEST_NONE)
		if (!g_cond_wait_until(&dbus_request_cond, &dbus_request_mutex, end_time))
			break;
	enum dbus_request request = dbus_request;
	g_mutex_unlock(&dbus_request_mutex);
	g_dbus_connection_remove_filter(bus, filter);
	g_object_unref(bus);
	return request;
}

static gboolean app_info_pending = FALSE;

/* the launcher's "App info" action (long press) in an app's own Flatpak: App info runs on the host,
 * never in the sandbox, so the permission service opens it for the calling app */
static void open_app_info(void)
{
	GError *err = NULL;
	GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, &err);
	GVariant *reply = bus ? g_dbus_connection_call_sync(bus, "de.nexumia.atl.Permissions", "/de/nexumia/atl/Permissions",
	                                                    "de.nexumia.atl.Permissions", "OpenAppInfo", NULL, NULL,
	                                                    G_DBUS_CALL_FLAGS_NONE, -1, NULL, &err)
	                      : NULL;
	if (reply)
		g_variant_unref(reply);
	else
		fprintf(stderr, "app-info: %s\n", err->message);
	g_clear_error(&err);
	g_clear_object(&bus);
}

static void action_app_info(GSimpleAction *action, GVariant *parameter, gpointer user_data)
{
	GApplication *app = G_APPLICATION(user_data);
	open_app_info();
	if (app_info_pending) { // the hold from open(), which did not start the app
		app_info_pending = FALSE;
		g_application_release(app);
	}
}

static void parse_string_extras(JNIEnv *env, char **extra_string_keys, jobject intent)
{
	GError *error = NULL;
	GRegex *regex = g_regex_new("(?<!\\\\)=", 0, 0, &error);
	if (!regex) {
		fprintf(stderr, "g_regex_new error: '%s'\n", error->message);
		exit(1);
	}

	for (char **arg = extra_string_keys; *arg; arg++) {
		gchar **keyval = g_regex_split_full(regex, *arg, -1, 0, 0, 2, NULL);
		if (!keyval || !keyval[0] || !keyval[1]) {
			fprintf(stderr, "extra string arg not in 'key=value' format: '%s'\n", *arg);
			exit(1);
		}
		J__Intent__putExtraCharSequence(env, intent, _JSTRING(keyval[0]), _JSTRING(keyval[1]));
		g_strfreev(keyval);
	}
	g_regex_unref(regex);
}

/* Drag and drop callback to simulate ACTION_SEND intents */
static gboolean on_drop(GtkDropTarget *target, const GValue *value, double x, double y, gpointer user_data)
{
	const char *data = g_value_get_string(value);
	if (!data || !*data) {
		return FALSE;
	}

	JNIEnv *env = get_jni_env();
	jobject intent = J_new__Intent(env);
	_SET_OBJ_FIELD(intent, "action", "Ljava/lang/String;", _JSTRING("android.intent.action.SEND"));
	_SET_OBJ_FIELD(intent, "data", "Landroid/net/Uri;", J__Uri__parse(env, _JSTRING(data)));

	jobject activity = J__Context__resolveActivityInternal(env, intent);
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
	}
	if (!activity) {
		fprintf(stderr, "failed to resolve activity to handle URI: %s\n", data);
		return FALSE;
	}
	activity_start(env, activity);
	return TRUE;
}

/* The framework on the boot class path: its classes come pre-linked from the
 * boot image, file-backed and shared between ATL processes, instead of being
 * loaded from dex in every process. Set as BOOTCLASSPATH, not with
 * -Xbootclasspath/a:, because the dex2oat processes ART starts for the apps'
 * dex files read the boot class path from there; with another one they take
 * the boot image for stale and delete it. The jars before api-impl.jar are
 * ART's default list (art/runtime/parsed_options.cc). An existing
 * BOOTCLASSPATH is kept; ATL_FRAMEWORK_ON_CLASSPATH=1 loads the framework
 * from java.class.path only, as before. */
static void put_framework_on_boot_class_path(const char *dex_install_dir, const char *api_impl_jar)
{
	static const char *art_jars[] = {
		"core-oj", "apachehttp", "apache-xml", "bouncycastle", "core-junit",
		"core-libart", "hamcrest", "junit-runner", "okhttp", "wolfssljni",
	};

	if (getenv("BOOTCLASSPATH") || getenv("ATL_FRAMEWORK_ON_CLASSPATH"))
		return;
	char *art_dir_path = g_strdup_printf("%s/art", dex_install_dir);
	char *art_dir = realpath(art_dir_path, NULL);
	char *api_impl = realpath(api_impl_jar, NULL);
	g_free(art_dir_path);
	if (!art_dir || !api_impl) {
		fprintf(stderr, "can't resolve the boot class path, the framework stays on java.class.path\n");
		free(art_dir);
		free(api_impl);
		return;
	}
	GString *bcp = g_string_new(NULL);
	for (size_t i = 0; i < G_N_ELEMENTS(art_jars); i++)
		g_string_append_printf(bcp, "%s/%s-hostdex.jar:", art_dir, art_jars[i]);
	g_string_append(bcp, api_impl);
	setenv("BOOTCLASSPATH", bcp->str, 1);
	g_string_free(bcp, TRUE);
	free(art_dir);
	free(api_impl);
}

char *find_jar_or_die(char *builddir_path, char *installed_path, char *install_prefix)
{
	char *path;

	if (getenv("RUN_FROM_BUILDDIR")) {
		path = strdup(builddir_path); // for running out of builddir; using strdup so we can always safely call free on this
	} else {
		path = g_strdup_printf("%s/%s", install_prefix, installed_path);
	}

	if (access(path, F_OK) < 0) {
		fprintf(stderr, "error: can't stat %s (%s)\n",
		        path, strerror(errno));
		exit(1);
	}

	return path;
}

static gboolean install_dbus_service_file(const char *package_name, const char *exec_cmd)
{
	if (g_getenv("FLATPAK_ID"))
		return FALSE;
	const char *user_data_dir = g_get_user_data_dir();
	char *service_dir = g_build_filename(user_data_dir, "dbus-1", "services", NULL);
	if (g_mkdir_with_parents(service_dir, 0755)) {
		fprintf(stderr, "could not create D-Bus service directory %s\n", service_dir);
		g_free(service_dir);
		return FALSE;
	}
	char *service_name = g_strdup_printf("%s.service", package_name);
	char *service_path = g_build_filename(service_dir, service_name, NULL);
	g_free(service_dir);
	g_free(service_name);

	GString *service_file = g_string_new("[D-BUS Service]\n");
	g_string_append_printf(service_file, "Name=%s\n", package_name);
	g_string_append_printf(service_file, "Exec=%s --dbus-activated\n", exec_cmd);

	GError *error = NULL;
	if (!g_file_set_contents(service_path, service_file->str, -1, &error)) {
		fprintf(stderr, "could not write D-Bus service file %s: %s\n", service_path, error->message);
		g_error_free(error);
		g_string_free(service_file, TRUE);
		g_free(service_path);
		return FALSE;
	}
	g_string_free(service_file, TRUE);
	g_free(service_path);
	reload_dbus_config();

	return TRUE;
}

/* split APKs (files after the first) go to <installed apk>.splits/, replacing those of an
 * earlier install; returns their paths, each after a space, for the launcher's command line */
static char *install_split_apks(GFile *dest, GFile **files, gint nfiles)
{
	char *dest_path = g_file_get_path(dest);
	char *dir = g_strdup_printf("%s.splits", dest_path);
	g_free(dest_path);

	GDir *old = g_dir_open(dir, 0, NULL);
	if (old) {
		const char *name;
		while ((name = g_dir_read_name(old))) {
			char *path = g_build_filename(dir, name, NULL);
			g_unlink(path);
			g_free(path);
		}
		g_dir_close(old);
		g_rmdir(dir);
	}

	GString *paths = g_string_new("");
	if (nfiles > 1)
		g_mkdir_with_parents(dir, 0755);
	for (int i = 1; i < nfiles; i++) {
		char *name = g_file_get_basename(files[i]);
		char *path = g_build_filename(dir, name, NULL);
		GFile *split = g_file_new_for_path(path);
		GError *err = NULL;
		printf("installing split %s to %s\n", name, path);
		g_file_copy(files[i], split, G_FILE_COPY_OVERWRITE, NULL, NULL, NULL, &err);
		if (err) {
			fprintf(stderr, "error copying split apk: %s\n", err->message);
			g_error_free(err);
		}
		g_string_append_printf(paths, " %s", path);
		g_object_unref(split);
		g_free(path);
		g_free(name);
	}
	g_free(dir);
	return g_string_free(paths, FALSE);
}

/* --compile-only (docs/performance.md, "Compiling in the background"): the class loader the app's
 * start creates (ATLLoadedApp), which makes ART run dex2oat for its dex files exactly as at the
 * start: same paths, boot image and class loader context, so the start finds the result. Nothing
 * of the app runs. Exit status 0 when every dex file now has compiled code, 75 (EX_TEMPFAIL) when
 * not: another process compiled it at the same time (art_standalone's per-oat lock), or dex2oat
 * failed or was stopped. */
static void compile_only(JNIEnv *env)
{
	jboolean compiled = JNI_FALSE;
	jclass loaded_app = (*env)->FindClass(env, "android/atl/ATLLoadedApp");
	jmethodID compile = loaded_app ? (*env)->GetStaticMethodID(env, loaded_app, "compilePrimaryApplication", "()Z") : NULL;
	if (compile)
		compiled = (*env)->CallStaticBooleanMethod(env, loaded_app, compile);
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
		compiled = JNI_FALSE;
	}
	fflush(stdout);
	fflush(stderr);
	/* not exit(): the runtime's destructors are not meant to run with the VM still up */
	_exit(compiled ? 0 : 75);
}

/* see the start of the app in open(): the first process to lock its data directory is the app */
static gboolean instance_lock_take(const char *data_dir)
{
	g_mkdir_with_parents(data_dir, 0755);
	char *path = g_build_filename(data_dir, ".atl-instance.lock", NULL);
	/* "e": close on exec, so started helpers do not keep the lock; kept open for the process' lifetime */
	FILE *file = fopen(path, "ae");
	g_free(path);
	if (!file)
		return TRUE; /* cannot tell; do not block the start */
	/* not flock(): <sys/file.h> declares open() on glibc. Only "locked by another process"
	 * means running; any other error (no lock support) must not block the start. */
	if (lockf(fileno(file), F_TLOCK, 0) == 0)
		return TRUE;
	return errno != EAGAIN && errno != EACCES;
}

/* Asks the running process of this app id to show itself, like a launcher would: Open for a
 * URI, otherwise Activate (which starts the main activity again in a hidden window). */
static gboolean hand_over_to_running_instance(const char *id, struct jni_callback_data *d)
{
	if (d->apk_main_activity_class || d->extra_string_keys)
		fprintf(stderr, "warning: %s is already running; -l and -e are not passed on to it\n", id);
	GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);
	if (!bus)
		return FALSE;
	/* the other process may still be starting and not own the name yet */
	char *owner = NULL;
	for (int i = 0; i < 50 && !owner; i++) {
		GVariant *reply = g_dbus_connection_call_sync(bus, "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "GetNameOwner",
		                                              g_variant_new("(s)", id), G_VARIANT_TYPE("(s)"), G_DBUS_CALL_FLAGS_NONE, 1000, NULL, NULL);
		if (reply) {
			g_variant_get(reply, "(s)", &owner);
			g_variant_unref(reply);
			if (!g_strcmp0(owner, g_dbus_connection_get_unique_name(bus))) /* ourselves: no one to hand over to */
				g_clear_pointer(&owner, g_free);
		} else {
			g_usleep(200 * 1000);
		}
	}
	gboolean ok = FALSE;
	if (owner) {
		char *path = g_strdelimit(g_strdup_printf("/%s", id), ".", '/');
		g_strdelimit(path, "-", '_');
		fprintf(stderr, "%s is already running; asking it to show its window\n", id);
		GVariant *ret;
		if (uri_option && *uri_option) {
			const char *uris[] = {uri_option, NULL};
			ret = g_dbus_connection_call_sync(bus, owner, path, "org.freedesktop.Application", "Open",
			                                  g_variant_new("(^asa{sv})", uris, NULL), NULL, G_DBUS_CALL_FLAGS_NONE, 5000, NULL, NULL);
		} else {
			ret = g_dbus_connection_call_sync(bus, owner, path, "org.freedesktop.Application", "Activate",
			                                  g_variant_new("(a{sv})", NULL), NULL, G_DBUS_CALL_FLAGS_NONE, 5000, NULL, NULL);
		}
		ok = ret != NULL;
		if (ret)
			g_variant_unref(ret);
		g_free(path);
		g_free(owner);
	}
	if (!ok)
		fprintf(stderr, "%s is already running, but could not be reached\n", id);
	g_object_unref(bus);
	return ok;
}

/* -w/-h, or else the size of the built-in or smallest monitor in logical pixels (Phosh then maximizes the window,
 * and Display and the Configuration follow its real size, see android_content_Context.c) */
static void get_window_size(struct jni_callback_data *d, int *width, int *height)
{
	*width = 960;
	*height = 540;
	/* the built-in panel (eDP, DSI, LVDS) if there is one, else the smallest monitor: an external
	 * display must not make the app start at its size */
	GdkDisplay *display = gdk_display_get_default();
	GListModel *monitors = display ? gdk_display_get_monitors(display) : NULL;
	gboolean found_builtin = FALSE;
	guint64 smallest_area = G_MAXUINT64;
	for (guint i = 0; monitors && i < g_list_model_get_n_items(monitors); i++) {
		GdkMonitor *monitor = g_list_model_get_item(monitors, i);
		GdkRectangle geometry;
		gdk_monitor_get_geometry(monitor, &geometry);
		const char *connector = gdk_monitor_get_connector(monitor);
		gboolean builtin = connector && (g_str_has_prefix(connector, "eDP") || g_str_has_prefix(connector, "DSI") || g_str_has_prefix(connector, "LVDS"));
		guint64 area = (guint64)geometry.width * geometry.height;
		if (geometry.width > 0 && geometry.height > 0 && !found_builtin && (builtin || area < smallest_area)) {
			*width = geometry.width;
			*height = geometry.height;
			smallest_area = area;
			found_builtin = builtin;
		}
		g_object_unref(monitor);
	}
	if (d->window_width)
		*width = d->window_width;
	if (d->window_height)
		*height = d->window_height;
}

/* the compositor suspends a window it does not show (covered by another app, screen locked):
 * the app's frames wait meanwhile, see Choreographer.setWindowSuspended() */
static void window_state_changed(GdkSurface *surface, GParamSpec *pspec, gpointer user_data)
{
	static int was_suspended = -1;
	int suspended = !!(gdk_toplevel_get_state(GDK_TOPLEVEL(surface)) & GDK_TOPLEVEL_STATE_SUSPENDED);
	if (suspended == was_suspended)
		return;
	was_suspended = suspended;
	JNIEnv *env = get_jni_env();
	jclass choreographer = (*env)->FindClass(env, "android/view/Choreographer");
	jmethodID set_window_suspended = choreographer ? (*env)->GetStaticMethodID(env, choreographer, "setWindowSuspended", "(Z)V") : NULL;
	if (set_window_suspended)
		(*env)->CallStaticVoidMethod(env, choreographer, set_window_suspended, (jboolean)suspended);
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
		(*env)->ExceptionClear(env);
	}
	if (choreographer)
		(*env)->DeleteLocalRef(env, choreographer);
}

static void window_realized(GtkWidget *window, gpointer user_data)
{
	GdkSurface *surface = gtk_native_get_surface(GTK_NATIVE(window));
	g_signal_connect(surface, "notify::state", G_CALLBACK(window_state_changed), NULL);
}

static void open(GtkApplication *app, GFile **files, gint nfiles, const gchar *hint, struct jni_callback_data *d)
{
	if (app_starting && !window) { // the bus name is owned early when D-Bus activated
		fprintf(stderr, "ignoring a D-Bus open request while the app starts\n");
		return;
	}
	if (window) { // this is not the first launch, but a DBus request to open an URI in the running app
		fprintf(stderr, "opening uri over DBus %p\n", files[0]);
		char *uri = g_file_get_uri(files[0]);
		JNIEnv *env = get_jni_env();
		fprintf(stderr, "opening uri over DBus: %s\n", uri);
		jobject activity = J__Activity__createMainActivity(env,
		                                                   _JSTRING(d->apk_main_activity_class),
		                                                   _INTPTR(window), _JSTRING(uri));
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);
		if (activity) // NULL: an open singleTop/singleTask activity got the URI through onNewIntent
			activity_start(env, activity);
		gtk_window_present(GTK_WINDOW(window));
		return;
	}
	char *dex_install_dir;
	char *api_impl_jar;
	char *test_runner_jar = NULL;
	char *framework_res_apk = NULL;
	const char *package_name;
	int ret;
	jobject activity_object;
	jobject application_object;

	char **apk_classpaths = g_new0(gchar *, nfiles + 1); // +1 for NULL terminator for g_strjoinv
	char *apk_name = g_file_get_basename(files[0]);
	for (int i = 0; i < nfiles; i++) {
		apk_classpaths[i] = g_file_get_path(files[i]);
		if (apk_classpaths[i] == NULL) {
			fprintf(stderr, "error: the specified file path (%s) doesn't seem to be valid\n", g_file_get_uri(files[i]));
			exit(1);
		}
		if (access(apk_classpaths[i], F_OK) < 0) {
			fprintf(stderr, "error: the specified file path (%s) doesn't seem to exist (%m)\n", apk_classpaths[i]);
			exit(1);
		}
	}
	char *apk_classpath = g_strjoinv(":", apk_classpaths);
	g_free(apk_classpaths);

	Dl_info libart_so_dl_info;
	// JNI_CreateJavaVM chosen arbitrarily, what matters is that it's a symbol exported by by libart.so
	// TODO: we shouldn't necessarily count on art being installed in the same prefix as we are
	void *_JNI_CreateJavaVM = dlsym(RTLD_NEXT, "JNI_CreateJavaVM");
	dladdr(_JNI_CreateJavaVM, &libart_so_dl_info);
	// make sure we didn't get NULL
	if (libart_so_dl_info.dli_fname) {
		// it's simpler if we can modify the string, so strdup it
		char *libart_so_full_path = strdup(libart_so_dl_info.dli_fname);
		*strrchr(libart_so_full_path, '/') = '\0'; // now we should have something like /usr/lib64/art
		dex_install_dir = g_strdup_printf("%s/%s", libart_so_full_path, REL_DEX_INSTALL_PATH);
		free(libart_so_full_path);
	} else {
		fprintf(stderr, "error: couldn't find art install path\n");
		exit(1);
	}

	char *app_data_dir_base = getenv("ANDROID_APP_DATA_DIR");
	if (!app_data_dir_base) {
		const char *user_data_dir = g_get_user_data_dir();
		if (user_data_dir) {
			app_data_dir_base = g_strdup_printf("%s/android_translation_layer", user_data_dir);
			ret = mkdir(app_data_dir_base, DEFFILEMODE | S_IXUSR | S_IXGRP | S_IXOTH);
			if (ret) {
				if (errno != EEXIST) {
					fprintf(stderr, "error: ANDROID_APP_DATA_DIR not set, and the default directory (%s) couldn't be created (error: %s)\n", app_data_dir_base, strerror(errno));
					exit(1);
				}
			}
		} else {
			fprintf(stderr, "error: ANDROID_APP_DATA_DIR not set, and HOME is not set either so we can't construct the default path\n");
			exit(1);
		}
	}

	// TODO: we should possibly use the app id instead, but we don't currently have a way to get that soon enough
	// arguably both the app id and the apk name might have an issue with duplicates, but if two apks use the same app id, chances are it's less of an issue than when two apks have the same name
	// !IMPORTANT! Unity can't comprehend that a directory name could end in .apk, so we have to avoid that here by adding `_`
	app_data_dir = g_strdup_printf("%s/%s_/", app_data_dir_base, apk_name);
	gboolean app_data_dir_existed = g_file_test(app_data_dir, G_FILE_TEST_EXISTS);

	uninstall_apk_path = g_file_get_path(files[0]);
	uninstall_data_dir = g_strdup(app_data_dir);
	uninstall_data_dir_base = g_strdup(app_data_dir_base);
	char *apk_dir = g_path_get_dirname(uninstall_apk_path);
	char *installed_apks_dir = g_build_filename(app_data_dir_base, "_installed_apks_", NULL);
	/* only what --install put there, never an apk the user started from elsewhere */
	uninstall_allowed = !strcmp(apk_dir, installed_apks_dir) &&
	                    strcmp(g_application_get_application_id(G_APPLICATION(app)), "com.example.demo_application");
	g_free(apk_dir);
	g_free(installed_apks_dir);
	if (d->uninstall) {
		if (!uninstall_allowed) {
			fprintf(stderr, "error: --uninstall needs an apk installed with --install and --gapplication-app-id\n");
			exit(1);
		}
		ask_uninstall(G_APPLICATION(app));
		return;
	}
	gboolean in_flatpak = g_file_test("/.flatpak-info", G_FILE_TEST_EXISTS);
	if (d->dbus_activated && !d->install && !d->compile_only && (uninstall_allowed || in_flatpak)) {
		enum dbus_request request = dbus_activation_request(G_APPLICATION(app));
		/* launcher actions that must not start the app first */
		if ((request == DBUS_REQUEST_UNINSTALL && uninstall_allowed) || (request == DBUS_REQUEST_APP_INFO && in_flatpak)) {
			unifiedpush_connector_refuse();
			if (request == DBUS_REQUEST_UNINSTALL)
				uninstall_pending = TRUE;
			else
				app_info_pending = TRUE;
			g_application_hold(G_APPLICATION(app));
			return;
		}
	}
	/* One process per app, as on Android: the app may still run without a window (a foreground
	 * service keeps it, see Service.startForeground), and a second process would use the same
	 * data directory. A lock on the data directory decides which process is the app; the bus
	 * name only says where to hand over (the running one owns the app id once it started, see
	 * RequestName below; a D-Bus activated start may already own it itself). */
	/* not for installs: the installer service stages every apk under the same name */
	if (!(d->install || d->install_internal || d->install_ask || d->install_flatpak || d->compile_only) && !instance_lock_take(app_data_dir)) {
		const char *id = g_application_get_application_id(G_APPLICATION(app));
		if (!strcmp(id, "com.example.demo_application")) {
			fprintf(stderr, "this apk is already running; start it with --gapplication-app-id to hand over to it\n");
			exit(1);
		}
		exit(hand_over_to_running_instance(id, d) ? 0 : 1);
	}
	app_starting = TRUE;

	/* --compile-only leaves the data directory alone: the app's first start may look at it */
	ret = d->compile_only ? 0 : mkdir(app_data_dir, DEFFILEMODE | S_IXUSR | S_IXGRP | S_IXOTH);
	if (ret && errno != EEXIST) {
		fprintf(stderr, "can't create app data dir %s (%s)\n", app_data_dir, strerror(errno));
		exit(1);
	}

	// check for jars and apks  in './' (if running from builddir), or in system install path
	api_impl_jar = find_jar_or_die(API_IMPL_JAR_PATH_LOCAL, REL_API_IMPL_JAR_INSTALL_PATH, dex_install_dir);
	framework_res_apk = find_jar_or_die(FRAMEWORK_RES_PATH_LOCAL, REL_FRAMEWORK_RES_INSTALL_PATH, dex_install_dir);
	if (d->apk_instrumentation_class)
		test_runner_jar = find_jar_or_die(TEST_RUNNER_JAR_PATH_LOCAL, REL_TEST_RUNNER_JAR_INSTALL_PATH, dex_install_dir);

	char *api_impl_natives_dir = g_strdup_printf("%s/%s", dex_install_dir, REL_API_IMPL_NATIVES_INSTALL_PATH);

	char *app_lib_dir = malloc(strlen(app_data_dir) + strlen("/lib") + 1); // +1 for NULL
	strcpy(app_lib_dir, app_data_dir);
	strcat(app_lib_dir, "/lib");
	// create lib dir
	if (!d->compile_only)
		mkdir(app_lib_dir, DEFFILEMODE | S_IXUSR | S_IXGRP | S_IXOTH);

	// Apps which extract libraries on their own can place them anywhere in app_data_dir. Therefore, we add app_data_dir/** to the
	// BIONIC_LD_LIBRARY_PATH. While app_data_dir/lib is already matched by the wildcard, it needs to be specified again to allow loading
	// libraries by libname from app_data_dir/lib
	char *ld_path = getenv("BIONIC_LD_LIBRARY_PATH");
	ld_path = (ld_path ? ld_path : "");
	// The cache directory (Context.getCacheDir) is outside of app_data_dir; libraries extracted there are loaded by absolute path as well
	// (microG's maps backend extracts libmapbox-gl.so to <cache dir>/.gmscore).
	char *app_cache_dirs = g_build_filename(g_get_user_cache_dir(), "android_translation_layer", NULL);
	ld_path = g_strdup_printf("%s:%s**:%s/**:%s", app_lib_dir, app_data_dir, app_cache_dirs, ld_path);
	g_free(app_cache_dirs);
	// calling directly into the shim bionic linker to whitelist the app's lib dir as containing bionic-linked libraries
	dl_parse_library_path(ld_path, ":");
	g_free(ld_path);

	put_framework_on_boot_class_path(dex_install_dir, api_impl_jar);
	JNIEnv *env = create_vm(api_impl_jar, apk_classpath, framework_res_apk, test_runner_jar, api_impl_natives_dir, app_lib_dir, d->sdk_int, d->extra_jvm_options);

	free(app_lib_dir);

	if (d->compile_only)
		compile_only(env);

	int window_width, window_height;
	get_window_size(d, &window_width, &window_height);
	jclass display_class = _CACHED_CLASS(Display);
	_SET_STATIC_INT_FIELD(display_class, "window_width", window_width);
	_SET_STATIC_INT_FIELD(display_class, "window_height", window_height);
	/* the app gets the output's scale as its density and is drawn at the output's resolution, see
	 * atl_rotate_box.c; DisplayMetrics may have read Display.scale before it was set */
	float display_scale = atl_display_scale();
	(*env)->SetStaticFloatField(env, display_class, _STATIC_FIELD_ID(display_class, "scale", "F"), display_scale);
	jclass display_metrics_class = (*env)->FindClass(env, "android/util/DisplayMetrics");
	_SET_STATIC_INT_FIELD(display_metrics_class, "DENSITY_DEVICE", (int)round(160 * display_scale));
	_SET_STATIC_INT_FIELD(display_metrics_class, "DENSITY_DEVICE_STABLE", (int)round(160 * display_scale));
	printf("display scale %g (densityDpi %d)\n", display_scale, (int)round(160 * display_scale));
	(*env)->SetStaticBooleanField(env, display_class, _STATIC_FIELD_ID(display_class, "window_size_explicit", "Z"), d->window_width && d->window_height);

	/* -- register our JNI library under the appropriate classloader -- */

	/* 'android/view/View' is part of the "hax.dex" package, any other class from that package would serve just as well */
	jobject class_loader = J__Class__getClassLoader(env, _CACHED_CLASS(View));
	/* for a class on the boot class path that is the BootClassLoader, which
	 * finds no libraries; without a class loader Runtime searches
	 * java.library.path and registers the library for the boot class path */
	jclass boot_class_loader = (*env)->FindClass(env, "java/lang/BootClassLoader");
	if (boot_class_loader && (*env)->IsInstanceOf(env, class_loader, boot_class_loader))
		class_loader = NULL;
	if ((*env)->ExceptionCheck(env))
		(*env)->ExceptionClear(env);

	jobject java_runtime = J__Runtime__getRuntime(env);

	/* this method is private, but it seems we get away with calling it from C */
	J__Runtime__loadLibrary(env, java_runtime, _JSTRING("translation_layer_main"), class_loader);

	// some apps need the apk path since they directly read their apk
	apk_path = strdup(apk_classpath);

	(*env)->GetJavaVM(env, &jvm);

	/* -- misc -- */

	window = gtk_application_window_new(app);
	GtkWidget *stack = gtk_stack_new();
	gtk_stack_set_transition_type(GTK_STACK(stack), GTK_STACK_TRANSITION_TYPE_SLIDE_LEFT_RIGHT);
	/* dialogs are layers over the activities, see android_app_Dialog.c */
	GtkWidget *overlay = gtk_overlay_new();
	gtk_overlay_set_child(GTK_OVERLAY(overlay), stack);
	/* a box around everything, to show the app turned when it asks for landscape */
	GtkWidget *rotate_box = atl_rotate_box_new(overlay);
	atl_window_rotate_box = ATL_ROTATE_BOX(rotate_box);
	gtk_window_set_child(GTK_WINDOW(window), rotate_box);
	g_object_set_data(G_OBJECT(window), "activity-stack", stack);
	g_object_set_data(G_OBJECT(window), "dialog-overlay", overlay);

	const char *disable_decoration_env = getenv("ATL_DISABLE_WINDOW_DECORATIONS");
	gboolean decorated;
	if (disable_decoration_env)
		decorated = !strcmp(disable_decoration_env, "0") || !strcmp(disable_decoration_env, "false");
	else { // by default only enable decorations if there are any action buttons to show in the title bar
		char *decoration_layout;
		g_object_get(G_OBJECT(gtk_settings_get_default()), "gtk-decoration-layout", &decoration_layout, NULL);
		GString *gstring = g_string_new_take(decoration_layout);
		g_string_replace(gstring, "appmenu", "", 0); // ignore appmenu button
		g_string_replace(gstring, "menu", "", 0);    // ignore menu button
		g_string_replace(gstring, ":", "", 0);       // ignore separation colon
		decorated = gstring->len > 0;
		g_string_free(gstring, TRUE);
	}
	gtk_window_set_decorated(GTK_WINDOW(window), decorated);
	g_signal_connect(window, "realize", G_CALLBACK(window_realized), NULL);

	if (getenv("ATL_FORCE_FULLSCREEN"))
		gtk_window_fullscreen(GTK_WINDOW(window));

	// Load default css stylesheet
	GtkCssProvider *cssProvider = gtk_css_provider_new();
	load_stylesheet(cssProvider, "/com/gitlab/android-translation-layer/android-translation-layer/default-stylesheet.css");
	gtk_style_context_add_provider_for_display(gdk_display_get_default(), GTK_STYLE_PROVIDER(cssProvider), GTK_STYLE_PROVIDER_PRIORITY_APPLICATION);

	prepare_main_looper(env);

	/* extract native libraries from apk*/
	if (!getenv("ATL_SKIP_NATIVES_EXTRACTION") && !d->install_ask && !d->install_flatpak) // these only read the apk
		extract_from_apk("lib/" NATIVE_ARCH "/", "lib/");

	/* installing only reads the apk: the app's own Application, content providers and main activity
	 * would run its code, which may crash or never return, and then no launcher is written */
	gboolean installing = d->install || d->install_internal || d->install_ask || d->install_flatpak;
	if (installing) {
		application_object = J__Application__create_for_installer(env);
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);
		if (d->install_flatpak && !d->install_ask)
			install_flatpak(d, env, application_object, files, nfiles, app_data_dir_existed);
	} else {
		set_process_name(env);
		// construct Application
		application_object = J__Context__createApplication(env, _INTPTR(window));
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);

		J__ContentProvider__createContentProviders(env);
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);

		J__Application__onCreate(env, application_object);
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);

		// as on Android, a push message that started the app reaches it after Application.onCreate
		unifiedpush_connector_drain();
	}

	if (d->apk_instrumentation_class) {
		if (d->apk_main_activity_class) {
			fprintf(stderr, "error: both --instrument and --launch-activity supplied, exiting\n");
			exit(1);
		}

		jobject intent = NULL;

		if (d->extra_string_keys) {
			intent = J_new__Intent(env);
			parse_string_extras(env, d->extra_string_keys, intent);
		}

		atl_instrumentation_running = TRUE;
		J__Instrumentation__create(env, _JSTRING(d->apk_instrumentation_class), intent);

		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);
	}

	// construct main Activity
	if (!d->apk_instrumentation_class && !installing) {
		activity_object = J__Activity__createMainActivity(env, _JSTRING(d->apk_main_activity_class),
		                                                  _INTPTR(window), (uri_option && *uri_option) ? _JSTRING(uri_option) : NULL);
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);
		if (uri_option)
			g_free(uri_option);

		if (d->extra_string_keys) {
			jobject intent = _GET_OBJ_FIELD(activity_object, "intent", "Landroid/content/Intent;");
			parse_string_extras(env, d->extra_string_keys, intent);
			g_strfreev(d->extra_string_keys);
		}
	}
	/* -- set the window title and app icon -- */

	if (!d->apk_instrumentation_class) {
		jstring package_name_jstr = J__Context__getPackageName(env, application_object);
		package_name = package_name_jstr ? _CSTRING(package_name_jstr) : NULL;
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);
	}

	jstring app_icon_path_jstr = J__Application__get_app_icon_path(env, application_object);
	const char *app_icon_path = app_icon_path_jstr ? _CSTRING(app_icon_path_jstr) : NULL;
	if ((*env)->ExceptionCheck(env))
		(*env)->ExceptionDescribe(env);

	if (d->install_ask && !d->apk_instrumentation_class) {
		ask_install(app, d, env, application_object, files, nfiles, package_name, app_icon_path, app_data_dir_base, app_data_dir_existed);
		return;
	}

	if (d->install || d->install_internal) {
		if (d->apk_instrumentation_class) {
			fprintf(stderr, "error: --instrument supplied together with --install, exiting\n");
			exit(1);
		}

		XdpPortal *portal = xdp_portal_new();

		jstring app_label_jstr = J__Application__get_app_label(env, application_object);
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);
		const char *app_label = app_label_jstr ? _CSTRING(app_label_jstr) : NULL;
		/* the portal rejects an empty name and never calls back */
		if (!app_label || !*app_label)
			app_label = package_name;

		GVariant *icon_serialized = NULL;
		if (!d->install_internal) {
			GBytes *icon_bytes = app_icon_bytes(env, application_object, app_icon_path);
			GIcon *icon = g_bytes_icon_new(icon_bytes);
			icon_serialized = g_icon_serialize(icon);
			g_object_unref(icon);
			g_bytes_unref(icon_bytes);
		}

		gchar *dest_name = g_strdup_printf("%s.apk", package_name);
		GFile *dest = g_file_new_build_filename(app_data_dir_base, "_installed_apks_", d->install_internal ? dest_name : apk_name, NULL);
		free(dest_name);
		printf("installing %s to %s\n", apk_name, g_file_get_path(dest));
		g_file_make_directory(g_file_get_parent(dest), NULL, NULL);
		GError *err = NULL;
		g_file_copy(files[0], dest, G_FILE_COPY_OVERWRITE, NULL, NULL, NULL, &err);
		if (err)
			fprintf(stderr, "error copying apk: %s\n", err->message);
		char *split_paths = install_split_apks(dest, files, nfiles);

		if (d->install_internal)
			exit(0);

		jstring supported_mime_types_jstr = J__Application__get_supported_mime_types(env, application_object);
		const char *supported_mime_types = supported_mime_types_jstr ? _CSTRING(supported_mime_types_jstr) : NULL;
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);

		/* the D-Bus service file needs an absolute path, dbus-daemon does not search PATH */
		GString *exec_cmd = g_string_new("/usr/bin/env ");
		char *prgname = g_strdup(d->prgname);
		if (getenv("RUN_FROM_BUILDDIR")) {
			/* not `env -C`, which busybox env lacks: the build directory goes into RUN_FROM_BUILDDIR,
			 * main() changes into it, and the program path is made absolute */
			printf("WARNING: RUN_FROM_BUILDDIR set and --install given: using current directory in desktop entry\n");
			char *cwd = g_get_current_dir();
			g_string_append_printf(exec_cmd, "RUN_FROM_BUILDDIR=%s ", cwd);
			if (strchr(prgname, '/')) {
				g_free(prgname);
				prgname = g_canonicalize_filename(d->prgname, cwd);
			}
			g_free(cwd);
		}
		char *envs[] = {"LD_LIBRARY_PATH", "ANDROID_APP_DATA_DIR", "ATL_UGLY_ENABLE_LOCATION", "ATL_UGLY_ENABLE_MICROPHONE", "ATL_UGLY_ENABLE_CAMERA", "ATL_CAMERA_PORTAL", "ATL_UGLY_DISABLE_WEBVIEW", "ATL_DISABLE_WINDOW_DECORATIONS", "ATL_FORCE_FULLSCREEN", "ATL_IS_AUTOMOTIVE", "ATL_IS_TELEVISION", "ATL_IS_WATCH", "ATL_GMS_STUB"};
		for (int i = 0; i < ARRAY_SIZE(envs); i++) {
			if (getenv(envs[i])) {
				g_string_append_printf(exec_cmd, "%s=%s ", envs[i], getenv(envs[i]));
			}
		}
		g_string_append_printf(exec_cmd, "%s ", prgname);
		g_free(prgname);
		g_string_append_printf(exec_cmd, "--gapplication-app-id %s ", package_name);
		if (d->apk_main_activity_class)
			g_string_append_printf(exec_cmd, "-l %s ", d->apk_main_activity_class);
		if (d->window_width)
			g_string_append_printf(exec_cmd, "-w %d ", d->window_width);
		if (d->window_height)
			g_string_append_printf(exec_cmd, "-h %d ", d->window_height);
		if (d->sdk_int)
			g_string_append_printf(exec_cmd, "--sdk-int %s ", d->sdk_int);
		g_string_append_printf(exec_cmd, "%s%s", g_file_get_path(dest), split_paths);
		g_free(split_paths);

		gboolean dbus_activatable = install_dbus_service_file(package_name, exec_cmd->str);

		GString *desktop_entry = g_string_new("[Desktop Entry]\n"
		                                      "Type=Application\n"
		                                      "StartupNotify=true\n"
		                                      "X-Purism-FormFactor=Workstation;Mobile;\n");
		if (dbus_activatable)
			g_string_append(desktop_entry, "DBusActivatable=true\n");
		g_string_append_printf(desktop_entry, "Exec=%s --uri %%u\n", exec_cmd->str);
		if (supported_mime_types)
			g_string_append_printf(desktop_entry, "MimeType=%s\n", supported_mime_types);
		if (dbus_activatable) { // not in a Flatpak sandbox
			/* shown in the launcher's context menu, e.g. a long press in Phosh's app grid */
			g_string_append_printf(desktop_entry, "Actions=uninstall;\n\n[Desktop Action uninstall]\nName=Uninstall\nExec=%s --uninstall\n", exec_cmd->str);
			install_launcher_file(portal, package_name, app_label, icon_serialized, app_data_dir_base, desktop_entry);
		}
		g_string_free(exec_cmd, TRUE);
		struct dynamic_launcher_callback_data *cb_data = g_new(struct dynamic_launcher_callback_data, 1);
		cb_data->desktop_file_id = g_strdup_printf("%s.desktop", package_name);
		cb_data->desktop_entry = g_string_free(desktop_entry, FALSE);
		printf("installing %s\n\n%s\n", cb_data->desktop_file_id, cb_data->desktop_entry);
		xdp_portal_dynamic_launcher_prepare_install(portal, NULL, app_label, icon_serialized, XDP_LAUNCHER_APPLICATION, NULL, TRUE, TRUE, NULL, dynamic_launcher_ready_callback, cb_data);
		return;
	}

	if (!d->apk_instrumentation_class) {
		gtk_window_set_title(GTK_WINDOW(window), package_name);
		jstring app_label_jstr = J__Application__get_app_label(env, application_object);
		if ((*env)->ExceptionCheck(env)) {
			(*env)->ExceptionDescribe(env);
			(*env)->ExceptionClear(env);
			app_label_jstr = NULL;
		}
		const char *app_label = app_label_jstr ? _CSTRING(app_label_jstr) : NULL;
		/* without a label (get_app_label then returns the package name) the last part of the
		 * package name: the whole name rarely fits into 15 bytes */
		bool has_label = app_label && *app_label && g_strcmp0(app_label, package_name);
		if (!has_label || !set_comm(app_label)) {
			const char *last = package_name ? strrchr(package_name, '.') : NULL;
			set_comm(last && last[1] ? last + 1 : package_name);
		}
	}
	gtk_window_set_default_size(GTK_WINDOW(window), window_width, window_height);
	g_signal_connect(window, "close-request", G_CALLBACK(app_exit), env);

	GtkWidget *header_bar = gtk_header_bar_new();
	GtkWidget *back_button = back_button_new();

	gtk_header_bar_pack_start(GTK_HEADER_BAR(header_bar), back_button);
	gtk_window_set_titlebar(GTK_WINDOW(window), header_bar);
	navigation_setup(GTK_WINDOW(window), back_button);
	GtkDropTarget *drop_target = gtk_drop_target_new(G_TYPE_STRING, GDK_ACTION_COPY);
	g_signal_connect(drop_target, "drop", G_CALLBACK(on_drop), NULL);
	gtk_widget_add_controller(window, GTK_EVENT_CONTROLLER(drop_target));
	g_mutex_lock(&dbus_request_mutex);
	char *activation_token = g_steal_pointer(&dbus_activation_token);
	g_mutex_unlock(&dbus_request_mutex);
	if (activation_token) { // ends the launcher's startup notification when the window maps
		gtk_window_set_startup_id(GTK_WINDOW(window), activation_token);
		g_free(activation_token);
	}
	gtk_window_present(GTK_WINDOW(window));

	// set package name as application id for window icon on Wayland. Needs a {package_name}.desktop file defining the icon
	const char *app_id = g_application_get_application_id(G_APPLICATION(app));
	GdkToplevel *toplevel = GDK_TOPLEVEL(gtk_native_get_surface(GTK_NATIVE(window)));
	if (GDK_IS_WAYLAND_TOPLEVEL(toplevel) && !d->apk_instrumentation_class && !strcmp(app_id, "com.example.demo_application")) {
		gdk_wayland_toplevel_set_application_id(GDK_WAYLAND_TOPLEVEL(toplevel), package_name);
	}

	update_config_for_window(GTK_WINDOW(window));

	if (!d->apk_instrumentation_class && app_icon_path) {
		char *app_icon_path_full = malloc(strlen(app_data_dir) + 1 + strlen(app_icon_path) + 1); // +1 for /, +1 for NULL
		sprintf(app_icon_path_full, "%s/%s", app_data_dir, app_icon_path);

		extract_from_apk(app_icon_path, app_icon_path);

		GError *error = NULL;
		GList *icon_list = g_list_append(NULL, gdk_texture_new_from_filename(app_icon_path_full, &error));
		if (error) {
			fprintf(stderr, "gdk_texture_new_from_filename: %s\n", error->message);
			g_clear_error(&error);
		}
		icon_override(window, icon_list);
		/* if Gtk sets the icon list to NULL, override it again */
		g_signal_connect_after(window, "realize", G_CALLBACK(icon_override), icon_list);
	}

	if (!d->apk_instrumentation_class) {
		activity_start(env, activity_object);

		g_timeout_add(10, G_SOURCE_FUNC(hacky_on_window_focus_changed_callback), env);
	}

	jobject input_queue_callback = g_object_get_data(G_OBJECT(window), "input_queue_callback");
	if (input_queue_callback) {
		jobject input_queue = g_object_get_data(G_OBJECT(window), "input_queue");

		J__InputQueue__Callback__onInputQueueCreated(env, input_queue_callback, input_queue);
		if ((*env)->ExceptionCheck(env))
			(*env)->ExceptionDescribe(env);
	}

	if (strcmp(app_id, "com.example.demo_application")) {
		// This would normally happen automatically, if the GApplication is not contructed with G_APPLICATION_NON_UNIQUE
		g_dbus_connection_call(g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL),
		                       "org.freedesktop.DBus",
		                       "/org/freedesktop/DBus",
		                       "org.freedesktop.DBus",
		                       "RequestName",
		                       g_variant_new("(su)", app_id, G_BUS_NAME_OWNER_FLAGS_NONE),
		                       G_VARIANT_TYPE("(u)"),
		                       0, -1, NULL, NULL, NULL);
	}
}

static void uninstall_flatpak_cancelled(struct prompt_page *page, gpointer user_data)
{
	fflush(NULL);
	_exit(2);
}

static void uninstall_flatpak_confirmed(struct prompt_page *page, gpointer user_data)
{
	char *id = user_data;
	printf("uninstall-flatpak: removing %s and its data\n", id);
	const char *argv[] = {"flatpak", "uninstall", "--user", "-y", "--noninteractive", "--delete-data", id, NULL};
	int wait_status;
	GError *err = NULL;
	gboolean ok = g_spawn_sync(NULL, (char **)argv, NULL, G_SPAWN_SEARCH_PATH, NULL, NULL, NULL, NULL, &wait_status, &err) &&
	              g_spawn_check_wait_status(wait_status, &err);
	if (!ok) {
		fprintf(stderr, "uninstall-flatpak: %s\n", err->message);
		g_clear_error(&err);
	} else {
		/* the answers given for this app (internet, Bluetooth), so a new install asks again */
		const char *reset_argv[] = {"flatpak", "override", "--user", "--reset", id, NULL};
		if (!g_spawn_sync(NULL, (char **)reset_argv, NULL, G_SPAWN_SEARCH_PATH, NULL, NULL, NULL, NULL, &wait_status, &err) ||
		    !g_spawn_check_wait_status(wait_status, &err)) {
			fprintf(stderr, "uninstall-flatpak: resetting the overrides: %s\n", err->message);
			g_clear_error(&err);
		}
	}
	fflush(NULL);
	_exit(ok ? 0 : 1);
}

/* --uninstall-flatpak, for the installer service: asks like Android, then removes the app's Flatpak
 * with its data. Exit status 0 removed, 2 the user said no, 1 failed. */
static void ask_uninstall_flatpak(GtkApplication *app, struct jni_callback_data *d)
{
	const char *package_name = d->uninstall_flatpak;
	char *apk = flatpak_installed_apk(package_name);
	gboolean installed = !strchr(package_name, '/') && g_file_test(apk, G_FILE_TEST_IS_REGULAR);
	g_free(apk);
	if (!installed) {
		fprintf(stderr, "uninstall-flatpak: %s is not installed as a Flatpak\n", package_name);
		exit(1);
	}
	char *id = g_strconcat(FLATPAK_APP_PREFIX, package_name, NULL);
	char *flatpak_dir = flatpak_user_dir();
	char *desktop_file = g_strdup_printf("%s/exports/share/applications/%s.desktop", flatpak_dir, id);
	GKeyFile *key_file = g_key_file_new();
	char *label = NULL;
	if (g_key_file_load_from_file(key_file, desktop_file, G_KEY_FILE_NONE, NULL))
		label = g_key_file_get_locale_string(key_file, G_KEY_FILE_DESKTOP_GROUP, G_KEY_FILE_DESKTOP_KEY_NAME, NULL, NULL);
	g_key_file_free(key_file);
	g_free(desktop_file);

	g_application_hold(G_APPLICATION(app));
	struct prompt_page *page = prompt_page_new(app, "Uninstall App", NULL, label ? label : package_name, package_name, TRUE);
	GtkIconTheme *theme = gtk_icon_theme_get_for_display(gtk_widget_get_display(GTK_WIDGET(page->window)));
	char *icons = g_build_filename(flatpak_dir, "exports", "share", "icons", NULL);
	gtk_icon_theme_add_search_path(theme, icons);
	g_free(icons);
	if (gtk_icon_theme_has_icon(theme, id)) {
		GtkIconPaintable *icon = gtk_icon_theme_lookup_icon(theme, id, NULL, 128, 1, GTK_TEXT_DIR_NONE, 0);
		prompt_page_set_icon(page, GDK_PAINTABLE(icon));
		g_object_unref(icon);
	}
	char *message = d->installer_name ? g_strdup_printf("%s wants to uninstall this app. Its data will be removed too.", d->installer_name)
	                                  : g_strdup("Do you want to uninstall this app? Its data will be removed too.");
	prompt_page_set_message(page, message);
	g_free(message);
	prompt_page_set_buttons(page, "_Cancel", "_Uninstall", TRUE, uninstall_flatpak_cancelled, uninstall_flatpak_confirmed, id);
	g_free(label);
	g_free(flatpak_dir);
	gtk_window_present(page->window);
}

static void activate(GtkApplication *app, struct jni_callback_data *d)
{
	if (d->uninstall_flatpak) {
		ask_uninstall_flatpak(app, d);
		return;
	}
	if (d->app_info) {
		app_info_show(app, d->app_info, d->prgname);
		return;
	}
	if (d->android_apps) {
		android_apps_show(app, d->prgname);
		return;
	}
	if (app_starting && !window) // D-Bus activation's own request, which started us
		return;
	if (window) { // this is not the first launch, but a DBus activate request to the running app
		if (activity_backlog_empty()) { // the window was closed while a foreground service ran
			JNIEnv *env = get_jni_env();
			jobject activity = J__Activity__createMainActivity(env, _JSTRING(d->apk_main_activity_class), _INTPTR(window), NULL);
			if ((*env)->ExceptionCheck(env))
				(*env)->ExceptionDescribe(env);
			if (activity)
				activity_start(env, activity);
		}
		gtk_window_present(GTK_WINDOW(window));
		return;
	}
	fprintf(stderr, "error: usage: ./android-translation-layer [app.apk] [-l path/to/activity]\n"
	                "you can specify --help to see the list of options\n");
	exit(1);
}

static gboolean option_uri_cb(const gchar *option_name, const gchar *value, gpointer data, GError **error)
{
	fprintf(stderr, "option_uri_cb: %s %s, %p, %p\n", option_name, value, data, error);
	uri_option = g_strdup(value);
	return TRUE;
}

void init_cmd_parameters(GApplication *app, struct jni_callback_data *d)
{
	const GOptionEntry cmd_params[] = {
		/* clang-format off */
		/* long_name | short_name | flags | arg                 | arg_data                     | description                                                                                   | arg_desc */
		{ "launch-activity",  'l', 0, G_OPTION_ARG_STRING,       &d->apk_main_activity_class,   "the fully qualifed name of the activity you wish to launch (usually the apk's main activity)", "ACTIVITY_NAME" },
		{ "instrument",        0,  0, G_OPTION_ARG_STRING,       &d->apk_instrumentation_class, "the fully qualifed name of the instrumentation you wish to launch",                            "CLASS_NAME"    },
		{ "window-width",     'w', 0, G_OPTION_ARG_INT,          &d->window_width,              "window width to launch with (some apps react poorly to runtime window size adjustments)",      "WIDTH"         },
		{ "window-height",    'h', 0, G_OPTION_ARG_INT,          &d->window_height,             "window height to launch with (some apps react poorly to runtime window size adjustments)",     "HEIGHT"        },
		{ "install",          'i', 0, G_OPTION_ARG_NONE,         &d->install,                   "install .desktop file for the given apk",                                                      NULL            },
		{ "install-internal",  0 , 0, G_OPTION_ARG_NONE,         &d->install_internal,          "copy an apk to _installed_apks_ but don't create a desktop entry",                             NULL            },
		{ "install-ask",       0 , 0, G_OPTION_ARG_NONE,         &d->install_ask,               "ask before installing the given apk, like Android's package installer (for opening apk files)", NULL            },
		{ "install-flatpak",   0 , 0, G_OPTION_ARG_NONE,         &d->install_flatpak,           "install the given apk as its own Flatpak, without running its code",                           NULL            },
		{ "bluetooth",         0 , 0, G_OPTION_ARG_STRING,       &d->bluetooth,                 "--install-flatpak: allow Bluetooth (yes) or not (no), kept for updates; unset keeps the answer", "yes|no"        },
		{ "network",           0 , 0, G_OPTION_ARG_STRING,       &d->network,                   "--install-flatpak: allow internet (yes) or not (no), kept for updates; unset keeps the answer",  "yes|no"        },
		{ "installer-name",    0 , 0, G_OPTION_ARG_STRING,       &d->installer_name,            "the app store that asks to install or uninstall (shown on the page)",                          "NAME"          },
		{ "installer-id",      0 , 0, G_OPTION_ARG_STRING,       &d->installer_id,              "the package name of the app store that installs, recorded as the installer",                   "PACKAGE"       },
		{ "unattended",        0 , 0, G_OPTION_ARG_NONE,         &d->unattended,                "--install-ask: the app store asks to update without the page; allowed only for safe updates",  NULL            },
		{ "uninstall-flatpak", 0 , 0, G_OPTION_ARG_STRING,       &d->uninstall_flatpak,         "ask, then remove the Flatpak of an app installed with --install-flatpak and its data",         "PACKAGE"       },
		{ "android-apps",      0 , 0, G_OPTION_ARG_NONE,         &d->android_apps,              "show the settings for all Android apps (navigation, push server, installed apps)",            NULL            },
		{ "app-info",          0 , 0, G_OPTION_ARG_STRING,       &d->app_info,                  "show App info of an app installed with --install-flatpak: permissions, data, uninstall",        "PACKAGE"       },
		{ "uninstall",         0 , 0, G_OPTION_ARG_NONE,         &d->uninstall,                 "remove an apk installed with --install, its data and its launcher (asks first)",                NULL            },
		{ "compile-only",      0 , 0, G_OPTION_ARG_NONE,         &d->compile_only,              "compile the apk's code as its start would (dex2oat into the same files), then exit; no display needed", NULL },
		{ "dbus-activated",    0 , G_OPTION_FLAG_HIDDEN, G_OPTION_ARG_NONE, &d->dbus_activated, "started through the launcher's D-Bus service file",                                          NULL            },
		{ "extra-jvm-option", 'X', 0, G_OPTION_ARG_STRING_ARRAY, &d->extra_jvm_options,         "pass an additional option directly to art (e.g -X \"-verbose:jni\")",                          "\"OPTION\""    },
		{ "extra-string-key", 'e', 0, G_OPTION_ARG_STRING_ARRAY, &d->extra_string_keys,         "pass a string extra (-e key=value)",                                                           "\"KEY=VALUE\"" },
		{ "sdk-int",           0 , 0, G_OPTION_ARG_STRING,       &d->sdk_int,                   "shorthand for -X \"-DBuild.VERSION.SDK_INT=<version>\"",                                                           "SDK_INT" },
		/* long_name | short_name | flags                     | arg                  | arg_data     | description                                                                              | arg_desc */
		{ "uri",              'u', G_OPTION_FLAG_OPTIONAL_ARG, G_OPTION_ARG_CALLBACK, option_uri_cb, "open the given URI inside the application",                                               "URI"           },
		{NULL}
		/* clang-format on */
	};

	g_application_add_main_option_entries(G_APPLICATION(app), cmd_params);
}

void init__r_debug();
void remove_ongoing_notifications();

typedef bool(apply_path_overrides_func_type)(char **);
void libc_bio_set_apply_path_overrides_func(apply_path_overrides_func_type *func);

/*
 * The main thread's stack is initialized to 128KiB by Linux.
 * When the stack grows below the allocated mapping, the kernel
 * automagically maps in more memory (as long as there is no existing
 * mapping in the way).
 * However, ART puts in a guard page of it's own in order to catch stack
 * overflows (and if they happen in Java code, it handles them gracefully).
 * When ART uses pthread_getattr_np to get the main thread's stack size,
 * glibc reports RLIMIT_STACK (minus TLS and stuff), while musl reports
 * the current stack size. Therefore on musl we have to pre-grow the stack
 * to make the kernel actually grow the mapping before ART puts in it's guard
 * page and makes further growth impossible.
 */
static void pregrow_stack()
{
	/* set RLIMIT_STACK to 8 MiB, which should fit both our 6 MiB stack and whatever
	 * the libc stores above the top of stack */
	setrlimit(RLIMIT_STACK, &(struct rlimit){8 * MiB, 8 * MiB});
	/* accessing the first element of this array will grow the stack down 6MiB */
	volatile uint8_t dummy[6 * MiB];
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wuninitialized"
	/* noop, but should generate an access because volatile */
	dummy[0] = dummy[0];
#pragma GCC diagnostic pop
}

/*
 * Android starts every app process with a soft limit of 32768 open files (init's default for
 * zygote, inherited by the apps); a desktop session usually gives 1024 with a much higher hard
 * limit. Apps sized for Android's limit (GPU buffers, sync files and pipes of many views) then
 * fail in GLib or Mesa long before an Android phone would. Like Android: up to 32768, never above
 * the hard limit.
 */
static void raise_open_files_limit(void)
{
	struct rlimit limit;
	if (getrlimit(RLIMIT_NOFILE, &limit) < 0)
		return;
	rlim_t wanted = 32768;
	if (limit.rlim_max != RLIM_INFINITY && limit.rlim_max < wanted)
		wanted = limit.rlim_max;
	if (limit.rlim_cur != RLIM_INFINITY && limit.rlim_cur < wanted) {
		limit.rlim_cur = wanted;
		setrlimit(RLIMIT_NOFILE, &limit);
	}
}

/* GLib's network monitor in a Flatpak is the network portal's: it reports "no network" until the
 * portal's first answer arrives through the main loop, some milliseconds later. An app that asks
 * at start (Doctolib: expo-network's NetworkCallback registration, then the page showed "You are
 * not connected to the internet" once) saw ConnectivityManager say offline. The answer is
 * awaited here, before app code runs; offline, the portal's answer changes nothing and the wait
 * ends after a short time. */
static void network_monitor_notify_cb(GObject *monitor, GParamSpec *pspec, gboolean *answered)
{
	*answered = TRUE;
}

static gboolean network_monitor_timeout_cb(gboolean *timed_out)
{
	*timed_out = TRUE;
	return G_SOURCE_REMOVE;
}

static void wait_for_network_monitor(void)
{
	GNetworkMonitor *monitor = g_network_monitor_get_default();
	if (g_network_monitor_get_network_available(monitor) || strcmp(G_OBJECT_TYPE_NAME(monitor), "GNetworkMonitorPortal"))
		return;
	gboolean answered = FALSE, timed_out = FALSE;
	gulong handler = g_signal_connect(monitor, "notify", G_CALLBACK(network_monitor_notify_cb), &answered);
	guint timeout = g_timeout_add(300, G_SOURCE_FUNC(network_monitor_timeout_cb), &timed_out);
	while (!answered && !timed_out)
		g_main_context_iteration(NULL, TRUE);
	g_signal_handler_disconnect(monitor, handler);
	if (!timed_out)
		g_source_remove(timeout);
}

int main(int argc, char **argv)
{
	GtkApplication *app;
	int status;

	/* launchers made by --install from a build directory name it here (see below) */
	const char *builddir = getenv("RUN_FROM_BUILDDIR");
	if (builddir && builddir[0] == '/' && chdir(builddir) < 0) {
		fprintf(stderr, "error: cannot change to RUN_FROM_BUILDDIR %s: %s\n", builddir, strerror(errno));
		exit(1);
	}

	disable_transparent_huge_pages();

	pregrow_stack();

	raise_open_files_limit();

	/* this has to be done in the main executable, so might as well do it here */
	init__r_debug();

	/* the app's locale comes from the host's locale variables; read them before LC_ALL hides them */
	host_language_tags = host_locale_language_tags((const char *(*)(const char *))getenv);

	// locale on android is always either C or C.UTF-8, and some apps might unbeknownst to them depend on that
	// for correct functionality
	setenv("LC_ALL", "C.UTF-8", 1);

	/* A desktop session exports QT_QPA_PLATFORM (e.g. "wayland") for its own Qt apps. An Android
	 * app that ships Qt only has Qt's "android" platform plugin and aborts when another one is
	 * requested; on Android the variable is never set. */
	unsetenv("QT_QPA_PLATFORM");

	libc_bio_set_apply_path_overrides_func(apply_path_overrides);

	/* zeroed: only some options are set below, the others stay unset unless given */
	struct jni_callback_data *callback_data = calloc(1, sizeof(struct jni_callback_data));
	callback_data->apk_main_activity_class = NULL;
	callback_data->apk_instrumentation_class = NULL;
	/* 0: the size of the monitor, see get_window_size */
	callback_data->window_width = 0;
	callback_data->window_height = 0;
	callback_data->install = FALSE;
	callback_data->install_internal = FALSE;
	callback_data->install_ask = FALSE;
	/* a copy: set_argv0 overwrites the command line once the app is known */
	callback_data->prgname = g_strdup(argv[0]);
	remember_argv_area(argc, argv);
	callback_data->extra_jvm_options = NULL;
	callback_data->extra_string_keys = NULL;
	callback_data->sdk_int = NULL;
	callback_data->uninstall = FALSE;
	callback_data->dbus_activated = FALSE;

	/* --compile-only runs in the background, possibly before or without a session: a plain
	 * GApplication, which needs no display (GTK's startup would exit without one) */
	gboolean compile_only_requested = FALSE;
	for (int i = 1; i < argc && strcmp(argv[i], "--"); i++)
		if (!strcmp(argv[i], "--compile-only"))
			compile_only_requested = TRUE;
	if (compile_only_requested)
		app = (GtkApplication *)g_application_new("com.example.demo_application", G_APPLICATION_NON_UNIQUE | G_APPLICATION_HANDLES_OPEN | G_APPLICATION_CAN_OVERRIDE_APP_ID);
	else
		app = gtk_application_new("com.example.demo_application", G_APPLICATION_NON_UNIQUE | G_APPLICATION_HANDLES_OPEN | G_APPLICATION_CAN_OVERRIDE_APP_ID);

	// cmdline related setup
	init_cmd_parameters(G_APPLICATION(app), callback_data);
	g_application_set_option_context_summary(G_APPLICATION(app), "a translation layer for running android applications natively on Linux");

	if (!compile_only_requested)
		wait_for_network_monitor();

	g_signal_connect(app, "activate", G_CALLBACK(activate), callback_data);
	g_signal_connect(app, "open", G_CALLBACK(open), callback_data);
	g_action_map_add_action_entries(G_ACTION_MAP(app), action_entries, action_entries_count, NULL);
	const GActionEntry launcher_action_entries[] = {{"uninstall", action_uninstall}, {"app-info", action_app_info}};
	g_action_map_add_action_entries(G_ACTION_MAP(app), launcher_action_entries, G_N_ELEMENTS(launcher_action_entries), app);
	status = g_application_run(G_APPLICATION(app), argc, argv);
	remove_ongoing_notifications();
	g_object_unref(app);

	if (jvm) {
		JNIEnv *env = get_jni_env();
		J__System__exit(env, status);
	}

	return status;
}

/* TODO: recall what this is doing here */
const char dl_loader[] __attribute__((section(".interp"))) = "/lib/ld-linux.so.2";
