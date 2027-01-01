/* --app-info PACKAGE: Android's "App info" for an app in its own Flatpak (docs/hardening-roadmap.md,
 * phase 4, place 3). Runs on the host, never in the app's sandbox, so the app cannot draw over it or
 * change it. Shows what GNOME Settings does not: internet (a Flatpak user override), the answers of
 * the permissions without a portal (permission store table de.nexumia.atl), the servers the app
 * contacted with their block rules (servers_page.c), the app's language and region, clear data and
 * uninstall; "More permissions" opens the app's page in GNOME Settings. App stores get "Update apps
 * without asking" (docs/installing-apps.md, "Updates without asking"). */

#include <adwaita.h>
#include <string.h>

#include "adw_compat.h"
#include "app_info.h"
#include "servers_page.h"

#define APP_PREFIX  "de.nexumia.atl."
#define STORE_NAME  "org.freedesktop.impl.portal.PermissionStore"
#define STORE_PATH  "/org/freedesktop/impl/portal/PermissionStore"
#define STORE_TABLE "de.nexumia.atl"
/* read by --install-ask (may_update_unattended in main.c) */
#define UPDATE_WITHOUT_ASKING "atl.update-without-asking"

struct permission_row {
	const char *permission;
	const char *title;
};

/* the permissions the installer service asks for (src/installer-service/permissions.c, #75) */
static const struct permission_row permission_rows[] = {
	{"android.permission.RECORD_AUDIO", "Microphone"},
	{"android.permission.ACCESS_BACKGROUND_LOCATION", "Location in the background"},
	{"android.permission.READ_CONTACTS", "Contacts"},
	{"android.permission.READ_CALENDAR", "Calendar"},
	{"android.permission.READ_SMS", "Text messages"},
	{"android.permission.SEND_SMS", "Send text messages"},
	{"android.permission.READ_CALL_LOG", "Call log"},
	{"android.permission.READ_PHONE_STATE", "Phone state"},
	/* one switch for both Bluetooth permissions and the app's access to BlueZ, which cannot be split */
	{"android.permission.BLUETOOTH_CONNECT", "Bluetooth"},
	{"android.permission.BODY_SENSORS", "Body sensors"},
	{"android.permission.ACTIVITY_RECOGNITION", "Physical activity"},
	{"atl.google-services", "Google services"},
};

struct app_info {
	GtkApplication *app;
	GtkWindow *window;
	AdwToastOverlay *toasts;
	AdwBanner *restart_banner;
	int restart_tries;
	char *package;
	char *id;
	char *prgname;
	GDBusConnection *bus;
};

static char *flatpak_user_dir(void)
{
	const char *dir = g_getenv("FLATPAK_USER_DIR");
	return dir ? g_strdup(dir) : g_build_filename(g_get_user_data_dir(), "flatpak", NULL);
}

static char *app_file(struct app_info *info, const char *name)
{
	char *dir = flatpak_user_dir();
	char *path = g_build_filename(dir, "app", info->id, "current", "active", "files", "share", "atl", name, NULL);
	g_free(dir);
	return path;
}

/* the APK's <uses-permission> list, written by make-app-flatpak (#75): 1 requested, 0 not, -1 unknown
 * (an app built before the list existed) */
static int app_requests(struct app_info *info, const char *permission)
{
	if (!strcmp(permission, "atl.google-services"))
		return TRUE; // ATL's own: asked by ATL's Google clients, not in a manifest
	char *path = app_file(info, "permissions");
	char *contents = NULL;
	int found = -1;
	if (g_file_get_contents(path, &contents, NULL, NULL)) {
		char **lines = g_strsplit(contents, "\n", -1);
		found = g_strv_contains((const char *const *)lines, permission);
		g_strfreev(lines);
	}
	g_free(contents);
	g_free(path);
	return found;
}

static gboolean run(const char *const *argv)
{
	int wait_status;
	GError *err = NULL;
	gboolean ok = g_spawn_sync(NULL, (char **)argv, NULL, G_SPAWN_SEARCH_PATH | G_SPAWN_STDOUT_TO_DEV_NULL, NULL, NULL, NULL, NULL,
	                           &wait_status, &err) &&
	              g_spawn_check_wait_status(wait_status, &err);
	if (!ok) {
		fprintf(stderr, "app-info: %s: %s\n", argv[0], err->message);
		g_error_free(err);
	}
	return ok;
}

static gboolean app_running(struct app_info *info)
{
	char *out = NULL;
	const char *argv[] = {"flatpak", "ps", "--columns=application", NULL};
	gboolean running = FALSE;
	if (g_spawn_sync(NULL, (char **)argv, NULL, G_SPAWN_SEARCH_PATH | G_SPAWN_STDERR_TO_DEV_NULL, NULL, NULL, &out, NULL, NULL, NULL)) {
		char **lines = g_strsplit(out, "\n", -1);
		running = g_strv_contains((const char *const *)lines, info->id);
		g_strfreev(lines);
	}
	g_free(out);
	return running;
}

/* Flatpak applies static permissions when the app starts */
static void changed_static_permission(struct app_info *info)
{
	if (app_running(info))
		adw_banner_set_revealed(info->restart_banner, TRUE);
	else
		adw_toast_overlay_add_toast(info->toasts, adw_toast_new("Applies when the app starts"));
}

#define RESTART_POLL_MS 200
#define RESTART_TRIES   50 // 10 s

/* starts the app again once Flatpak no longer lists the old instance */
static gboolean restart_when_stopped(gpointer user_data)
{
	struct app_info *info = user_data;
	if (app_running(info) && ++info->restart_tries < RESTART_TRIES)
		return G_SOURCE_CONTINUE;
	if (info->restart_tries >= RESTART_TRIES) {
		adw_toast_overlay_add_toast(info->toasts, adw_toast_new("The app did not stop"));
	} else {
		const char *run_argv[] = {"flatpak", "run", "--user", info->id, NULL};
		g_spawn_async(NULL, (char **)run_argv, NULL, G_SPAWN_SEARCH_PATH, NULL, NULL, NULL, NULL);
	}
	gtk_widget_set_sensitive(GTK_WIDGET(info->restart_banner), TRUE);
	g_application_release(G_APPLICATION(info->app));
	return G_SOURCE_REMOVE;
}

static void restart_clicked(AdwBanner *banner, struct app_info *info)
{
	const char *kill_argv[] = {"flatpak", "kill", info->id, NULL};
	run(kill_argv);
	adw_banner_set_revealed(banner, FALSE);
	gtk_widget_set_sensitive(GTK_WIDGET(banner), FALSE);
	info->restart_tries = 0;
	g_application_hold(G_APPLICATION(info->app)); // until the app runs again, even if the window closes
	g_timeout_add(RESTART_POLL_MS, restart_when_stopped, info);
}

/* -------- internet -------- */

