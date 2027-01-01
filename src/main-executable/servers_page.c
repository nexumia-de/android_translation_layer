/* App info's "Servers" page and the rules for all apps on the "Android apps" page (docs/domain-filter.md,
 * #254). Runs on the host. Reads the app's server log (written by domain_hooks.c in the app's
 * sandbox), the block list of the app's engine copy and the rules, which are environment variables
 * of Flatpak user overrides: ATL_DOMAIN_RULES of the app, ATL_DOMAIN_RULES_ALL and ATL_DOMAIN_FILTER
 * of the global override. The app cannot change them; they apply when the app starts. */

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

#include "../domain-filter/domain_filter.h"
#include "adw_compat.h"
#include "servers_page.h"

#define RULES     DOMAIN_FILTER_RULES_ENV
#define RULES_ALL DOMAIN_FILTER_RULES_ALL_ENV

/* -------- shared with the Android apps page -------- */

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

/* g_strdup'd result of domain_rules_set */
static char *rules_set(const char *rules, const char *name, char op)
{
	char *set = domain_rules_set(rules, name, op);
	char *copy = g_strdup(set ? set : rules);
	free(set);
	return copy;
}

static const char *reason(enum domain_verdict verdict)
{
	switch (verdict) {
		case DOMAIN_ALLOWED_BY_RULE:
			return "Allowed by you";
		case DOMAIN_ALLOWED_BY_RULE_ALL:
			return "Allowed for all apps";
		case DOMAIN_BLOCKED_BY_LIST:
			return "Tracker list";
		case DOMAIN_BLOCKED_BY_RULE:
			return "Blocked by you";
		case DOMAIN_BLOCKED_BY_RULE_ALL:
			return "Blocked for all apps";
		default:
			return "Allowed";
	}
}

/* -------- the app's servers -------- */

struct server {
	char *name; // host name or IP address
	gboolean is_ip;
	gint64 first_seen;
	char *base; // base domain, the name itself for IPs
	GtkWidget *row;
	GtkWidget *toggle; // the switch of a group's base domain row, else NULL
};

