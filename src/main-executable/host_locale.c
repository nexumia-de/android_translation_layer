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
 * (Germany)" on Android. */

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

char *host_locale_language_tags(const char *(*get_env)(const char *name))
{
	struct parsed_locale messages, formats;
	if (!parse_locale(category_value(get_env, "LC_MESSAGES"), &messages))
		return NULL; // C or nothing: libcore's default, en-US
	gboolean have_formats = parse_locale(category_value(get_env, "LC_TIME"), &formats);
	const char *region = have_formats && formats.region[0] ? formats.region : messages.region;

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
