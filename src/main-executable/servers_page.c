/* App info's "Servers" page (docs/server-log.md, #254): the app's server log, which
 * server_log_hooks.c writes in the app's sandbox, read-only and grouped by base domain. Runs on the
 * host. The log can be turned off for all apps on the "Android apps" page: ATL_SERVER_LOG=off in the
 * global Flatpak user override, which the app cannot change. */

#include <adwaita.h>
#include <fcntl.h>
#include <glib/gstdio.h>
#include <string.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

#ifdef HAVE_LIBPSL
#include <libpsl.h>
#endif

#include "../server-log/server_log.h"
#include "servers_page.h"

/* -------- Flatpak overrides -------- */

static char *flatpak_user_dir(void)
{
	const char *dir = g_getenv("FLATPAK_USER_DIR");
	return dir ? g_strdup(dir) : g_build_filename(g_get_user_data_dir(), "flatpak", NULL);
}

/* an environment variable of the override of id, or of the global override for NULL */
static char *override_env(const char *id, const char *name)
{
	char *dir = flatpak_user_dir();
	char *path = g_build_filename(dir, "overrides", id ? id : "global", NULL);
	char *value = NULL;
	GKeyFile *key_file = g_key_file_new();
	if (g_key_file_load_from_file(key_file, path, G_KEY_FILE_NONE, NULL))
		value = g_key_file_get_string(key_file, "Environment", name, NULL);
	g_key_file_free(key_file);
	g_free(path);
	g_free(dir);
	return value;
}

static gboolean set_override_env(const char *id, const char *name, const char *value)
{
	char *arg = value && *value ? g_strdup_printf("--env=%s=%s", name, value) : g_strdup_printf("--unset-env=%s", name);
	const char *argv[] = {"flatpak", "override", "--user", arg, id, NULL};
	int wait_status;
	GError *err = NULL;
	gboolean ok = g_spawn_sync(NULL, (char **)argv, NULL, G_SPAWN_SEARCH_PATH | G_SPAWN_STDOUT_TO_DEV_NULL, NULL, NULL, NULL, NULL,
	                           &wait_status, &err) &&
	              g_spawn_check_wait_status(wait_status, &err);
	if (!ok) {
		fprintf(stderr, "servers: flatpak override: %s\n", err->message);
		g_error_free(err);
	}
	g_free(arg);
	return ok;
}

/* -------- the app's servers -------- */

struct server {
	char *name; // host name or IP address
	gboolean is_ip;
	gint64 first_seen;
	char *base; // base domain, the name itself for IPs
};

struct servers {
	gint64 last_visit;
	GPtrArray *servers; // struct server *
	GHashTable *by_name;
};

static void server_free(struct server *server)
{
	g_free(server->name);
	g_free(server->base);
	g_free(server);
}

static char *base_domain(const char *name)
{
#ifdef HAVE_LIBPSL
	static const psl_ctx_t *psl;
	if (!psl)
		psl = psl_latest(NULL);
	if (!psl)
		psl = psl_builtin();
	const char *registrable = psl ? psl_registrable_domain(psl, name) : NULL;
	if (registrable)
		return g_strdup(registrable);
#endif
	/* the last two labels */
	const char *last = strrchr(name, '.');
	if (!last)
		return g_strdup(name);
	const char *start = name;
	for (const char *p = name; p < last; p++)
		if (*p == '.')
			start = p + 1;
	return g_strdup(start);
}

/* the app writes its log and the host reads it: only a regular file of the size the app's own code
 * stops at, so a FIFO or an endless file in its place does not hang or fill App info */
#define LOG_READ_MAX (2 * 1024 * 1024)

static char *read_app_log(const char *path)
{
	int fd = g_open(path, O_RDONLY | O_NONBLOCK | O_NOFOLLOW | O_CLOEXEC, 0);
	if (fd < 0)
		return NULL;
	struct stat st;
	char *contents = NULL;
	if (!fstat(fd, &st) && S_ISREG(st.st_mode) && st.st_size <= LOG_READ_MAX) {
		contents = g_malloc0(st.st_size + 1);
		ssize_t len = 0, n;
		while (len < st.st_size && (n = read(fd, contents + len, st.st_size - len)) > 0)
			len += n;
	}
	close(fd);
	return contents;
}