struct servers {
	char *id;
	char *package;
	struct domain_list *list;
	char *list_version;
	char *rules;
	char *rules_all;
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
		char name[DOMAIN_MAX_NAME + 1];
		gboolean is_ip = fields[0] && g_hostname_is_ip_address(fields[0]);
		if (fields[0] && fields[1] && (is_ip || domain_normalize(fields[0], name))) {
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

static char *app_files(const char *id, const char *name)
{
	char *dir = flatpak_user_dir();
	char *path = g_build_filename(dir, "app", id, "current", "active", "files", "share", "atl", name, NULL);
	g_free(dir);
	return path;
}

static int compare_newest(gconstpointer a, gconstpointer b)
{
	const struct server *x = *(struct server *const *)a, *y = *(struct server *const *)b;
	return (y->first_seen > x->first_seen) - (y->first_seen < x->first_seen);
}

static struct servers *servers_load(const char *id, const char *package)
{
	struct servers *s = g_new0(struct servers, 1);
	s->id = g_strdup(id);
	s->package = g_strdup(package);
	s->servers = g_ptr_array_new_with_free_func((GDestroyNotify)server_free);
	s->by_name = g_hash_table_new(g_str_hash, g_str_equal);
	char *list_path = app_files(id, DOMAIN_FILTER_LIST);
	s->list = domain_list_open(list_path);
	char *version_path = g_strconcat(list_path, ".version", NULL);
	if (g_file_get_contents(version_path, &s->list_version, NULL, NULL))
		g_strstrip(s->list_version);
	g_free(version_path);
	g_free(list_path);
	s->rules = override_env(id, RULES);
	s->rules_all = override_env(NULL, RULES_ALL);
	char *log = g_build_filename(g_get_home_dir(), ".var", "app", id, "config", "atl", "domains", NULL);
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
	domain_list_close(s->list);
	g_ptr_array_unref(s->servers);
	g_hash_table_unref(s->by_name);
	g_free(s->list_version);
	g_free(s->rules);
	g_free(s->rules_all);
	g_free(s->id);
	g_free(s->package);
	g_free(s);
}

static enum domain_verdict verdict_for(struct servers *s, const char *name, gboolean is_ip)
{
	return is_ip ? domain_filter_check_ip(s->rules, s->rules_all, name) : domain_filter_check(s->list, s->rules, s->rules_all, name);
}

static void count(struct servers *s, int *contacted, int *blocked)
{
	*contacted = s->servers->len;
	*blocked = 0;
	for (guint i = 0; i < s->servers->len; i++) {
		struct server *server = g_ptr_array_index(s->servers, i);
		*blocked += domain_verdict_blocked(verdict_for(s, server->name, server->is_ip));
	}
}

char *servers_summary(const char *id)
{
	struct servers *s = servers_load(id, "");
	int contacted, blocked;
	count(s, &contacted, &blocked);
	servers_free(s);
	if (!contacted)
		return g_strdup("None contacted yet");
	return g_strdup_printf("%d contacted, %d blocked", contacted, blocked);
}

/* -------- the page -------- */

struct servers_page {
	struct servers *s;
	AdwDialog *dialog;
	AdwToastOverlay *toasts;
	GtkWidget *list_row;
	GPtrArray *groups; // GtkWidget * expander rows, with "servers" GPtrArray of struct server *
	gboolean updating;
	void (*changed)(gpointer data);
	gpointer changed_data;
	GtkWidget *summary_row;
	void (*restart)(gpointer data);
};

static void toast(struct servers_page *page, const char *text)
{
	adw_toast_overlay_add_toast(page->toasts, adw_toast_new(text));
}

static char *row_subtitle(struct servers_page *page, struct server *server)
{
	enum domain_verdict verdict = verdict_for(page->s, server->name, server->is_ip);
	GDateTime *time = g_date_time_new_from_unix_local(server->first_seen);
	char *when = time ? g_date_time_format(time, "%e %b %Y, %H:%M") : g_strdup("");
	if (time)
		g_date_time_unref(time);
	char *subtitle = g_strdup_printf("%s%s · %s", reason(verdict), server->first_seen > page->s->last_visit ? " · New" : "", g_strstrip(when));
	g_free(when);
	return subtitle;
}

static void update_block_all_menu(struct servers_page *page, GtkWidget *row);

/* switches and reasons after a change of the rules */
static void refresh(struct servers_page *page)
{
	struct servers *s = page->s;
	page->updating = TRUE;
	gboolean list_off = domain_rules_list_off(s->rules) || domain_rules_list_off(s->rules_all);
	adw_switch_row_set_active(ADW_SWITCH_ROW(page->list_row), s->list && !list_off);
	gtk_widget_set_sensitive(page->list_row, s->list && !domain_rules_list_off(s->rules_all));
	for (guint i = 0; i < s->servers->len; i++) {
		struct server *server = g_ptr_array_index(s->servers, i);
		if (!server->row)
			continue;
		gboolean allowed = !domain_verdict_blocked(verdict_for(s, server->name, server->is_ip));
		char *subtitle = row_subtitle(page, server);
		adw_action_row_set_subtitle(ADW_ACTION_ROW(server->row), subtitle);
		g_free(subtitle);
		adw_switch_row_set_active(ADW_SWITCH_ROW(server->row), allowed);
		update_block_all_menu(page, server->row);
	}
	for (guint i = 0; i < page->groups->len; i++) {
		GtkWidget *expander = g_ptr_array_index(page->groups, i);
		GPtrArray *members = g_object_get_data(G_OBJECT(expander), "servers");
		const char *base = g_object_get_data(G_OBJECT(expander), "base");
		GtkWidget *toggle = g_object_get_data(G_OBJECT(expander), "toggle");
		int blocked = 0;
		gboolean new = FALSE;
		for (guint j = 0; j < members->len; j++) {
			struct server *server = g_ptr_array_index(members, j);
			blocked += domain_verdict_blocked(verdict_for(s, server->name, FALSE));
			new |= server->first_seen > s->last_visit;
		}
		enum domain_verdict verdict = verdict_for(s, base, FALSE);
		char *subtitle = g_strdup_printf("%s · %u %s, %d blocked%s", reason(verdict), members->len, members->len == 1 ? "server" : "servers", blocked, new ? " · New" : "");
		adw_expander_row_set_subtitle(ADW_EXPANDER_ROW(expander), subtitle);
		g_free(subtitle);
		gtk_switch_set_active(GTK_SWITCH(toggle), !domain_verdict_blocked(verdict));
		update_block_all_menu(page, expander);
	}
	if (page->summary_row) {
		char *summary = servers_summary(s->id);
		adw_action_row_set_subtitle(ADW_ACTION_ROW(page->summary_row), summary);
		g_free(summary);
	}
	page->updating = FALSE;
}

static gboolean save_rules(struct servers_page *page, char *rules)
{
	if (!domain_rules_valid(rules) || !set_override_env(page->s->id, RULES, rules)) {
		toast(page, "Could not save the change");
		g_free(rules);
		refresh(page);
		return FALSE;
	}
	g_free(page->s->rules);
	page->s->rules = rules;
	refresh(page);
	if (page->changed)
		page->changed(page->changed_data);
	return TRUE;
}

/* a rule of its own for name only when the other rules and the list do not already decide so */
static void set_allowed(struct servers_page *page, const char *name, gboolean is_ip, gboolean allowed)
{
	char *without = rules_set(page->s->rules, name, 0);
	char *old = page->s->rules;
	page->s->rules = without;
	gboolean blocked_without = domain_verdict_blocked(verdict_for(page->s, name, is_ip));
	page->s->rules = old;
	if (blocked_without == !allowed) {
		save_rules(page, without);
	} else {
		save_rules(page, rules_set(without, name, allowed ? '+' : '-'));
		g_free(without);
	}
}

static void server_toggled(AdwSwitchRow *row, GParamSpec *pspec, struct servers_page *page)
{
	if (page->updating)
		return;
	struct server *server = g_object_get_data(G_OBJECT(row), "server");
	set_allowed(page, server->name, server->is_ip, adw_switch_row_get_active(row));
}

static void group_toggled(GtkSwitch *toggle, GParamSpec *pspec, struct servers_page *page)
{
	if (page->updating)
		return;
	set_allowed(page, g_object_get_data(G_OBJECT(toggle), "base"), FALSE, gtk_switch_get_active(toggle));
}

static void list_toggled(AdwSwitchRow *row, GParamSpec *pspec, struct servers_page *page)
{
	if (page->updating)
		return;
	save_rules(page, rules_set(page->s->rules, "list", adw_switch_row_get_active(row) ? 0 : '!'));
}

/* the rule for all apps about name: '+', '-' or 0 */
static char rule_for_all(struct servers *s, const char *name)
{
	char *without = rules_set(s->rules_all, name, 0);
	gboolean own = g_strcmp0(without, s->rules_all ? s->rules_all : "") != 0;
	g_free(without);
	return own ? domain_rules_match(s->rules_all, name) : 0;
}

/* "Block for all apps" on an app's page: the rule for all apps, and this app's own rule about the
 * name goes, which would come first */
static void block_all_clicked(GtkButton *button, struct servers_page *page)
{
	const char *name = g_object_get_data(G_OBJECT(button), "name");
	gtk_popover_popdown(GTK_POPOVER(gtk_widget_get_ancestor(GTK_WIDGET(button), GTK_TYPE_POPOVER)));
	/* read again: the Android apps page may have changed them meanwhile */
	char *old = override_env(NULL, RULES_ALL);
	char *rules_all = rules_set(old, name, '-');
	g_free(old);
	if (!domain_rules_valid(rules_all) || !set_override_env(NULL, RULES_ALL, rules_all)) {
		toast(page, "Could not save the change");
		g_free(rules_all);
		return;
	}
	g_free(page->s->rules_all);
	page->s->rules_all = rules_all;
	char *own = rules_set(page->s->rules, name, 0);
	if (g_strcmp0(own, page->s->rules ? page->s->rules : "")) {
		if (!save_rules(page, own))
			return;
	} else {
		g_free(own);
		refresh(page);
		if (page->changed)
			page->changed(page->changed_data);
	}
	toast(page, "Blocked for all apps from their next start");
}

/* the row's menu with "Block for All Apps" */
static GtkWidget *block_all_menu(struct servers_page *page, const char *name)
{
	GtkWidget *button = gtk_button_new_with_mnemonic("_Block for All Apps");
	gtk_widget_add_css_class(button, "flat");
	g_object_set_data_full(G_OBJECT(button), "name", g_strdup(name), g_free);
	g_signal_connect(button, "clicked", G_CALLBACK(block_all_clicked), page);
	GtkWidget *popover = gtk_popover_new();
	gtk_popover_set_child(GTK_POPOVER(popover), button);
	GtkWidget *menu = gtk_menu_button_new();
	gtk_menu_button_set_icon_name(GTK_MENU_BUTTON(menu), "view-more-symbolic");
	gtk_menu_button_set_popover(GTK_MENU_BUTTON(menu), popover);
	gtk_widget_set_valign(menu, GTK_ALIGN_CENTER);
	gtk_widget_add_css_class(menu, "flat");
	gtk_accessible_update_property(GTK_ACCESSIBLE(menu), GTK_ACCESSIBLE_PROPERTY_LABEL, name, -1);
	g_object_set_data(G_OBJECT(menu), "block-button", button);
	return menu;
}

static void update_block_all_menu(struct servers_page *page, GtkWidget *row)
{
	GtkWidget *menu = g_object_get_data(G_OBJECT(row), "menu");
	GtkWidget *button = g_object_get_data(G_OBJECT(menu), "block-button");
	gtk_widget_set_sensitive(button, rule_for_all(page->s, g_object_get_data(G_OBJECT(button), "name")) != '-');
}

static GtkWidget *server_row(struct servers_page *page, struct server *server)
{
	GtkWidget *row = adw_switch_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), server->name);
	adw_preferences_row_set_use_markup(ADW_PREFERENCES_ROW(row), FALSE);
	g_object_set_data(G_OBJECT(row), "server", server);
	g_signal_connect(row, "notify::active", G_CALLBACK(server_toggled), page);
	GtkWidget *menu = block_all_menu(page, server->name);
	adw_action_row_add_suffix(ADW_ACTION_ROW(row), menu);
	g_object_set_data(G_OBJECT(row), "menu", menu);
	server->row = row;
	return row;
}

