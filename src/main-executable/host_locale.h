#ifndef HOST_LOCALE_H
#define HOST_LOCALE_H

/* "de_DE.UTF-8", "sr_RS@latin" -> "de-DE", "sr-Latn-RS"; NULL for C, POSIX and names that are
 * no locale. Free with g_free. */
char *host_locale_to_language_tag(const char *posix_name);

/* The app's locales from the host's locale variables, as BCP 47 tags separated by commas, the
 * first one the default (Android's Locale.getDefault()); NULL when the host has none (C). get_env
 * reads a variable (getenv; a parameter for the tests). Free with g_free. */
char *host_locale_language_tags(const char *(*get_env)(const char *name));

#endif