static void read_log(struct servers *s, const char *path)
{
	char *contents = read_app_log(path);
	if (!contents)
		return;
	char **lines = g_strsplit(contents, "\n", -1);
	for (char **line = lines; *line; line++) {
		char **fields = g_strsplit(*line, "\t", 3);
		char name[SERVER_NAME_MAX + 1];
		gboolean is_ip = fields[0] && g_hostname_is_ip_address(fields[0]);
		if (fields[0] && fields[1] && (is_ip || server_name_normalize(fields[0], name))) {
			const char *key = is_ip ? fields[0] : name;
			gint64 seen = g_ascii_strtoll(fields[1], NULL, 10);
			struct server *server = g_hash_table_lookup(s->by_name, key);
			if (!server) {
				server = g_new0(struct server, 1);
				server->name = g_strdup(key);
				server->is_ip = is_ip;
				server->first_seen = seen;
				server->base = is_ip ? g_strdup(key) : base_domain(key);
				g_ptr_array_add(s->servers, server);
				g_hash_table_insert(s->by_name, server->name, server);
			} else if (seen < server->first_seen) {
				server->first_seen = seen;
			}
		}
		g_strfreev(fields);
	}
	g_strfreev(lines);
	g_free(contents);
}

static char *visits_path(void)
{
	return g_build_filename(g_get_user_state_dir(), "android-translation-layer", "servers-visited", NULL);
}

static gint64 last_visit(const char *id)
{
	char *path = visits_path();
	GKeyFile *key_file = g_key_file_new();
	gint64 time = 0;
	if (g_key_file_load_from_file(key_file, path, G_KEY_FILE_NONE, NULL))
		time = g_key_file_get_int64(key_file, "visited", id, NULL);
	g_key_file_free(key_file);
	g_free(path);
	return time;
}

static void store_visit(const char *id)
{
	char *path = visits_path();
	GKeyFile *key_file = g_key_file_new();
	g_key_file_load_from_file(key_file, path, G_KEY_FILE_NONE, NULL);
	g_key_file_set_int64(key_file, "visited", id, g_get_real_time() / G_USEC_PER_SEC);
	char *dir = g_path_get_dirname(path);
	g_mkdir_with_parents(dir, 0700);
	g_key_file_save_to_file(key_file, path, NULL);
	g_free(dir);
	g_key_file_free(key_file);
	g_free(path);
}

static int compare_newest(gconstpointer a, gconstpointer b)
{
	const struct server *x = *(struct server *const *)a, *y = *(struct server *const *)b;
	return (y->first_seen > x->first_seen) - (y->first_seen < x->first_seen);
}

static struct servers *servers_load(const char *id)
{
	struct servers *s = g_new0(struct servers, 1);
	s->servers = g_ptr_array_new_with_free_func((GDestroyNotify)server_free);
	s->by_name = g_hash_table_new(g_str_hash, g_str_equal);
	char *log = g_build_filename(g_get_home_dir(), ".var", "app", id, "config", "atl", "servers", NULL);
	char *old = g_strconcat(log, ".1", NULL);
	read_log(s, old);
	read_log(s, log);
	g_free(old);
	g_free(log);
	g_ptr_array_sort(s->servers, compare_newest);
	s->last_visit = last_visit(id);
	return s;
}

static void servers_free(struct servers *s)
{
	g_ptr_array_unref(s->servers);
	g_hash_table_unref(s->by_name);
	g_free(s);
}

char *servers_summary(const char *id)
{
	struct servers *s = servers_load(id);
	guint contacted = s->servers->len;
	servers_free(s);
	if (!contacted)
		return g_strdup("None contacted yet");
	return g_strdup_printf("%u contacted", contacted);
}

/* -------- the page -------- */

static gboolean log_off(const char *id)
{
	/* the app's own override beats the global one, as for any variable */
	char *value = override_env(id, SERVER_LOG_ENV);
	if (!value)
		value = override_env(NULL, SERVER_LOG_ENV);
	gboolean off = server_log_value_off(value);
	g_free(value);
	return off;
}

static GtkWidget *server_row(struct servers *s, struct server *server)
{
	GDateTime *time = g_date_time_new_from_unix_local(server->first_seen);
	char *when = time ? g_date_time_format(time, "%e %b %Y, %H:%M") : g_strdup("");
	if (time)
		g_date_time_unref(time);
	char *subtitle = g_strdup_printf("%s%s", server->first_seen > s->last_visit ? "New · " : "", g_strstrip(when));
	GtkWidget *row = adw_action_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), server->name);
	adw_preferences_row_set_use_markup(ADW_PREFERENCES_ROW(row), FALSE);
	adw_action_row_set_subtitle(ADW_ACTION_ROW(row), subtitle);
	g_free(subtitle);
	g_free(when);
	return row;
}

/* the servers of one base domain under it, or the plain row if the base domain is all there is */
static GtkWidget *group_row(struct servers *s, const char *base, GPtrArray *members)
{
	struct server *first = g_ptr_array_index(members, 0);
	if (members->len == 1 && !strcmp(first->name, base))
		return server_row(s, first);
	GtkWidget *expander = adw_expander_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(expander), base);
	adw_preferences_row_set_use_markup(ADW_PREFERENCES_ROW(expander), FALSE);
	gboolean new = FALSE;
	for (guint i = 0; i < members->len; i++) {
		struct server *server = g_ptr_array_index(members, i);
		new |= server->first_seen > s->last_visit;
		adw_expander_row_add_row(ADW_EXPANDER_ROW(expander), server_row(s, server));
	}
	char *subtitle = g_strdup_printf("%s%u %s", new ? "New · " : "", members->len, members->len == 1 ? "server" : "servers");
	adw_expander_row_set_subtitle(ADW_EXPANDER_ROW(expander), subtitle);
	g_free(subtitle);
	return expander;
}