static int network_answer(struct app_info *info)
{
	char *dir = flatpak_user_dir();
	char *path = g_build_filename(dir, "overrides", info->id, NULL);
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
	g_free(dir);
	return answer;
}

static void internet_toggled(AdwSwitchRow *row, GParamSpec *pspec, struct app_info *info)
{
	gboolean yes = adw_switch_row_get_active(row);
	const char *argv[] = {"flatpak", "override", "--user", yes ? "--share=network" : "--unshare=network", info->id, NULL};
	if (run(argv))
		changed_static_permission(info);
	else
		adw_toast_overlay_add_toast(info->toasts, adw_toast_new("Could not change internet access"));
}

/* -------- servers (docs/domain-filter.md) -------- */

static void servers_changed(gpointer data)
{
	changed_static_permission(data);
}

static void servers_restart(gpointer data)
{
	struct app_info *info = data;
	if (app_running(info))
		restart_clicked(info->restart_banner, info);
}

static void servers_activated(AdwActionRow *row, struct app_info *info)
{
	servers_page_show(GTK_WIDGET(info->window), info->id, info->package, GTK_WIDGET(row), servers_changed, servers_restart, info);
}

/* -------- language and region -------- */

/* Android's per-app language: the app's own language and region, which take the place of the
 * session's ones (host_locale.c reads them at the app's start). Stored as environment variables
 * of the app's Flatpak override; an empty value is the system default. */
#define APP_LANGUAGE "ATL_APP_LANGUAGE"
#define APP_REGION   "ATL_APP_REGION"
#define ISO_CODES    "/usr/share/iso-codes/json/"

struct locale_choice {
	GtkStringList *names; // shown, the first one "System Default"
	GPtrArray *codes;     // the value for each, "" for the default
};

static char *override_env(struct app_info *info, const char *name)
{
	char *dir = flatpak_user_dir();
	char *path = g_build_filename(dir, "overrides", info->id, NULL);
	char *value = NULL;
	GKeyFile *key_file = g_key_file_new();
	if (g_key_file_load_from_file(key_file, path, G_KEY_FILE_NONE, NULL))
		value = g_key_file_get_string(key_file, "Environment", name, NULL);
	g_key_file_free(key_file);
	g_free(path);
	g_free(dir);
	return value;
}

static int compare_names(gconstpointer a, gconstpointer b)
{
	/* g_ptr_array_sort passes pointers to the elements */
	return g_utf8_collate((*(char *const *const *)a)[1], (*(char *const *const *)b)[1]);
}

/* the entries of an iso-codes JSON file with a code_key ("alpha_2"), as pairs code, name, sorted
 * by name; NULL without iso-codes */
static GPtrArray *iso_entries(const char *file, const char *code_key, gboolean upper)
{
	char *path = g_build_filename(ISO_CODES, file, NULL);
	char *json = NULL;
	gboolean ok = g_file_get_contents(path, &json, NULL, NULL);
	g_free(path);
	if (!ok)
		return NULL;
	GPtrArray *pairs = g_ptr_array_new_with_free_func((GDestroyNotify)g_strfreev);
	GRegex *object = g_regex_new("\\{[^{}]*\\}", 0, 0, NULL);
	char *code_pattern = g_strdup_printf("\"%s\"\\s*:\\s*\"([^\"]+)\"", code_key);
	GRegex *code_re = g_regex_new(code_pattern, 0, 0, NULL);
	GRegex *name_re = g_regex_new("\"name\"\\s*:\\s*\"([^\"]+)\"", 0, 0, NULL);
	g_free(code_pattern);
	GMatchInfo *match;
	g_regex_match(object, json, 0, &match);
	while (g_match_info_matches(match)) {
		char *entry = g_match_info_fetch(match, 0);
		GMatchInfo *code_match = NULL, *name_match = NULL;
		gboolean have_code = g_regex_match(code_re, entry, 0, &code_match);
		gboolean have_name = g_regex_match(name_re, entry, 0, &name_match);
		if (have_code && have_name) {
			char *code = g_match_info_fetch(code_match, 1);
			char *name = g_match_info_fetch(name_match, 1);
			/* "Spanish; Castilian": the first name */
			char *semicolon = strchr(name, ';');
			if (semicolon)
				*semicolon = '\0';
			char **pair = g_new0(char *, 3);
			pair[0] = upper ? g_ascii_strup(code, -1) : g_ascii_strdown(code, -1);
			pair[1] = name;
			g_free(code);
			g_ptr_array_add(pairs, pair);
		}
		g_match_info_free(code_match);
		g_match_info_free(name_match);
		g_free(entry);
		g_match_info_next(match, NULL);
	}
	g_match_info_free(match);
	g_regex_unref(object);
	g_regex_unref(code_re);
	g_regex_unref(name_re);
	g_free(json);
	g_ptr_array_sort(pairs, compare_names);
	return pairs;
}

static void locale_choice_free(struct locale_choice *choice)
{
	g_ptr_array_unref(choice->codes);
	g_free(choice);
}

static void locale_selected(AdwComboRow *row, GParamSpec *pspec, struct app_info *info)
{
	struct locale_choice *choice = g_object_get_data(G_OBJECT(row), "choice");
	const char *variable = g_object_get_data(G_OBJECT(row), "variable");
	guint selected = adw_combo_row_get_selected(row);
	if (selected == GTK_INVALID_LIST_POSITION || selected >= choice->codes->len)
		return;
	char *env = g_strdup_printf("--env=%s=%s", variable, (const char *)g_ptr_array_index(choice->codes, selected));
	const char *argv[] = {"flatpak", "override", "--user", env, info->id, NULL};
	if (run(argv))
		changed_static_permission(info);
	else
		adw_toast_overlay_add_toast(info->toasts, adw_toast_new("Could not save the change"));
	g_free(env);
}