/* -------- sharing -------- */

static void share_clicked(AdwButtonRow *row, struct servers_page *page)
{
	const char *rules = page->s->rules ? page->s->rules : "";
	gdk_clipboard_set_text(gtk_widget_get_clipboard(GTK_WIDGET(row)), rules);
	toast(page, *rules ? "Rules copied" : "No rules for this app yet");
}

/* each entry of text applied to the app's rules: a later one about the same name wins */
static void apply_rules(struct servers_page *page, const char *text)
{
	char *rules = g_strdup(page->s->rules ? page->s->rules : "");
	char **entries = g_strsplit(text, ",", -1);
	for (char **entry = entries; *entry; entry++) {
		char *e = g_strstrip(*entry);
		char *next = NULL;
		if (!strcmp(e, "!list"))
			next = rules_set(rules, "list", '!');
		else if (*e == '+' || *e == '-')
			next = rules_set(rules, e + 1, *e);
		if (next) {
			g_free(rules);
			rules = next;
		}
	}
	g_strfreev(entries);
	if (save_rules(page, rules))
		toast(page, "Rules applied");
}

static void paste_response(AdwAlertDialog *dialog, const char *response, struct servers_page *page)
{
	if (strcmp(response, "apply"))
		return;
	GtkEditable *entry = g_object_get_data(G_OBJECT(dialog), "entry");
	char *text = g_strstrip(g_strdup(gtk_editable_get_text(entry)));
	if (*text && domain_rules_valid(text))
		apply_rules(page, text);
	else
		toast(page, "Not valid rules, e.g. -sentry.io,+api.example.com");
	g_free(text);
}

