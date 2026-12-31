/* Domain filter core (docs/domain-filter.md, #254): the engine's block list and the owner's rules.
 * Plain C without GLib, shared by the main executable (lookups and connections of the app), the
 * WebKit web process extension (WebView requests), App info on the host and the unit test. */

#ifndef DOMAIN_FILTER_H
#define DOMAIN_FILTER_H

#include <stdbool.h>
#include <stddef.h>

/* the engine's block list, one name per line, sorted bytewise; a name also blocks its subdomains */
#define DOMAIN_FILTER_LIST "blocked-domains"
/* the owner's rules for this app and for all apps (Flatpak user overrides, which the app cannot change):
 * comma-separated "-name" block, "+name" allow, "!list" turns the block list off; names may be IPs */
#define DOMAIN_FILTER_RULES_ENV     "ATL_DOMAIN_RULES"
#define DOMAIN_FILTER_RULES_ALL_ENV "ATL_DOMAIN_RULES_ALL"
/* "off" turns filter and log off */
#define DOMAIN_FILTER_ENV "ATL_DOMAIN_FILTER"

#define DOMAIN_MAX_NAME 253

enum domain_verdict {
	DOMAIN_ALLOWED,              // no rule, not on the list
	DOMAIN_ALLOWED_BY_RULE,      // "+name" for this app
	DOMAIN_ALLOWED_BY_RULE_ALL,  // "+name" for all apps
	DOMAIN_BLOCKED_BY_LIST,      // on the block list
	DOMAIN_BLOCKED_BY_RULE,      // "-name" for this app
	DOMAIN_BLOCKED_BY_RULE_ALL,  // "-name" for all apps
};

static inline bool domain_verdict_blocked(enum domain_verdict verdict)
{
	return verdict == DOMAIN_BLOCKED_BY_LIST || verdict == DOMAIN_BLOCKED_BY_RULE || verdict == DOMAIN_BLOCKED_BY_RULE_ALL;
}

struct domain_list; // a block list file mapped into memory

struct domain_list *domain_list_open(const char *path);
void domain_list_close(struct domain_list *list);
/* name or one of its parent domains is on the list */
bool domain_list_contains(const struct domain_list *list, const char *name);

/* '+' or '-' of the rule for the longest of name and its parent domains, 0 if none; an IP address
 * matches only itself, however it is written (IPv4-mapped IPv6 is the IPv4 address) */
char domain_rules_match(const char *rules, const char *name);
/* rules contain "!list" */
bool domain_rules_list_off(const char *rules);
/* rules (may be NULL) without the entries about exactly name, then with op name appended unless op is
 * 0: '+' allow, '-' block; '!' with name "list" is "!list", which op 0 with "list" removes. A
 * trailing dot of a name counts for nothing. Spaces and empty entries are dropped.
 * Returns a new string (free()), NULL without memory. */
char *domain_rules_set(const char *rules, const char *name, char op);
/* "App not working?": "!list" and the '+' entries of rules; the '-' entries go. Returns a new string
 * (free()), NULL without memory. */
char *domain_rules_allow_all(const char *rules);
/* every entry of rules is "+name", "-name" (a host name or IP) or "!list" */
bool domain_rules_valid(const char *rules);

/* name must be normalized (domain_normalize); rules and list may be NULL. This app's rules beat the
 * rules for all apps, which beat the list. */
enum domain_verdict domain_filter_check(const struct domain_list *list, const char *rules, const char *rules_all, const char *name);
/* an IP address in text form; IPs are blocked only by a rule naming them */
enum domain_verdict domain_filter_check_ip(const char *rules, const char *rules_all, const char *ip);

/* lower case without a trailing dot into name (DOMAIN_MAX_NAME + 1 bytes); false for IP addresses and
 * for names that are not on the internet (no dot, .local, .localhost) */
bool domain_normalize(const char *node, char *name);

/* "off", "0", "no" or "false" */
bool domain_filter_value_off(const char *value);

#endif
