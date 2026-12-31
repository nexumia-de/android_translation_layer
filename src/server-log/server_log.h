/* The per-app server log (docs/server-log.md, #254): what the app's process (server_log_hooks.c) and
 * App info on the host (servers_page.c) share. Plain C without GLib. */

#ifndef SERVER_LOG_H
#define SERVER_LOG_H

#include <stdbool.h>

/* "off" turns the log off */
#define SERVER_LOG_ENV "ATL_SERVER_LOG"

#define SERVER_NAME_MAX 253

/* lower case without a trailing dot into name (SERVER_NAME_MAX + 1 bytes); false for IP addresses and
 * for names that are not on the internet (no dot, .local, .localhost) */
bool server_name_normalize(const char *node, char *name);

/* "off", "0", "no" or "false" */
bool server_log_value_off(const char *value);

#endif