static void paste_clicked(AdwButtonRow *row, struct servers_page *page)
{
	AdwDialog *dialog = adw_alert_dialog_new("Paste Rules", "Rules someone shared, e.g. -sentry.io,+api.example.com. They are added to this app's rules.");
	GtkWidget *entry = gtk_entry_new();
	gtk_entry_set_activates_default(GTK_ENTRY(entry), TRUE);
	adw_alert_dialog_set_extra_child(ADW_ALERT_DIALOG(dialog), entry);
	g_object_set_data(G_OBJECT(dialog), "entry", entry);
	adw_alert_dialog_add_responses(ADW_ALERT_DIALOG(dialog), "cancel", "_Cancel", "apply", "_Add", NULL);
	adw_alert_dialog_set_default_response(ADW_ALERT_DIALOG(dialog), "apply");
	g_signal_connect(dialog, "response", G_CALLBACK(paste_response), page);
	adw_dialog_present(dialog, GTK_WIDGET(page->dialog));
}

static void suggestion_clicked(GtkButton *button, struct servers_page *page)
{
	apply_rules(page, g_object_get_data(G_OBJECT(button), "rules"));
}

static void allow_all_response(AdwAlertDialog *dialog, const char *response, struct servers_page *page)
{
	if (strcmp(response, "allow"))
		return;
	char *set = domain_rules_allow_all(page->s->rules);
	if (!set)
		return;
	char *rules = g_strdup(set);
	free(set);
	if (!save_rules(page, rules))
		return;
	toast(page, "All servers allowed from the next start");
	if (page->restart)
		page->restart(page->changed_data);
}

static void allow_all_clicked(AdwButtonRow *row, struct servers_page *page)
{
	AdwDialog *dialog = adw_alert_dialog_new("Allow All Servers?",
	                                         "The tracker list is turned off for this app and your block rules for it are removed. "
	                                         "Rules for all apps still apply. A running app restarts.");
	adw_alert_dialog_add_responses(ADW_ALERT_DIALOG(dialog), "cancel", "_Cancel", "allow", "_Allow All and Restart", NULL);
	adw_alert_dialog_set_response_appearance(ADW_ALERT_DIALOG(dialog), "allow", ADW_RESPONSE_DESTRUCTIVE);
	g_signal_connect(dialog, "response", G_CALLBACK(allow_all_response), page);
	adw_dialog_present(dialog, GTK_WIDGET(page->dialog));
}