void servers_page_show(GtkWidget *parent, const char *id)
{
	struct servers *s = servers_load(id);

	AdwDialog *dialog = adw_dialog_new();
	adw_dialog_set_title(dialog, "Servers");
	adw_dialog_set_content_width(dialog, 400);
	adw_dialog_set_content_height(dialog, 640);
	GtkWidget *view = adw_toolbar_view_new();
	adw_toolbar_view_add_top_bar(ADW_TOOLBAR_VIEW(view), adw_header_bar_new());
	GtkWidget *prefs = adw_preferences_page_new();

	/* names grouped by base domain, newest first */
	GtkWidget *names = adw_preferences_group_new();
	adw_preferences_group_set_description(ADW_PREFERENCES_GROUP(names),
	                                      log_off(id)
	                                          ? "The server log is off: nothing new is recorded. Turn it on on the Android apps page."
	                                          : "Servers this app looked up or connected to, with the time first seen. Only names and "
	                                            "addresses are kept, on this phone. The list can be incomplete.");
	GtkWidget *ips = adw_preferences_group_new();
	adw_preferences_group_set_title(ADW_PREFERENCES_GROUP(ips), "Fixed Addresses");
	adw_preferences_group_set_description(ADW_PREFERENCES_GROUP(ips), "Connections without a looked-up name.");
	GHashTable *groups = g_hash_table_new_full(g_str_hash, g_str_equal, NULL, (GDestroyNotify)g_ptr_array_unref);
	GPtrArray *bases = g_ptr_array_new();
	int n_ips = 0;
	for (guint i = 0; i < s->servers->len; i++) {
		struct server *server = g_ptr_array_index(s->servers, i);
		if (server->is_ip) {
			adw_preferences_group_add(ADW_PREFERENCES_GROUP(ips), server_row(s, server));
			n_ips++;
			continue;
		}
		GPtrArray *members = g_hash_table_lookup(groups, server->base);
		if (!members) {
			members = g_ptr_array_new();
			g_hash_table_insert(groups, server->base, members);
			g_ptr_array_add(bases, server->base);
		}
		g_ptr_array_add(members, server);
	}
	for (guint i = 0; i < bases->len; i++) {
		const char *base = g_ptr_array_index(bases, i);
		adw_preferences_group_add(ADW_PREFERENCES_GROUP(names), group_row(s, base, g_hash_table_lookup(groups, base)));
	}
	if (!s->servers->len) {
		GtkWidget *row = adw_action_row_new();
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), "None yet");
		adw_action_row_set_subtitle(ADW_ACTION_ROW(row), "Servers appear after the app used the network");
		adw_preferences_group_add(ADW_PREFERENCES_GROUP(names), row);
	}
	g_ptr_array_unref(bases);
	g_hash_table_unref(groups);
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), ADW_PREFERENCES_GROUP(names));
	if (n_ips)
		adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), ADW_PREFERENCES_GROUP(ips));
	else
		g_object_unref(g_object_ref_sink(ips));

	adw_toolbar_view_set_content(ADW_TOOLBAR_VIEW(view), prefs);
	adw_dialog_set_child(dialog, view);
	servers_free(s);
	store_visit(id); // "New" marks what came after this visit, next time
	adw_dialog_present(dialog, parent);
}

/* -------- the switch on the Android apps page -------- */

static void log_toggled(AdwSwitchRow *row, GParamSpec *pspec, gpointer data)
{
	static gboolean reverting;
	if (reverting)
		return;
	if (!set_override_env(NULL, SERVER_LOG_ENV, adw_switch_row_get_active(row) ? NULL : "off")) {
		reverting = TRUE;
		adw_switch_row_set_active(row, !adw_switch_row_get_active(row));
		reverting = FALSE;
	}
}

GtkWidget *servers_log_row(void)
{
	GtkWidget *row = adw_switch_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), "Server Log");
	adw_action_row_set_subtitle(ADW_ACTION_ROW(row), "Which servers each app contacts, shown in its App info");
	char *value = override_env(NULL, SERVER_LOG_ENV);
	adw_switch_row_set_active(ADW_SWITCH_ROW(row), !server_log_value_off(value));
	g_free(value);
	g_signal_connect(row, "notify::active", G_CALLBACK(log_toggled), NULL);
	return row;
}
