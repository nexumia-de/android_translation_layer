#include <glib.h>
#include <string.h>

#include "../../src/main-executable/host_locale.h"

/* host locale variables -> the app's locales (src/main-executable/host_locale.c) */

static const char *const *vars;

static const char *get_var(const char *name)
{
	for (int i = 0; vars[i]; i += 2)
		if (!strcmp(vars[i], name))
			return vars[i + 1];
	return NULL;
}

static void check(const char *const *env, const char *expected)
{
	vars = env;
	char *tags = host_locale_language_tags(get_var);
	g_assert_cmpstr(tags, ==, expected);
	g_free(tags);
}

static void test_tag(void)
{
	struct {
		const char *posix, *tag;
	} cases[] = {
		{"de_DE.UTF-8", "de-DE"},
		{"de_DE", "de-DE"},
		{"en_US.utf8", "en-US"},
		{"pt_BR.UTF-8", "pt-BR"},
		{"sr_RS@latin", "sr-Latn-RS"},
		{"es_419.UTF-8", "es-419"},
		{"de", "de"},
		{"fil_PH.UTF-8", "fil-PH"},
		{"C", NULL},
		{"C.UTF-8", NULL},
		{"POSIX", NULL},
		{"", NULL},
		{"English_United States.1252", NULL},
	};
	for (size_t i = 0; i < G_N_ELEMENTS(cases); i++) {
		char *tag = host_locale_to_language_tag(cases[i].posix);
		g_assert_cmpstr(tag, ==, cases[i].tag);
		g_free(tag);
	}
}

static void test_tags(void)
{
	/* German session */
	check((const char *[]){"LANG", "de_DE.UTF-8", NULL}, "de-DE");
	/* English texts with German formats (GNOME: language English, formats Germany) */
	check((const char *[]){"LANG", "en_US.UTF-8", "LC_TIME", "de_DE.UTF-8", "LC_NUMERIC", "de_DE.UTF-8", NULL}, "en-DE");
	/* LC_ALL wins over everything */
	check((const char *[]){"LC_ALL", "fr_FR.UTF-8", "LANG", "en_US.UTF-8", "LC_TIME", "de_DE.UTF-8", NULL}, "fr-FR");
	/* LC_MESSAGES gives the language */
	check((const char *[]){"LANG", "en_GB.UTF-8", "LC_MESSAGES", "de_AT.UTF-8", NULL}, "de-GB");
	/* the GNU LANGUAGE list, its first entry with the formats' region */
	check((const char *[]){"LANG", "de_DE.UTF-8", "LANGUAGE", "de:en_GB:en", NULL}, "de-DE,en-GB,en");
	/* LANGUAGE is ignored when the messages locale is C, as gettext does */
	check((const char *[]){"LANG", "C.UTF-8", "LANGUAGE", "de", NULL}, NULL);
	/* nothing set */
	check((const char *[]){NULL}, NULL);
	/* a language without a region */
	check((const char *[]){"LANG", "eo.UTF-8", NULL}, "eo");
}

/* the app's own language and region (its App info page) */
static void test_app_override(void)
{
	/* language only: the session's region stays */
	check((const char *[]){"LANG", "de_DE.UTF-8", "ATL_APP_LANGUAGE", "en", NULL}, "en-DE");
	/* the language replaces the whole LANGUAGE list */
	check((const char *[]){"LANG", "de_DE.UTF-8", "LANGUAGE", "de:en", "ATL_APP_LANGUAGE", "fr", NULL}, "fr-DE");
	/* region only: the session's language list stays, its first entry gets the region */
	check((const char *[]){"LANG", "de_DE.UTF-8", "LANGUAGE", "de:en", "ATL_APP_REGION", "AT", NULL}, "de-AT,en");
	check((const char *[]){"LANG", "en_US.UTF-8", "LC_TIME", "de_DE.UTF-8", "ATL_APP_REGION", "gb", NULL}, "en-GB");
	/* both */
	check((const char *[]){"LANG", "de_DE.UTF-8", "ATL_APP_LANGUAGE", "pt", "ATL_APP_REGION", "BR", NULL}, "pt-BR");
	/* with a script */
	check((const char *[]){"LANG", "de_DE.UTF-8", "ATL_APP_LANGUAGE", "sr-latn", "ATL_APP_REGION", "RS", NULL}, "sr-Latn-RS");
	/* a session without a locale (C) */
	check((const char *[]){"LANG", "C.UTF-8", "ATL_APP_LANGUAGE", "de", NULL}, "de");
	check((const char *[]){"LANG", "C.UTF-8", "ATL_APP_REGION", "DE", NULL}, "en-DE");
	/* invalid values are ignored */
	check((const char *[]){"LANG", "de_DE.UTF-8", "ATL_APP_LANGUAGE", "German", "ATL_APP_REGION", "Germany", NULL}, "de-DE");
	check((const char *[]){"LANG", "de_DE.UTF-8", "ATL_APP_LANGUAGE", "", "ATL_APP_REGION", "", NULL}, "de-DE");
}

int main(int argc, char **argv)
{
	g_test_init(&argc, &argv, NULL);
	g_test_add_func("/host-locale/tag", test_tag);
	g_test_add_func("/host-locale/tags", test_tags);
	g_test_add_func("/host-locale/app-override", test_app_override);
	return g_test_run();
}