/* /app/share/atl/domain-rules/<package> of the engine: comment lines (#) explain, the other lines are
 * rules. Shown as a suggestion, applied only when the owner taps it. */
static GtkWidget *suggestions_group(struct servers_page *page)
{
	char *name = g_build_filename("domain-rules", page->s->package, NULL);
	char *path = app_files(page->s->id, name);
	g_free(name);
	char *contents = NULL;
	gboolean found = g_file_get_contents(path, &contents, NULL, NULL);
	g_free(path);
	if (!found)
		return NULL;
	GString *about = g_string_new(NULL), *rules = g_string_new(NULL);
	char **lines = g_strsplit(contents, "\n", -1);
	for (char **line = lines; *line; line++) {
		char *l = g_strstrip(*line);
		if (*l == '#')
			g_string_append_printf(about, "%s%s", about->len ? " " : "", g_strstrip(l + 1));
		else if (*l)
			g_string_append_printf(rules, "%s%s", rules->len ? "," : "", l);
	}
	g_strfreev(lines);
	g_free(contents);
	GtkWidget *group = NULL;
	if (rules->len && domain_rules_valid(rules->str)) {
		group = adw_preferences_group_new();
		adw_preferences_group_set_title(ADW_PREFERENCES_GROUP(group), "Suggestions");
		adw_preferences_group_set_description(ADW_PREFERENCES_GROUP(group), about->len ? about->str : "Rules other ATL users found for this app");
		GtkWidget *row = adw_action_row_new();
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), rules->str);
		adw_preferences_row_set_use_markup(ADW_PREFERENCES_ROW(row), FALSE);
		GtkWidget *apply = gtk_button_new_with_mnemonic("_Apply");
		gtk_widget_set_valign(apply, GTK_ALIGN_CENTER);
		g_object_set_data_full(G_OBJECT(apply), "rules", g_strdup(rules->str), g_free);
		g_signal_connect(apply, "clicked", G_CALLBACK(suggestion_clicked), page);
		adw_action_row_add_suffix(ADW_ACTION_ROW(row), apply);
		adw_preferences_group_add(ADW_PREFERENCES_GROUP(group), row);
	}
	g_string_free(about, TRUE);
	g_string_free(rules, TRUE);
	return group;
}

static void page_free(struct servers_page *page)
{
	g_ptr_array_unref(page->groups);
	servers_free(page->s);
	g_free(page);
}