static GtkWidget *locale_row(struct app_info *info, const char *title, const char *variable, GPtrArray *entries,
                             const char *const *fallback)
{
	struct locale_choice *choice = g_new0(struct locale_choice, 1);
	choice->names = gtk_string_list_new(NULL);
	choice->codes = g_ptr_array_new_with_free_func(g_free);
	gtk_string_list_append(choice->names, "System Default");
	g_ptr_array_add(choice->codes, g_strdup(""));
	char *current = override_env(info, variable);
	guint selected = 0;
	if (entries) {
		for (guint i = 0; i < entries->len; i++) {
			char **pair = g_ptr_array_index(entries, i);
			gtk_string_list_append(choice->names, pair[1]);
			g_ptr_array_add(choice->codes, g_strdup(pair[0]));
		}
	} else {
		for (int i = 0; fallback[i]; i += 2) {
			gtk_string_list_append(choice->names, fallback[i + 1]);
			g_ptr_array_add(choice->codes, g_strdup(fallback[i]));
		}
	}
	for (guint i = 1; current && *current && i < choice->codes->len; i++)
		if (!g_ascii_strcasecmp(g_ptr_array_index(choice->codes, i), current))
			selected = i;
	/* a value set by hand that is not in the list */
	if (current && *current && !selected) {
		gtk_string_list_append(choice->names, current);
		g_ptr_array_add(choice->codes, g_strdup(current));
		selected = choice->codes->len - 1;
	}
	g_free(current);

	GtkWidget *row = adw_combo_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), title);
	adw_combo_row_set_model(ADW_COMBO_ROW(row), G_LIST_MODEL(choice->names));
	adw_combo_row_set_expression(ADW_COMBO_ROW(row), gtk_property_expression_new(GTK_TYPE_STRING_OBJECT, NULL, "string"));
	adw_combo_row_set_enable_search(ADW_COMBO_ROW(row), TRUE);
	adw_combo_row_set_selected(ADW_COMBO_ROW(row), selected);
	g_object_unref(choice->names); // the row holds it
	g_object_set_data_full(G_OBJECT(row), "choice", choice, (GDestroyNotify)locale_choice_free);
	g_object_set_data(G_OBJECT(row), "variable", (gpointer)variable);
	g_signal_connect(row, "notify::selected", G_CALLBACK(locale_selected), info);
	return row;
}

/* without iso-codes */
static const char *const fallback_languages[] = {
    "de", "German", "en", "English", "es", "Spanish", "fr", "French", "it", "Italian", "nl", "Dutch",
    "pl", "Polish", "pt", "Portuguese", "tr", "Turkish", "uk", "Ukrainian", NULL};
static const char *const fallback_regions[] = {
    "AT", "Austria", "BE", "Belgium", "CH", "Switzerland", "DE", "Germany", "ES", "Spain", "FR", "France",
    "GB", "United Kingdom", "IT", "Italy", "NL", "Netherlands", "US", "United States", NULL};

static GtkWidget *language_group(struct app_info *info)
{
	GtkWidget *group = adw_preferences_group_new();
	adw_preferences_group_set_title(ADW_PREFERENCES_GROUP(group), "Language and Region");
	adw_preferences_group_set_description(ADW_PREFERENCES_GROUP(group), "The app's own language and region, instead of the system's. Apps that do not include the language show their default one.");
	GPtrArray *languages = iso_entries("iso_639-2.json", "alpha_2", FALSE);
	GPtrArray *regions = iso_entries("iso_3166-1.json", "alpha_2", TRUE);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(group), locale_row(info, "Language", APP_LANGUAGE, languages, fallback_languages));
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(group), locale_row(info, "Region", APP_REGION, regions, fallback_regions));
	if (languages)
		g_ptr_array_unref(languages);
	if (regions)
		g_ptr_array_unref(regions);
	return group;
}

/* -------- answers in the permission store -------- */

static int stored_answer(struct app_info *info, const char *permission)
{
	GVariant *reply = g_dbus_connection_call_sync(info->bus, STORE_NAME, STORE_PATH, STORE_NAME, "GetPermission",
	                                              g_variant_new("(sss)", STORE_TABLE, permission, info->id),
	                                              G_VARIANT_TYPE("(as)"), G_DBUS_CALL_FLAGS_NONE, -1, NULL, NULL);
	if (!reply)
		return -1;
	const char **value;
	g_variant_get(reply, "(^a&s)", &value);
	int answer = value[0] ? (!strcmp(value[0], "yes") ? 1 : !strcmp(value[0], "no") ? 0 : -1) : -1;
	g_free(value);
	g_variant_unref(reply);
	return answer;
}

/* The microphone is also enforced by the app's pulse socket (flatpak/microphone/, #68): the same
 * override the permission service writes for an answer in its dialog (#75). */
static gboolean apply_microphone(struct app_info *info, gboolean yes)
{
	char *norecord = g_strdup_printf("--env=PULSE_SERVER=unix:%s/atl-pulse-norecord/native", g_get_user_runtime_dir());
	const char *allow[] = {"flatpak", "override", "--user", "--socket=pulseaudio", "--unset-env=PULSE_SERVER",
	                       "--nofilesystem=xdg-run/atl-pulse-norecord", info->id, NULL};
	const char *deny[] = {"flatpak", "override", "--user", "--nosocket=pulseaudio", norecord,
	                      "--filesystem=xdg-run/atl-pulse-norecord:ro", info->id, NULL};
	gboolean ok = run(yes ? allow : deny);
	g_free(norecord);
	return ok;
}

/* Bluetooth is also enforced by the app's sandbox (BlueZ on the system bus), the override
 * make-app-flatpak writes for the install page's answer */
static gboolean is_bluetooth(const char *permission)
{
	return !strcmp(permission, "android.permission.BLUETOOTH_CONNECT");
}

static gboolean apply_bluetooth(struct app_info *info, gboolean yes)
{
	const char *argv[] = {"flatpak", "override", "--user", yes ? "--system-talk-name=org.bluez" : "--system-no-talk-name=org.bluez",
	                      info->id, NULL};
	return run(argv);
}

/* the app asks with BLUETOOTH_CONNECT or BLUETOOTH_SCAN, made before Android 12 with BLUETOOTH */
static int app_requests_bluetooth(struct app_info *info)
{
	const char *permissions[] = {"android.permission.BLUETOOTH", "android.permission.BLUETOOTH_ADMIN",
	                             "android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_SCAN"};
	int requested = 0;
	for (gsize i = 0; i < G_N_ELEMENTS(permissions); i++) {
		int r = app_requests(info, permissions[i]);
		if (r > 0)
			return 1;
		if (r < 0)
			requested = -1;
	}
	return requested;
}

static gboolean store_answer(struct app_info *info, const char *permission, gboolean yes)
{
	/* "no" from here may be asked again by the app, like revoking on Android */
	const char *value[] = {yes ? "yes" : "no", yes ? NULL : "0", NULL};
	GError *err = NULL;
	GVariant *reply = g_dbus_connection_call_sync(info->bus, STORE_NAME, STORE_PATH, STORE_NAME, "SetPermission",
	                                              g_variant_new("(sbss^as)", STORE_TABLE, TRUE, permission, info->id, value),
	                                              NULL, G_DBUS_CALL_FLAGS_NONE, -1, NULL, &err);
	if (!reply) {
		adw_toast_overlay_add_toast(info->toasts, adw_toast_new("Could not save the answer"));
		fprintf(stderr, "app-info: %s\n", err->message);
		g_error_free(err);
		return FALSE;
	}
	g_variant_unref(reply);
	return TRUE;
}

