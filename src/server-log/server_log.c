/* See server_log.h and docs/server-log.md */

#include <arpa/inet.h>
#include <ctype.h>
#include <string.h>
#include <strings.h>

#include "server_log.h"

static bool is_ip(const char *text)
{
	unsigned char address[16];
	return inet_pton(AF_INET, text, address) == 1 || inet_pton(AF_INET6, text, address) == 1;
}

static bool has_suffix(const char *name, size_t len, const char *suffix)
{
	size_t suffix_len = strlen(suffix);
	return len >= suffix_len && !memcmp(name + len - suffix_len, suffix, suffix_len);
}

bool server_name_normalize(const char *node, char *name)
{
	if (!node)
		return false;
	size_t len = strlen(node);
	if (len && node[len - 1] == '.')
		len--;
	if (!len || len > SERVER_NAME_MAX)
		return false;
	for (size_t i = 0; i < len; i++) {
		unsigned char c = node[i];
		if (c <= ' ' || c >= 0x7f || c == '/' || c == ',')
			return false;
		name[i] = tolower(c);
	}
	name[len] = '\0';
	if (is_ip(name))
		return false;
	return strchr(name, '.') && name[0] != '.' && name[len - 1] != '.' && !has_suffix(name, len, ".localhost") &&
	       !has_suffix(name, len, ".local");
}

bool server_log_value_off(const char *value)
{
	return value && (!strcasecmp(value, "off") || !strcmp(value, "0") || !strcasecmp(value, "no") || !strcasecmp(value, "false"));
}