void servers_page_show(GtkWidget *parent, const char *id, const char *package, GtkWidget *summary_row, void (*changed)(gpointer data),
                       void (*restart)(gpointer data), gpointer data)
{
	struct servers_page *page = g_new0(struct servers_page, 1);
	page->s = servers_load(id, package);
	page->groups = g_ptr_array_new();
	page->changed = changed;
	page->restart = restart;
	page->changed_data = data;
	page->summary_row = summary_row;
	struct servers *s = page->s;

	page->dialog = adw_dialog_new();
	adw_dialog_set_title(page->dialog, "Servers");
	adw_dialog_set_content_width(page->dialog, 400);
	adw_dialog_set_content_height(page->dialog, 640);
	g_object_set_data_full(G_OBJECT(page->dialog), "page", page, (GDestroyNotify)page_free);
	GtkWidget *view = adw_toolbar_view_new();
	adw_toolbar_view_add_top_bar(ADW_TOOLBAR_VIEW(view), adw_header_bar_new());
	GtkWidget *prefs = adw_preferences_page_new();

	GtkWidget *top = adw_preferences_group_new();
	/* the app's own override beats the global one, as for any variable */
	char *filter = override_env(id, DOMAIN_FILTER_ENV);
	if (!filter)
		filter = override_env(NULL, DOMAIN_FILTER_ENV);
	adw_preferences_group_set_description(ADW_PREFERENCES_GROUP(top),
	                                      domain_filter_value_off(filter)
	                                          ? "The server log and filter are off: nothing is logged or blocked. Turn them on on the "
	                                            "Android apps page."
	                                          : "The servers this app looked up or connected to, first seen when. Only names and addresses "
	                                            "are kept, on this phone. A switch off blocks the server; changes apply when the app starts. "
	                                            "Best effort against tracker libraries, not a security boundary.");
	g_free(filter);
	page->list_row = adw_switch_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(page->list_row), "Block Known Trackers");
	char *list_subtitle = !s->list                                ? g_strdup("No tracker list in this app's engine")
	                      : domain_rules_list_off(s->rules_all) ? g_strdup("Off for all apps")
	                      : s->list_version                     ? g_strdup_printf("HaGeZi Multi Light, version %s", s->list_version)
	                                                            : g_strdup("HaGeZi Multi Light");
	adw_action_row_set_subtitle(ADW_ACTION_ROW(page->list_row), list_subtitle);
	g_free(list_subtitle);
	g_signal_connect(page->list_row, "notify::active", G_CALLBACK(list_toggled), page);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(top), page->list_row);
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), ADW_PREFERENCES_GROUP(top));

	GtkWidget *suggestions = suggestions_group(page);
	if (suggestions)
		adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), ADW_PREFERENCES_GROUP(suggestions));

	/* names grouped by base domain, newest first */
	GtkWidget *names = adw_preferences_group_new();
	adw_preferences_group_set_title(ADW_PREFERENCES_GROUP(names), "Servers");
	GtkWidget *ips = adw_preferences_group_new();
	adw_preferences_group_set_title(ADW_PREFERENCES_GROUP(ips), "Fixed Addresses");
	adw_preferences_group_set_description(ADW_PREFERENCES_GROUP(ips), "Connections without a looked-up name. Blocked only when you switch one off.");
	GHashTable *groups = g_hash_table_new_full(g_str_hash, g_str_equal, NULL, (GDestroyNotify)g_ptr_array_unref);
	GPtrArray *bases = g_ptr_array_new();
	for (guint i = 0; i < s->servers->len; i++) {
		struct server *server = g_ptr_array_index(s->servers, i);
		if (server->is_ip)
			continue;
		GPtrArray *members = g_hash_table_lookup(groups, server->base);
		if (!members) {
			members = g_ptr_array_new();
			g_hash_table_insert(groups, server->base, members);
			g_ptr_array_add(bases, server->base);
		}
		g_ptr_array_add(members, server);
	}
	int n_names = 0, n_ips = 0;
	for (guint i = 0; i < bases->len; i++) {
		const char *base = g_ptr_array_index(bases, i);
		GPtrArray *members = g_hash_table_lookup(groups, base);
		n_names++;
		if (members->len == 1 && !strcmp(((struct server *)g_ptr_array_index(members, 0))->name, base)) {
			adw_preferences_group_add(ADW_PREFERENCES_GROUP(names), server_row(page, g_ptr_array_index(members, 0)));
			continue;
		}
		GtkWidget *expander = adw_expander_row_new();
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(expander), base);
		adw_preferences_row_set_use_markup(ADW_PREFERENCES_ROW(expander), FALSE);
		GtkWidget *toggle = gtk_switch_new();
		gtk_widget_set_valign(toggle, GTK_ALIGN_CENTER);
		gtk_accessible_update_property(GTK_ACCESSIBLE(toggle), GTK_ACCESSIBLE_PROPERTY_LABEL, base, -1);
		g_object_set_data_full(G_OBJECT(toggle), "base", g_strdup(base), g_free);
		g_signal_connect(toggle, "notify::active", G_CALLBACK(group_toggled), page);
		adw_expander_row_add_suffix(ADW_EXPANDER_ROW(expander), toggle);
		GtkWidget *menu = block_all_menu(page, base);
		adw_expander_row_add_suffix(ADW_EXPANDER_ROW(expander), menu);
		g_object_set_data(G_OBJECT(expander), "menu", menu);
		g_object_set_data_full(G_OBJECT(expander), "servers", g_ptr_array_ref(members), (GDestroyNotify)g_ptr_array_unref);
		g_object_set_data_full(G_OBJECT(expander), "base", g_strdup(base), g_free);
		g_object_set_data(G_OBJECT(expander), "toggle", toggle);
		for (guint j = 0; j < members->len; j++)
			adw_expander_row_add_row(ADW_EXPANDER_ROW(expander), server_row(page, g_ptr_array_index(members, j)));
		g_ptr_array_add(page->groups, expander);
		adw_preferences_group_add(ADW_PREFERENCES_GROUP(names), expander);
	}
	for (guint i = 0; i < s->servers->len; i++) {
		struct server *server = g_ptr_array_index(s->servers, i);
		if (server->is_ip) {
			adw_preferences_group_add(ADW_PREFERENCES_GROUP(ips), server_row(page, server));
			n_ips++;
		}
	}
	g_ptr_array_unref(bases);
	g_hash_table_unref(groups);
	if (!n_names)
		adw_preferences_group_set_description(ADW_PREFERENCES_GROUP(names), "None yet: the servers appear here after the app used the network.");
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), ADW_PREFERENCES_GROUP(names));
	if (n_ips)
		adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), ADW_PREFERENCES_GROUP(ips));
	else
		g_object_unref(g_object_ref_sink(ips));

	GtkWidget *actions = adw_preferences_group_new();
	GtkWidget *share = adw_button_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(share), "_Copy Rules");
	adw_preferences_row_set_use_underline(ADW_PREFERENCES_ROW(share), TRUE);
	g_signal_connect(share, "activated", G_CALLBACK(share_clicked), page);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(actions), share);
	GtkWidget *paste = adw_button_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(paste), "_Paste Rules");
	adw_preferences_row_set_use_underline(ADW_PREFERENCES_ROW(paste), TRUE);
	g_signal_connect(paste, "activated", G_CALLBACK(paste_clicked), page);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(actions), paste);
	GtkWidget *allow_all = adw_button_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(allow_all), "App Not Working? _Allow All and Restart");
	adw_preferences_row_set_use_underline(ADW_PREFERENCES_ROW(allow_all), TRUE);
	gtk_widget_add_css_class(allow_all, "destructive-action");
	g_signal_connect(allow_all, "activated", G_CALLBACK(allow_all_clicked), page);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(actions), allow_all);
	adw_preferences_page_add(ADW_PREFERENCES_PAGE(prefs), ADW_PREFERENCES_GROUP(actions));

	page->toasts = ADW_TOAST_OVERLAY(adw_toast_overlay_new());
	adw_toast_overlay_set_child(page->toasts, prefs);
	adw_toolbar_view_set_content(ADW_TOOLBAR_VIEW(view), GTK_WIDGET(page->toasts));
	adw_dialog_set_child(page->dialog, view);
	refresh(page);
	store_visit(id); // "New" marks what came after this visit, next time
	adw_dialog_present(page->dialog, parent);
}

