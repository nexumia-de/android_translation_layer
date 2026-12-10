#include <glib.h>
#include <string.h>

#include "host_locale.h"

/* Android has one locale list: the language of the apps' texts, and with its region the formats
 * (dates, numbers, currency, first day of the week) and the country many apps take as the user's
 * one (Doctolib: doctolib.de or doctolib.fr). A Linux session splits these: LC_MESSAGES (LANG)
 * for the language, LC_TIME and the other categories for the formats, the GNU LANGUAGE list for
 * fallback languages. ATL itself runs with LC_ALL=C.UTF-8 (as on Android, see main.c), so the
 * locale is read before that and handed to the VM as user.locale, the property Android's runtime
 * sets from persist.sys.locale. English texts with German formats become en-DE, as "English
 * (Germany)" on Android. ATL_APP_LANGUAGE and ATL_APP_REGION, set per app on its App info page,
 * take the place of the session's language and region. */

static gboolean all_chars(const char *s, size_t n, gboolean (*pred)(gchar))
{
	for (size_t i = 0; i < n; i++)
		if (!pred(s[i]))
			return FALSE;
	return TRUE;
}

static gboolean is_lower(gchar c)
{
	return g_ascii_islower(c);
}

static gboolean is_alpha(gchar c)
{
	return g_ascii_isalpha(c);
}

static gboolean is_digit(gchar c)
{
	return g_ascii_isdigit(c);
}

struct parsed_locale {
	char language[4];
	char script[5];
	char region[4];
};

static gboolean parse_locale(const char *name, struct parsed_locale *out)
{
	memset(out, 0, sizeof(*out));
	if (!name || !*name || !strcmp(name, "C") || !strcmp(name, "POSIX") || g_str_has_prefix(name, "C."))
		return FALSE;
	size_t lang_len = strcspn(name, "_.@");
	if (lang_len < 2 || lang_len > 3 || !all_chars(name, lang_len, is_lower))
		return FALSE;
	memcpy(out->language, name, lang_len);
	const char *rest = name + lang_len;
	if (*rest == '_') {
		rest++;
		size_t region_len = strcspn(rest, ".@");
		if (region_len == 2 && all_chars(rest, 2, is_alpha)) {
			out->region[0] = g_ascii_toupper(rest[0]);
			out->region[1] = g_ascii_toupper(rest[1]);
		} else if (region_len == 3 && all_chars(rest, 3, is_digit)) {
			memcpy(out->region, rest, 3);
		} else {
			return FALSE;
		}
		rest += region_len;
	}
	const char *modifier = strchr(rest, '@');
	if (modifier) {
		if (!strcmp(modifier + 1, "latin"))
			strcpy(out->script, "Latn");
		else if (!strcmp(modifier + 1, "cyrillic"))
			strcpy(out->script, "Cyrl");
	}
	return TRUE;
}

static char *make_tag(const struct parsed_locale *l, const char *region)
{
	GString *tag = g_string_new(l->language);
	if (l->script[0])
		g_string_append_printf(tag, "-%s", l->script);
	if (region && region[0])
		g_string_append_printf(tag, "-%s", region);
	return g_string_free(tag, FALSE);
}

char *host_locale_to_language_tag(const char *posix_name)
{
	struct parsed_locale l;
	if (!parse_locale(posix_name, &l))
		return NULL;
	return make_tag(&l, l.region);
}

/* the value POSIX gives a category: LC_ALL, then the category's variable, then LANG */
static const char *category_value(const char *(*get_env)(const char *), const char *category)
{
	const char *names[] = {"LC_ALL", category, "LANG"};
	for (int i = 0; i < 3; i++) {
		const char *value = get_env(names[i]);
		if (value && *value)
			return value;
	}
	return NULL;
}

/* ATL_APP_LANGUAGE: "de", "sr-Latn"; into language and script */
static gboolean parse_app_language(const char *value, struct parsed_locale *out)
{
	memset(out, 0, sizeof(*out));
	if (!value)
		return FALSE;
	size_t lang_len = strcspn(value, "-");
	if (lang_len < 2 || lang_len > 3 || !all_chars(value, lang_len, is_lower))
		return FALSE;
	memcpy(out->language, value, lang_len);
	if (value[lang_len] == '-') {
		const char *script = value + lang_len + 1;
		if (strlen(script) != 4 || !all_chars(script, 4, is_alpha))
			return FALSE;
		out->script[0] = g_ascii_toupper(script[0]);
		for (int i = 1; i < 4; i++)
			out->script[i] = g_ascii_tolower(script[i]);
	}
	return TRUE;
}

/* ATL_APP_REGION: "DE", "419" */
static gboolean valid_app_region(const char *value)
{
	if (!value)
		return FALSE;
	size_t len = strlen(value);
	return (len == 2 && all_chars(value, 2, is_alpha)) || (len == 3 && all_chars(value, 3, is_digit));
}

char *host_locale_language_tags(const char *(*get_env)(const char *name))
{
	/* the app's own language and region from its App info page (a Flatpak override of the app,
	 * like Android's per-app language); each replaces the session's one */
	struct parsed_locale app_language;
	gboolean have_app_language = parse_app_language(get_env("ATL_APP_LANGUAGE"), &app_language);
	const char *app_region = get_env("ATL_APP_REGION");
	char app_region_upper[4] = {0};
	if (valid_app_region(app_region))
		for (int i = 0; app_region[i]; i++)
			app_region_upper[i] = g_ascii_toupper(app_region[i]);

	struct parsed_locale messages, formats;
	gboolean have_messages = parse_locale(category_value(get_env, "LC_MESSAGES"), &messages);
	gboolean have_formats = parse_locale(category_value(get_env, "LC_TIME"), &formats);
	const char *region = have_formats && formats.region[0] ? formats.region : have_messages ? messages.region : "";
	if (app_region_upper[0])
		region = app_region_upper;
	if (have_app_language)
		return make_tag(&app_language, region);
	if (!have_messages) {
		/* C or nothing: libcore's default, en-US, unless the app has a region of its own */
		if (!app_region_upper[0])
			return NULL;
		struct parsed_locale english = {.language = "en"};
		return make_tag(&english, region);
	}

	GPtrArray *tags = g_ptr_array_new_with_free_func(g_free);
	/* GNU gettext: LANGUAGE, a list like "de:en", comes before LC_MESSAGES unless that is C */
	const char *language_list = get_env("LANGUAGE");
	char **languages = g_strsplit(language_list ? language_list : "", ":", -1);
	for (char **entry = languages; *entry; entry++) {
		struct parsed_locale l;
		if (!parse_locale(*entry, &l))
			continue;
		/* the first language gets the formats' region, like the LC_MESSAGES one below */
		char *tag = make_tag(&l, tags->len == 0 && region[0] ? region : l.region);
		if (!g_ptr_array_find_with_equal_func(tags, tag, g_str_equal, NULL))
			g_ptr_array_add(tags, tag);
		else
			g_free(tag);
	}
	g_strfreev(languages);
	if (tags->len == 0)
		g_ptr_array_add(tags, make_tag(&messages, region));

	g_ptr_array_add(tags, NULL);
	char *joined = g_strjoinv(",", (char **)tags->pdata);
	g_ptr_array_free(tags, TRUE);
	return joined;
}