static void permission_toggled(AdwSwitchRow *row, GParamSpec *pspec, struct app_info *info)
{
	const char *permission = g_object_get_data(G_OBJECT(row), "permission");
	gboolean yes = adw_switch_row_get_active(row);
	gboolean microphone = !strcmp(permission, "android.permission.RECORD_AUDIO");
	gboolean bluetooth = is_bluetooth(permission);
	/* the sandbox first: the stored answer must never claim less than the app can do */
	if ((microphone && !apply_microphone(info, yes)) || (bluetooth && !apply_bluetooth(info, yes))) {
		adw_toast_overlay_add_toast(info->toasts, adw_toast_new(microphone ? "Could not change the microphone"
		                                                                   : "Could not change Bluetooth"));
		g_signal_handlers_block_by_func(row, permission_toggled, info);
		adw_switch_row_set_active(row, !yes);
		g_signal_handlers_unblock_by_func(row, permission_toggled, info);
		return;
	}
	if (!store_answer(info, permission, yes) || (bluetooth && !store_answer(info, "android.permission.BLUETOOTH_SCAN", yes)))
		return;
	adw_action_row_set_subtitle(ADW_ACTION_ROW(row), NULL); // answered now
	if (microphone || bluetooth)
		changed_static_permission(info);
}

/* -------- Contact Scopes (GrapheneOS' model) --------
 * READ_CONTACTS "yes" shows the app only the contacts picked here; the permission service reads them
 * from evolution-data-server (src/installer-service/contacts.c). The picks are scope keys in the
 * permission store, id atl.contact-scopes. */

#define READ_CONTACTS  "android.permission.READ_CONTACTS"
#define CONTACT_SCOPES "atl.contact-scopes"

struct contacts_page {
	struct app_info *info;
	AdwDialog *dialog;
	AdwToastOverlay *toasts;
	AdwPreferencesGroup *picked_group;
	GPtrArray *picked_rows;
	GtkWidget *add_row;
	AdwActionRow *summary_row; // the row in App info
	GVariant *address_book;     // a(sss) from the service, NULL until loaded
	char *address_book_error;
	gboolean closed;
};

static char **scoped_keys(struct app_info *info)
{
	GVariant *reply = info->bus ? g_dbus_connection_call_sync(info->bus, STORE_NAME, STORE_PATH, STORE_NAME, "GetPermission",
	                                                          g_variant_new("(sss)", STORE_TABLE, CONTACT_SCOPES, info->id),
	                                                          G_VARIANT_TYPE("(as)"), G_DBUS_CALL_FLAGS_NONE, -1, NULL, NULL)
	                            : NULL;
	if (!reply)
		return g_new0(char *, 1);
	char **keys;
	g_variant_get(reply, "(^as)", &keys);
	g_variant_unref(reply);
	return keys;
}

static gboolean store_scoped_keys(struct app_info *info, const char *const *keys)
{
	GError *err = NULL;
	GVariant *reply = g_dbus_connection_call_sync(info->bus, STORE_NAME, STORE_PATH, STORE_NAME, "SetPermission",
	                                              g_variant_new("(sbss^as)", STORE_TABLE, TRUE, CONTACT_SCOPES, info->id, keys),
	                                              NULL, G_DBUS_CALL_FLAGS_NONE, -1, NULL, &err);
	if (!reply) {
		fprintf(stderr, "app-info: %s\n", err->message);
		g_error_free(err);
		return FALSE;
	}
	g_variant_unref(reply);
	return TRUE;
}

static void update_contacts_summary(struct app_info *info, AdwActionRow *row)
{
	int answer = stored_answer(info, READ_CONTACTS);
	char **keys = scoped_keys(info);
	guint n = g_strv_length(keys);
	g_strfreev(keys);
	char *text = answer == 1 ? (n == 0 ? g_strdup("Allowed, no contacts chosen")
	                                   : g_strdup_printf(g_dngettext(NULL, "Allowed, %u contact", "Allowed, %u contacts", n), n))
	           : answer == 0 ? g_strdup("Not allowed")
	                         : g_strdup("Asked when the app needs it");
	adw_action_row_set_subtitle(row, text);
	g_free(text);
}

/* name and detail of a picked contact, from the loaded address book */
static gboolean lookup_contact(struct contacts_page *page, const char *key, const char **name, const char **detail)
{
	if (!page->address_book)
		return FALSE;
	GVariantIter iter;
	const char *k, *n, *d;
	g_variant_iter_init(&iter, page->address_book);
	while (g_variant_iter_next(&iter, "(&s&s&s)", &k, &n, &d)) {
		if (!strcmp(k, key)) {
			*name = n;
			*detail = d;
			return TRUE;
		}
	}
	return FALSE;
}

static void fill_picked(struct contacts_page *page);

static void remove_clicked(GtkButton *button, struct contacts_page *page)
{
	const char *key = g_object_get_data(G_OBJECT(button), "key");
	char **keys = scoped_keys(page->info);
	GStrvBuilder *rest = g_strv_builder_new();
	for (int i = 0; keys[i]; i++)
		if (strcmp(keys[i], key))
			g_strv_builder_add(rest, keys[i]);
	char **new_keys = g_strv_builder_end(rest);
	if (!store_scoped_keys(page->info, (const char *const *)new_keys))
		adw_toast_overlay_add_toast(page->toasts, adw_toast_new("Could not save the change"));
	g_strfreev(new_keys);
	g_strv_builder_unref(rest);
	g_strfreev(keys);
	fill_picked(page);
}

static void fill_picked(struct contacts_page *page)
{
	for (guint i = 0; i < page->picked_rows->len; i++)
		adw_preferences_group_remove(page->picked_group, g_ptr_array_index(page->picked_rows, i));
	g_ptr_array_set_size(page->picked_rows, 0);
	char **keys = scoped_keys(page->info);
	for (int i = 0; keys[i]; i++) {
		const char *name = NULL, *detail = NULL;
		gboolean found = lookup_contact(page, keys[i], &name, &detail);
		GtkWidget *row = adw_action_row_new();
		adw_preferences_row_set_use_markup(ADW_PREFERENCES_ROW(row), FALSE);
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), found ? name : page->address_book ? "Removed from the address book" : "…");
		if (found && *detail)
			adw_action_row_set_subtitle(ADW_ACTION_ROW(row), detail);
		GtkWidget *remove = gtk_button_new_from_icon_name("list-remove-symbolic");
		gtk_widget_set_valign(remove, GTK_ALIGN_CENTER);
		gtk_widget_add_css_class(remove, "flat");
		gtk_widget_set_tooltip_text(remove, "Remove");
		g_object_set_data_full(G_OBJECT(remove), "key", g_strdup(keys[i]), g_free);
		g_signal_connect(remove, "clicked", G_CALLBACK(remove_clicked), page);
		adw_action_row_add_suffix(ADW_ACTION_ROW(row), remove);
		adw_preferences_group_add(page->picked_group, row);
		g_ptr_array_add(page->picked_rows, row);
	}
	adw_preferences_group_set_description(page->picked_group, keys[0] ? NULL : "None yet. The app sees an empty address book.");
	g_strfreev(keys);
	update_contacts_summary(page->info, page->summary_row);
}