/* -------- rules for all apps (Android apps page) -------- */

struct all_apps {
	GtkWidget *group;
	GtkWidget *filter_row;
	GtkWidget *list_row;
	GtkWidget *entry_row;
	GPtrArray *rule_rows;
	AdwToastOverlay *toasts;
	gboolean updating;
};

static void all_toast(struct all_apps *all, const char *text)
{
	if (all->toasts)
		adw_toast_overlay_add_toast(all->toasts, adw_toast_new(text));
}

static void all_fill(struct all_apps *all);

static void all_save(struct all_apps *all, char *rules)
{
	if (domain_rules_valid(rules) && set_override_env(NULL, RULES_ALL, rules))
		all_toast(all, "Applies when the apps start");
	else
		all_toast(all, "Could not save the change");
	g_free(rules);
	all_fill(all);
}

static void all_remove_clicked(GtkButton *button, struct all_apps *all)
{
	char *rules = override_env(NULL, RULES_ALL);
	all_save(all, rules_set(rules, g_object_get_data(G_OBJECT(button), "name"), 0));
	g_free(rules);
}

static void all_entry_apply(AdwEntryRow *row, struct all_apps *all)
{
	char *text = g_strstrip(g_strdup(gtk_editable_get_text(GTK_EDITABLE(row))));
	char op = *text == '+' ? '+' : '-';
	const char *name = *text == '+' || *text == '-' ? text + 1 : text;
	char normalized[DOMAIN_MAX_NAME + 1];
	if (g_hostname_is_ip_address(name) || domain_normalize(name, normalized)) {
		char *rules = override_env(NULL, RULES_ALL);
		gtk_editable_set_text(GTK_EDITABLE(row), "");
		all_save(all, rules_set(rules, g_hostname_is_ip_address(name) ? name : normalized, op));
		g_free(rules);
	} else {
		all_toast(all, "Not a server name, e.g. sentry.io or +api.example.com");
	}
	g_free(text);
}

static void all_filter_toggled(AdwSwitchRow *row, GParamSpec *pspec, struct all_apps *all)
{
	if (all->updating)
		return;
	if (set_override_env(NULL, DOMAIN_FILTER_ENV, adw_switch_row_get_active(row) ? NULL : "off"))
		all_toast(all, "Applies when the apps start");
	else
		all_toast(all, "Could not save the change");
	all_fill(all);
}

static void all_list_toggled(AdwSwitchRow *row, GParamSpec *pspec, struct all_apps *all)
{
	if (all->updating)
		return;
	char *rules = override_env(NULL, RULES_ALL);
	all_save(all, rules_set(rules, "list", adw_switch_row_get_active(row) ? 0 : '!'));
	g_free(rules);
}

static void all_fill(struct all_apps *all)
{
	all->updating = TRUE;
	for (guint i = 0; i < all->rule_rows->len; i++)
		adw_preferences_group_remove(ADW_PREFERENCES_GROUP(all->group), g_ptr_array_index(all->rule_rows, i));
	g_ptr_array_set_size(all->rule_rows, 0);
	char *filter = override_env(NULL, DOMAIN_FILTER_ENV);
	gboolean on = !domain_filter_value_off(filter);
	g_free(filter);
	adw_switch_row_set_active(ADW_SWITCH_ROW(all->filter_row), on);
	char *rules = override_env(NULL, RULES_ALL);
	adw_switch_row_set_active(ADW_SWITCH_ROW(all->list_row), !domain_rules_list_off(rules));
	gtk_widget_set_sensitive(all->list_row, on);
	gtk_widget_set_sensitive(all->entry_row, on);
	char **entries = g_strsplit(rules ? rules : "", ",", -1);
	for (char **entry = entries; *entry; entry++) {
		char *e = g_strstrip(*entry);
		if (*e != '+' && *e != '-')
			continue;
		GtkWidget *row = adw_action_row_new();
		adw_preferences_row_set_title(ADW_PREFERENCES_ROW(row), e + 1);
		adw_preferences_row_set_use_markup(ADW_PREFERENCES_ROW(row), FALSE);
		adw_action_row_set_subtitle(ADW_ACTION_ROW(row), *e == '+' ? "Allowed for all apps" : "Blocked for all apps");
		GtkWidget *remove = gtk_button_new_from_icon_name("edit-delete-symbolic");
		gtk_widget_set_valign(remove, GTK_ALIGN_CENTER);
		gtk_widget_add_css_class(remove, "flat");
		gtk_widget_set_tooltip_text(remove, "Remove the rule");
		gtk_accessible_update_property(GTK_ACCESSIBLE(remove), GTK_ACCESSIBLE_PROPERTY_LABEL, "Remove the rule", -1);
		g_object_set_data_full(G_OBJECT(remove), "name", g_strdup(e + 1), g_free);
		g_signal_connect(remove, "clicked", G_CALLBACK(all_remove_clicked), all);
		adw_action_row_add_suffix(ADW_ACTION_ROW(row), remove);
		adw_preferences_group_add(ADW_PREFERENCES_GROUP(all->group), row);
		g_ptr_array_add(all->rule_rows, row);
	}
	g_strfreev(entries);
	g_free(rules);
	all->updating = FALSE;
}

static void all_free(struct all_apps *all)
{
	g_ptr_array_unref(all->rule_rows);
	g_free(all);
}

GtkWidget *servers_all_apps_group(void)
{
	struct all_apps *all = g_new0(struct all_apps, 1);
	all->rule_rows = g_ptr_array_new();
	all->group = adw_preferences_group_new();
	adw_preferences_group_set_title(ADW_PREFERENCES_GROUP(all->group), "Servers");
	adw_preferences_group_set_description(ADW_PREFERENCES_GROUP(all->group),
	                                      "Rules for all apps. Each app's own rules in its App info come first.");
	g_object_set_data_full(G_OBJECT(all->group), "all-apps", all, (GDestroyNotify)all_free);

	all->filter_row = adw_switch_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(all->filter_row), "Server Log and Filter");
	adw_action_row_set_subtitle(ADW_ACTION_ROW(all->filter_row), "Off: no log, nothing blocked");
	g_signal_connect(all->filter_row, "notify::active", G_CALLBACK(all_filter_toggled), all);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(all->group), all->filter_row);

	all->list_row = adw_switch_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(all->list_row), "Block Known Trackers");
	adw_action_row_set_subtitle(ADW_ACTION_ROW(all->list_row), "HaGeZi Multi Light, updated with ATL");
	g_signal_connect(all->list_row, "notify::active", G_CALLBACK(all_list_toggled), all);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(all->group), all->list_row);

	all->entry_row = adw_entry_row_new();
	adw_preferences_row_set_title(ADW_PREFERENCES_ROW(all->entry_row), "Block a Server (+name allows)");
	adw_entry_row_set_show_apply_button(ADW_ENTRY_ROW(all->entry_row), TRUE);
	g_signal_connect(all->entry_row, "apply", G_CALLBACK(all_entry_apply), all);
	adw_preferences_group_add(ADW_PREFERENCES_GROUP(all->group), all->entry_row);
	all_fill(all);
	return all->group;
}

void servers_all_apps_set_toasts(GtkWidget *group, AdwToastOverlay *toasts)
{
	struct all_apps *all = g_object_get_data(G_OBJECT(group), "all-apps");
	if (all)
		all->toasts = toasts;
}