/* the picker: every contact not picked yet, with a search */
struct picker {
	struct contacts_page *page;
	AdwDialog *dialog;
	GtkListBox *list;
	GtkSearchEntry *search;
	GHashTable *checked; // keys
	GtkWidget *add_button;
};

static gboolean picker_filter(GtkListBoxRow *row, gpointer user_data)
{
	struct picker *p = user_data;
	const char *text = gtk_editable_get_text(GTK_EDITABLE(p->search));
	if (!*text)
		return TRUE;
	char *needle = g_utf8_casefold(text, -1);
	char *hay = g_utf8_casefold(g_object_get_data(G_OBJECT(row), "search"), -1);
	gboolean match = strstr(hay, needle) != NULL;
	g_free(hay);
	g_free(needle);
	return match;
}

static void picker_search_changed(GtkSearchEntry *entry, struct picker *p)
{
	gtk_list_box_invalidate_filter(p->list);
}

static void picker_toggled(GtkCheckButton *check, struct picker *p)
{
	const char *key = g_object_get_data(G_OBJECT(check), "key");
	if (gtk_check_button_get_active(check))
		g_hash_table_add(p->checked, g_strdup(key));
	else
		g_hash_table_remove(p->checked, key);
	gtk_widget_set_sensitive(p->add_button, g_hash_table_size(p->checked) > 0);
}

static void picker_add_clicked(GtkButton *button, struct picker *p)
{
	char **keys = scoped_keys(p->page->info);
	GStrvBuilder *all = g_strv_builder_new();
	g_strv_builder_addv(all, (const char **)keys);
	GHashTableIter iter;
	gpointer key;
	g_hash_table_iter_init(&iter, p->checked);
	while (g_hash_table_iter_next(&iter, &key, NULL))
		if (!g_strv_contains((const char *const *)keys, key))
			g_strv_builder_add(all, key);
	char **new_keys = g_strv_builder_end(all);
	if (!store_scoped_keys(p->page->info, (const char *const *)new_keys))
		adw_toast_overlay_add_toast(p->page->toasts, adw_toast_new("Could not save the change"));
	g_strfreev(new_keys);
	g_strv_builder_unref(all);
	g_strfreev(keys);
	fill_picked(p->page);
	adw_dialog_close(p->dialog);
}

static void picker_closed(AdwDialog *dialog, struct picker *p)
{
	g_hash_table_unref(p->checked);
	g_free(p);
}

static void add_contacts_activated(AdwButtonRow *row, struct contacts_page *page)
{
	if (!page->address_book) {
		adw_toast_overlay_add_toast(page->toasts, adw_toast_new(page->address_book_error ? page->address_book_error : "Loading the address book…"));
		return;
	}
	struct picker *p = g_new0(struct picker, 1);
	p->page = page;
	p->checked = g_hash_table_new_full(g_str_hash, g_str_equal, g_free, NULL);
	p->dialog = adw_dialog_new();
	adw_dialog_set_title(p->dialog, "Choose Contacts");
	adw_dialog_set_content_width(p->dialog, 400);
	adw_dialog_set_content_height(p->dialog, 600);
	g_signal_connect(p->dialog, "closed", G_CALLBACK(picker_closed), p);

	GtkWidget *view = adw_toolbar_view_new();
	GtkWidget *header = adw_header_bar_new();
	adw_header_bar_set_show_end_title_buttons(ADW_HEADER_BAR(header), FALSE);
	GtkWidget *cancel = gtk_button_new_with_mnemonic("_Cancel");
	g_signal_connect_swapped(cancel, "clicked", G_CALLBACK(adw_dialog_close), p->dialog);
	adw_header_bar_pack_start(ADW_HEADER_BAR(header), cancel);
	p->add_button = gtk_button_new_with_mnemonic("_Add");
	gtk_widget_add_css_class(p->add_button, "suggested-action");
	gtk_widget_set_sensitive(p->add_button, FALSE);
	g_signal_connect(p->add_button, "clicked", G_CALLBACK(picker_add_clicked), p);
	adw_header_bar_pack_end(ADW_HEADER_BAR(header), p->add_button);
	adw_toolbar_view_add_top_bar(ADW_TOOLBAR_VIEW(view), header);
	GtkWidget *search_bar = gtk_search_bar_new();
	p->search = GTK_SEARCH_ENTRY(gtk_search_entry_new());
	gtk_search_bar_set_child(GTK_SEARCH_BAR(search_bar), GTK_WIDGET(p->search));
	gtk_search_bar_set_search_mode(GTK_SEARCH_BAR(search_bar), TRUE);
	gtk_search_bar_connect_entry(GTK_SEARCH_BAR(search_bar), GTK_EDITABLE(p->search));
	g_signal_connect(p->search, "search-changed", G_CALLBACK(picker_search_changed), p);
	adw_toolbar_view_add_top_bar(ADW_TOOLBAR_VIEW(view), search_bar);

	p->list = GTK_LIST_BOX(gtk_list_box_new());
	gtk_list_box_set_selection_mode(p->list, GTK_SELECTION_NONE);
	gtk_widget_add_css_class(GTK_WIDGET(p->list), "boxed-list");
	gtk_widget_set_margin_start(GTK_WIDGET(p->list), 12);
	gtk_widget_set_margin_end(GTK_WIDGET(p->list), 12);
	gtk_widget_set_margin_top(GTK_WIDGET(p->list), 6);
	gtk_widget_set_margin_bottom(GTK_WIDGET(p->list), 12);
	gtk_widget_set_valign(GTK_WIDGET(p->list), GTK_ALIGN_START);
	gtk_list_box_set_filter_func(p->list, picker_filter, p, NULL);
	char **picked = scoped_keys(page->info);
	GVariantIter iter;
	const char *key, *name, *detail;
	int shown = 0;
	g_variant_iter_init(&iter, page->address_book);
	while (g_variant_iter_next(&iter, "(&s&s&s)", &key, &name, &detail)) {
		if (g_strv_contains((const char *const *)picked, key))
			continue;
		GtkWidget *row = adw_action_row_new();
		adw_preferences_row_set_use_markup(ADW_PREFERENCES_ROW(row), FALSE);
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), *name ? name : detail);
		if (*detail)
			adw_action_row_set_subtitle(ADW_ACTION_ROW(row), detail);
		g_object_set_data_full(G_OBJECT(row), "search", g_strconcat(name, " ", detail, NULL), g_free);
		GtkWidget *check = gtk_check_button_new();
		g_object_set_data_full(G_OBJECT(check), "key", g_strdup(key), g_free);
		g_signal_connect(check, "toggled", G_CALLBACK(picker_toggled), p);
		adw_action_row_add_prefix(ADW_ACTION_ROW(row), check);
		adw_action_row_set_activatable_widget(ADW_ACTION_ROW(row), check);
		gtk_list_box_append(p->list, row);
		shown++;
	}
	g_strfreev(picked);
	GtkWidget *content;
	if (shown == 0) {
		content = adw_status_page_new();
		adw_status_page_set_icon_name(ADW_STATUS_PAGE(content), "avatar-default-symbolic");
		adw_status_page_set_title(ADW_STATUS_PAGE(content), "No More Contacts");
		adw_status_page_set_description(ADW_STATUS_PAGE(content), "Contacts are added in the Contacts app.");
	} else {
		content = gtk_scrolled_window_new();
		gtk_scrolled_window_set_policy(GTK_SCROLLED_WINDOW(content), GTK_POLICY_NEVER, GTK_POLICY_AUTOMATIC);
		gtk_widget_set_vexpand(content, TRUE);
		gtk_scrolled_window_set_child(GTK_SCROLLED_WINDOW(content), GTK_WIDGET(p->list));
	}
	adw_toolbar_view_set_content(ADW_TOOLBAR_VIEW(view), content);
	adw_dialog_set_child(p->dialog, view);
	adw_dialog_present(p->dialog, GTK_WIDGET(page->dialog));
}

static void address_book_loaded(GObject *source, GAsyncResult *res, gpointer user_data)
{
	struct contacts_page *page = user_data;
	GError *err = NULL;
	GVariant *reply = g_dbus_connection_call_finish(G_DBUS_CONNECTION(source), res, &err);
	if (reply) {
		page->address_book = g_variant_get_child_value(reply, 0);
		g_variant_unref(reply);
	} else {
		fprintf(stderr, "app-info: address book: %s\n", err->message);
		page->address_book_error = g_strdup("Could not read the address book");
		g_error_free(err);
	}
	if (!page->closed) {
		fill_picked(page);
		gtk_widget_set_sensitive(page->add_row, page->address_book != NULL);
	}
	g_object_unref(page->dialog); // may free page

}

static void contacts_allowed_toggled(AdwSwitchRow *row, GParamSpec *pspec, struct contacts_page *page)
{
	gboolean yes = adw_switch_row_get_active(row);
	if (!store_answer(page->info, READ_CONTACTS, yes)) {
		g_signal_handlers_block_by_func(row, contacts_allowed_toggled, page);
		adw_switch_row_set_active(row, !yes);
		g_signal_handlers_unblock_by_func(row, contacts_allowed_toggled, page);
	}
	update_contacts_summary(page->info, page->summary_row);
}

static void contacts_page_closed(AdwDialog *dialog, struct contacts_page *page)
{
	page->closed = TRUE;
}

/* when the dialog is gone, also after a late answer from the service */
static void contacts_page_free(struct contacts_page *page)
{
	g_clear_pointer(&page->address_book, g_variant_unref);
	g_free(page->address_book_error);
	g_ptr_array_unref(page->picked_rows);
	g_free(page);
}

static void contacts_activated(AdwActionRow *row, struct app_info *info)
{
	struct contacts_page *page = g_new0(struct contacts_page, 1);
	page->info = info;
	page->summary_row = row;
	page->picked_rows = g_ptr_array_new();
	page->dialog = adw_dialog_new();
	adw_dialog_set_title(page->dialog, "Contacts");
	adw_dialog_set_content_width(page->dialog, 400);
	adw_dialog_set_content_height(page->dialog, 600);
	g_signal_connect(page->dialog, "closed", G_CALLBACK(contacts_page_closed), page);
	g_object_set_data_full(G_OBJECT(page->dialog), "page", page, (GDestroyNotify)contacts_page_free);
	GtkWidget *view = adw_toolbar_view_new();
	adw_toolbar_view_add_top_bar(ADW_TOOLBAR_VIEW(view), adw_header_bar_new());
	GtkWidget *prefs = adw_preferences_page_new();

	GtkWidget *access = adw_preferences_group_new();
	adw_preferences_group_set_description(ADW_PREFERENCES_GROUP(access),
	                                      "Contact Scopes: the app sees only the contacts you choose here, never your whole address book, "
	                                      "and it cannot change them.");
	GtkWidget *allow = adw_switch_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(allow), "Allow Contacts");
	adw_switch_row_set_active(ADW_SWITCH_ROW(allow), stored_answer(info, READ_CONTACTS) == 1);
	g_signal_connect(allow, "notify::active", G_CALLBACK(contacts_allowed_toggled), page);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(access), allow);
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), ADW_PREFERENCES_GROUP(access));

	page->picked_group = ADW_PREFERENCES_GROUP(adw_preferences_group_new());
	adw_preferences_group_set_title(page->picked_group, "Contacts the App Can See");
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), page->picked_group);
	GtkWidget *add_group = adw_preferences_group_new();
	page->add_row = adw_button_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(page->add_row), "_Add Contacts");
	adw_preferences_row_set_use_underline(ADW_PREFERENCES_ROW(page->add_row), TRUE);
	adw_button_row_set_start_icon_name(ADW_BUTTON_ROW(page->add_row), "list-add-symbolic");
	gtk_widget_set_sensitive(page->add_row, FALSE);
	g_signal_connect(page->add_row, "activated", G_CALLBACK(add_contacts_activated), page);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(add_group), page->add_row);
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), ADW_PREFERENCES_GROUP(add_group));

	page->toasts = ADW_TOAST_OVERLAY(adw_toast_overlay_new());
	adw_toast_overlay_set_child(page->toasts, prefs);
	adw_toolbar_view_set_content(ADW_TOOLBAR_VIEW(view), GTK_WIDGET(page->toasts));
	adw_dialog_set_child(page->dialog, view);
	fill_picked(page);
	/* the address book from the permission service, which reads evolution-data-server */
	g_object_ref(page->dialog); // until loaded
	g_dbus_connection_call(info->bus, "de.nexumia.atl.Permissions", "/de/nexumia/atl/Permissions", "de.nexumia.atl.Permissions",
	                       "AddressBook", NULL, G_VARIANT_TYPE("(a(sss))"), G_DBUS_CALL_FLAGS_NONE, 60000, NULL,
	                       address_book_loaded, page);
	adw_dialog_present(page->dialog, GTK_WIDGET(info->window));
}

/* -------- app stores -------- */

static void update_without_asking_toggled(AdwSwitchRow *row, GParamSpec *pspec, struct app_info *info)
{
	gboolean yes = adw_switch_row_get_active(row);
	if (!store_answer(info, UPDATE_WITHOUT_ASKING, yes)) {
		g_signal_handlers_block_by_func(row, update_without_asking_toggled, info);
		adw_switch_row_set_active(row, !yes);
		g_signal_handlers_unblock_by_func(row, update_without_asking_toggled, info);
	}
}

/* -------- other rows -------- */

static void more_permissions_activated(AdwActionRow *row, struct app_info *info)
{
	const char *argv[] = {"gnome-control-center", "applications", info->id, NULL};
	if (!g_spawn_async(NULL, (char **)argv, NULL, G_SPAWN_SEARCH_PATH, NULL, NULL, NULL, NULL))
		adw_toast_overlay_add_toast(info->toasts, adw_toast_new("GNOME Settings is not installed"));
}

static void clear_data_response(AdwAlertDialog *dialog, const char *response, struct app_info *info)
{
	if (strcmp(response, "clear"))
		return;
	const char *kill_argv[] = {"flatpak", "kill", info->id, NULL};
	if (app_running(info))
		run(kill_argv);
	/* the app's whole data directory, as Android's "Clear storage" */
	char *dir = g_build_filename(g_get_home_dir(), ".var", "app", info->id, NULL);
	const char *rm_argv[] = {"rm", "-rf", "--", dir, NULL};
	gboolean ok = g_str_has_prefix(info->id, APP_PREFIX) && run(rm_argv);
	adw_toast_overlay_add_toast(info->toasts, adw_toast_new(ok ? "Data cleared" : "Could not clear the data"));
	g_free(dir);
}

static void clear_data_activated(AdwButtonRow *row, struct app_info *info)
{
	AdwDialog *dialog = adw_alert_dialog_new("Clear Data?", "All of the app's data, accounts and settings will be removed.");
	adw_alert_dialog_add_responses(ADW_ALERT_DIALOG(dialog), "cancel", "_Cancel", "clear", "C_lear", NULL);
	adw_alert_dialog_set_response_appearance(ADW_ALERT_DIALOG(dialog), "clear", ADW_RESPONSE_DESTRUCTIVE);
	g_signal_connect(dialog, "response", G_CALLBACK(clear_data_response), info);
	adw_dialog_present(dialog, GTK_WIDGET(info->window));
}

static void uninstall_activated(AdwButtonRow *row, struct app_info *info)
{
	/* the existing uninstall page asks and removes the app with its data */
	const char *argv[] = {info->prgname, "--uninstall-flatpak", info->package, NULL};
	if (g_spawn_async(NULL, (char **)argv, NULL, G_SPAWN_SEARCH_PATH, NULL, NULL, NULL, NULL))
		gtk_window_close(info->window);
}

static void all_apps_activated(AdwActionRow *row, struct app_info *info)
{
	const char *argv[] = {info->prgname, "--android-apps", NULL};
	g_spawn_async(NULL, (char **)argv, NULL, G_SPAWN_SEARCH_PATH, NULL, NULL, NULL, NULL);
}

static void close_window(GtkWindow *window, struct app_info *info)
{
	g_application_release(G_APPLICATION(info->app));
}

void app_info_show(GtkApplication *app, const char *package, const char *prgname)
{
	struct app_info *info = g_new0(struct app_info, 1);
	info->app = app;
	info->package = g_strdup(package);
	info->id = g_strconcat(APP_PREFIX, package, NULL);
	info->prgname = g_strdup(prgname);

	char *flatpak = flatpak_user_dir();
	char *desktop_file = g_build_filename(flatpak, "exports", "share", "applications", info->id, NULL);
	char *desktop_path = g_strconcat(desktop_file, ".desktop", NULL);
	GKeyFile *key_file = g_key_file_new();
	if (strchr(package, '/') || !g_key_file_load_from_file(key_file, desktop_path, G_KEY_FILE_NONE, NULL)) {
		fprintf(stderr, "app-info: %s is not installed as a Flatpak\n", package);
		exit(1);
	}
	char *label = g_key_file_get_locale_string(key_file, G_KEY_FILE_DESKTOP_GROUP, G_KEY_FILE_DESKTOP_KEY_NAME, NULL, NULL);
	g_key_file_free(key_file);
	g_free(desktop_path);
	g_free(desktop_file);
	info->bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);

	adw_init();
	g_application_hold(G_APPLICATION(app));
	info->window = GTK_WINDOW(adw_application_window_new(app));
	gtk_window_set_title(info->window, "App Info");
	gtk_window_set_default_size(info->window, 400, 640);
	g_signal_connect(info->window, "destroy", G_CALLBACK(close_window), info);

	GtkWidget *toolbar_view = adw_toolbar_view_new();
	adw_toolbar_view_add_top_bar(ADW_TOOLBAR_VIEW(toolbar_view), adw_header_bar_new());
	info->restart_banner = ADW_BANNER(adw_banner_new("Restart the app to apply the change"));
	adw_banner_set_button_label(info->restart_banner, "_Restart");
	g_signal_connect(info->restart_banner, "button-clicked", G_CALLBACK(restart_clicked), info);
	adw_toolbar_view_add_top_bar(ADW_TOOLBAR_VIEW(toolbar_view), GTK_WIDGET(info->restart_banner));

	GtkWidget *page = adw_preferences_page_new();

	/* who: icon, name, package and version */
	GtkWidget *header = adw_preferences_group_new();
	GtkWidget *box = gtk_box_new(GTK_ORIENTATION_VERTICAL, 6);
	GtkIconTheme *theme = gtk_icon_theme_get_for_display(gtk_widget_get_display(GTK_WIDGET(info->window)));
	char *icons = g_build_filename(flatpak, "exports", "share", "icons", NULL);
	gtk_icon_theme_add_search_path(theme, icons);
	g_free(icons);
	GtkWidget *icon = gtk_image_new_from_icon_name(gtk_icon_theme_has_icon(theme, info->id) ? info->id : "application-x-executable");
	gtk_image_set_pixel_size(GTK_IMAGE(icon), 96);
	gtk_box_append(GTK_BOX(box), icon);
	GtkWidget *name = gtk_label_new(label ? label : package);
	gtk_widget_add_css_class(name, "title-2");
	gtk_label_set_wrap(GTK_LABEL(name), TRUE);
	gtk_box_append(GTK_BOX(box), name);
	char *version_path = app_file(info, "version");
	char *version = NULL;
	g_file_get_contents(version_path, &version, NULL, NULL);
	g_free(version_path);
	char *details = version && *version ? g_strdup_printf("%s\nVersion %s", package, g_strstrip(version)) : g_strdup(package);
	GtkWidget *details_label = gtk_label_new(details);
	gtk_label_set_justify(GTK_LABEL(details_label), GTK_JUSTIFY_CENTER);
	gtk_widget_add_css_class(details_label, "dimmed");
	gtk_box_append(GTK_BOX(box), details_label);
	g_free(details);
	g_free(version);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(header), box);
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(page), ADW_PREFERENCES_GROUP(header));

	/* permissions */
	GtkWidget *permissions = adw_preferences_group_new();
	adw_preferences_group_set_title(ADW_PREFERENCES_GROUP(permissions), "Permissions");
	int network = network_answer(info);
	if (app_requests(info, "android.permission.INTERNET") != 0 || network >= 0) {
		GtkWidget *row = adw_switch_row_new();
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), "Internet");
		adw_action_row_set_subtitle(ADW_ACTION_ROW(row), "Connect to any server");
		adw_switch_row_set_active(ADW_SWITCH_ROW(row), network == 1);
		g_signal_connect(row, "notify::active", G_CALLBACK(internet_toggled), info);
		adw_preferences_group_add(ADW_PREFERENCES_GROUP(permissions), row);
	}
	if (app_requests(info, "android.permission.INTERNET") != 0 || network == 1) {
		GtkWidget *row = adw_action_row_new();
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), "Servers");
		char *summary = servers_summary(info->id);
		adw_action_row_set_subtitle(ADW_ACTION_ROW(row), summary);
		g_free(summary);
		adw_action_row_add_suffix(ADW_ACTION_ROW(row), gtk_image_new_from_icon_name("go-next-symbolic"));
		gtk_list_box_row_set_activatable(GTK_LIST_BOX_ROW(row), TRUE);
		g_signal_connect(row, "activated", G_CALLBACK(servers_activated), info);
		adw_preferences_group_add(ADW_PREFERENCES_GROUP(permissions), row);
	}
	for (gsize i = 0; i < G_N_ELEMENTS(permission_rows); i++) {
		const char *permission = permission_rows[i].permission;
		int answer = info->bus ? stored_answer(info, permission) : -1;
		int requested = app_requests(info, permission);
		if (is_bluetooth(permission)) {
			int scan = info->bus ? stored_answer(info, "android.permission.BLUETOOTH_SCAN") : -1;
			answer = answer == 1 || scan == 1 ? 1 : MAX(answer, scan);
			requested = app_requests_bluetooth(info);
		}
		/* the ones the app requests, and Google services once the app asked for them */
		if (requested == 0 || (requested < 0 && answer < 0) ||
		    (!strcmp(permission_rows[i].permission, "atl.google-services") && answer < 0))
			continue;
		if (!strcmp(permission, READ_CONTACTS)) {
			if (!info->bus)
				continue;
			GtkWidget *row = adw_action_row_new();
			adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), permission_rows[i].title);
			update_contacts_summary(info, ADW_ACTION_ROW(row));
			adw_action_row_add_suffix(ADW_ACTION_ROW(row), gtk_image_new_from_icon_name("go-next-symbolic"));
			gtk_list_box_row_set_activatable(GTK_LIST_BOX_ROW(row), TRUE);
			g_signal_connect(row, "activated", G_CALLBACK(contacts_activated), info);
			adw_preferences_group_add(ADW_PREFERENCES_GROUP(permissions), row);
			continue;
		}
		GtkWidget *row = adw_switch_row_new();
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), permission_rows[i].title);
		adw_action_row_set_subtitle(ADW_ACTION_ROW(row), answer < 0 ? "Asked when the app needs it" : NULL);
		adw_switch_row_set_active(ADW_SWITCH_ROW(row), answer == 1);
		g_object_set_data(G_OBJECT(row), "permission", (gpointer)permission_rows[i].permission);
		g_signal_connect(row, "notify::active", G_CALLBACK(permission_toggled), info);
		adw_preferences_group_add(ADW_PREFERENCES_GROUP(permissions), row);
	}
	GtkWidget *more = adw_action_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(more), "More Permissions");
	adw_action_row_set_subtitle(ADW_ACTION_ROW(more), "Location, camera, notifications in Settings");
	adw_action_row_add_suffix(ADW_ACTION_ROW(more), gtk_image_new_from_icon_name("go-next-symbolic"));
	gtk_list_box_row_set_activatable(GTK_LIST_BOX_ROW(more), TRUE);
	g_signal_connect(more, "activated", G_CALLBACK(more_permissions_activated), info);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(permissions), more);
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(page), ADW_PREFERENCES_GROUP(permissions));

	adw_preferences_page_add(ADW_PREFERENCES_PAGE(page), ADW_PREFERENCES_GROUP(language_group(info)));

	/* app stores: updates without the install page, like Android 12+ allows the installer of record */
	if (app_requests(info, "android.permission.REQUEST_INSTALL_PACKAGES") == 1 && info->bus) {
		GtkWidget *store = adw_preferences_group_new();
		adw_preferences_group_set_title(ADW_PREFERENCES_GROUP(store), "App Store");
		GtkWidget *row = adw_switch_row_new();
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), "Update Apps Without Asking");
		adw_action_row_set_subtitle(ADW_ACTION_ROW(row), "Only apps it installed, and only updates that ask for no new permissions");
		adw_switch_row_set_active(ADW_SWITCH_ROW(row), stored_answer(info, UPDATE_WITHOUT_ASKING) == 1);
		g_signal_connect(row, "notify::active", G_CALLBACK(update_without_asking_toggled), info);
		adw_preferences_group_add(ADW_PREFERENCES_GROUP(store), row);
		adw_preferences_page_add(ADW_PREFERENCES_PAGE(page), ADW_PREFERENCES_GROUP(store));
	}

	/* the settings for all Android apps */
	GtkWidget *all_group = adw_preferences_group_new();
	GtkWidget *all = adw_action_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(all), "All Android Apps");
	adw_action_row_set_subtitle(ADW_ACTION_ROW(all), "Navigation, push server, installed apps");
	adw_action_row_add_suffix(ADW_ACTION_ROW(all), gtk_image_new_from_icon_name("go-next-symbolic"));
	gtk_list_box_row_set_activatable(GTK_LIST_BOX_ROW(all), TRUE);
	g_signal_connect(all, "activated", G_CALLBACK(all_apps_activated), info);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(all_group), all);
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(page), ADW_PREFERENCES_GROUP(all_group));

	/* storage and removal */
	GtkWidget *actions = adw_preferences_group_new();
	GtkWidget *clear = adw_button_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(clear), "_Clear Data");
	adw_preferences_row_set_use_underline(ADW_PREFERENCES_ROW(clear), TRUE);
	g_signal_connect(clear, "activated", G_CALLBACK(clear_data_activated), info);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(actions), clear);
	GtkWidget *uninstall = adw_button_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(uninstall), "_Uninstall");
	adw_preferences_row_set_use_underline(ADW_PREFERENCES_ROW(uninstall), TRUE);
	gtk_widget_add_css_class(uninstall, "destructive-action");
	g_signal_connect(uninstall, "activated", G_CALLBACK(uninstall_activated), info);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(actions), uninstall);
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(page), ADW_PREFERENCES_GROUP(actions));

	info->toasts = ADW_TOAST_OVERLAY(adw_toast_overlay_new());
	adw_toast_overlay_set_child(info->toasts, page);
	adw_toolbar_view_set_content(ADW_TOOLBAR_VIEW(toolbar_view), GTK_WIDGET(info->toasts));
	adw_application_window_set_content(ADW_APPLICATION_WINDOW(info->window), toolbar_view);
	g_free(label);
	g_free(flatpak);
	gtk_window_present(info->window);
}
