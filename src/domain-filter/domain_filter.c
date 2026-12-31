/* Domain filter core, see domain_filter.h and docs/domain-filter.md */

#define _GNU_SOURCE
#include <arpa/inet.h>
#include <ctype.h>
#include <fcntl.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#include "domain_filter.h"

/* -------- the block list: one name per line, sorted bytewise (LC_ALL=C sort) -------- */

struct domain_list {
	const char *data;
	size_t size;
};

struct domain_list *domain_list_open(const char *path)
{
	if (!path)
		return NULL;
	int fd = open(path, O_RDONLY | O_CLOEXEC);
	if (fd < 0)
		return NULL;
	struct stat st;
	struct domain_list *list = NULL;
	if (!fstat(fd, &st) && st.st_size > 0) {
		void *data = mmap(NULL, st.st_size, PROT_READ, MAP_PRIVATE, fd, 0);
		if (data != MAP_FAILED) {
			list = malloc(sizeof(*list));
			if (list) {
				list->data = data;
				list->size = st.st_size;
			} else {
				munmap(data, st.st_size);
			}
		}
	}
	close(fd);
	return list;
}

void domain_list_close(struct domain_list *list)
{
	if (!list)
		return;
	munmap((void *)list->data, list->size);
	free(list);
}

static int compare_line(const char *line, size_t line_len, const char *key, size_t key_len)
{
	int c = memcmp(line, key, line_len < key_len ? line_len : key_len);
	if (c)
		return c;
	return (line_len > key_len) - (line_len < key_len);
}

/* binary search over the lines of the mapped file */
static bool list_has(const struct domain_list *list, const char *key, size_t key_len)
{
	size_t low = 0, high = list->size; // low is always the start of a line
	while (low < high) {
		size_t start = low + (high - low) / 2;
		while (start > low && list->data[start - 1] != '\n')
			start--;
		const char *newline = memchr(list->data + start, '\n', list->size - start);
		size_t end = newline ? (size_t)(newline - list->data) : list->size;
		size_t line_end = end;
		if (line_end > start && list->data[line_end - 1] == '\r')
			line_end--;
		int c = compare_line(list->data + start, line_end - start, key, key_len);
		if (!c)
			return true;
		if (c < 0)
			low = end + 1;
		else
			high = start;
	}
	return false;
}

static const char *parent(const char *name)
{
	const char *dot = strchr(name, '.');
	return dot ? dot + 1 : NULL;
}

bool domain_list_contains(const struct domain_list *list, const char *name)
{
	if (!list || !name)
		return false;
	for (const char *suffix = name; suffix && *suffix; suffix = parent(suffix))
		if (list_has(list, suffix, strlen(suffix)))
			return true;
	return false;
}

/* -------- the owner's rules -------- */

/* calls found for every entry of rules without surrounding spaces; stops when it returns true */
static bool each_rule(const char *rules, bool (*found)(const char *entry, size_t len, void *data), void *data)
{
	for (const char *p = rules; p && *p;) {
		const char *comma = strchr(p, ',');
		const char *end = comma ? comma : p + strlen(p);
		const char *start = p;
		while (start < end && isspace((unsigned char)*start))
			start++;
		while (end > start && isspace((unsigned char)end[-1]))
			end--;
		if (end > start && found(start, end - start, data))
			return true;
		p = comma ? comma + 1 : NULL;
	}
	return false;
}

/* a rule or name may be written with the root's trailing dot ("-example.com."): the same name */
static size_t without_dot(const char *name, size_t len)
{
	return len && name[len - 1] == '.' ? len - 1 : len;
}

/* an address in one form, whichever way it is written: inet_ntop's, IPv4-mapped IPv6 as IPv4 */
static bool ip_canonical(const char *text, size_t len, char *canonical)
{
	char copy[INET6_ADDRSTRLEN];
	len = without_dot(text, len);
	if (!len || len >= sizeof(copy))
		return false;
	memcpy(copy, text, len);
	copy[len] = '\0';
	unsigned char address[16];
	if (inet_pton(AF_INET, copy, address) == 1)
		return inet_ntop(AF_INET, address, canonical, INET6_ADDRSTRLEN);
	if (inet_pton(AF_INET6, copy, address) != 1)
		return false;
	if (!memcmp(address, "\0\0\0\0\0\0\0\0\0\0\xff\xff", 12))
		return inet_ntop(AF_INET, address + 12, canonical, INET6_ADDRSTRLEN);
	return inet_ntop(AF_INET6, address, canonical, INET6_ADDRSTRLEN);
}

/* a rule's name (len bytes) means name (name_len bytes, without a trailing dot) */
static bool same_server(const char *rule, size_t len, const char *name, size_t name_len)
{
	if (without_dot(rule, len) == name_len && !strncasecmp(rule, name, name_len))
		return true;
	char a[INET6_ADDRSTRLEN], b[INET6_ADDRSTRLEN];
	return ip_canonical(rule, len, a) && ip_canonical(name, name_len, b) && !strcmp(a, b);
}

struct exact {
	const char *name;
	size_t len;
	char answer;
};

static bool exact_rule(const char *entry, size_t len, void *data)
{
	struct exact *e = data;
	if ((*entry == '+' || *entry == '-') && same_server(entry + 1, len - 1, e->name, e->len))
		e->answer = *entry; // the last one counts
	return false;
}

static char rule_for(const char *rules, const char *name, size_t len)
{
	struct exact e = {name, len, 0};
	each_rule(rules, exact_rule, &e);
	return e.answer;
}

static bool is_ip(const char *text)
{
	unsigned char address[16];
	return inet_pton(AF_INET, text, address) == 1 || inet_pton(AF_INET6, text, address) == 1;
}

char domain_rules_match(const char *rules, const char *name)
{
	if (!rules || !*rules || !name)
		return 0;
	if (is_ip(name))
		return rule_for(rules, name, strlen(name));
	for (const char *suffix = name; suffix && *suffix; suffix = parent(suffix)) {
		char answer = rule_for(rules, suffix, strlen(suffix));
		if (answer)
			return answer;
	}
	return 0;
}

static bool list_off_rule(const char *entry, size_t len, void *data)
{
	return len == 5 && !memcmp(entry, "!list", 5);
}

bool domain_rules_list_off(const char *rules)
{
	return each_rule(rules, list_off_rule, NULL);
}

struct rebuild {
	const char *name;
	size_t len;
	char *out;
	size_t used;
};

static bool keep_rule(const char *entry, size_t len, void *data)
{
	struct rebuild *r = data;
	/* "!list" is the only '!' entry, and "list" is no server name */
	bool same = (*entry == '+' || *entry == '-' || *entry == '!') && same_server(entry + 1, len - 1, r->name, r->len);
	if (!same) {
		if (r->used)
			r->out[r->used++] = ',';
		memcpy(r->out + r->used, entry, len);
		r->used += len;
	}
	return false;
}

char *domain_rules_set(const char *rules, const char *name, char op)
{
	size_t name_len = without_dot(name, strlen(name));
	struct rebuild r = {name, name_len, malloc((rules ? strlen(rules) : 0) + name_len + 3), 0};
	if (!r.out)
		return NULL;
	each_rule(rules, keep_rule, &r);
	if (op) {
		if (r.used)
			r.out[r.used++] = ',';
		r.out[r.used++] = op;
		memcpy(r.out + r.used, name, name_len);
		r.used += name_len;
	}
	r.out[r.used] = '\0';
	return r.out;
}

static bool keep_allow_rule(const char *entry, size_t len, void *data)
{
	struct rebuild *r = data;
	if (*entry == '+') {
		r->out[r->used++] = ',';
		memcpy(r->out + r->used, entry, len);
		r->used += len;
	}
	return false;
}

char *domain_rules_allow_all(const char *rules)
{
	struct rebuild r = {.out = malloc((rules ? strlen(rules) : 0) + sizeof("!list") + 1)};
	if (!r.out)
		return NULL;
	r.used = strlen("!list");
	memcpy(r.out, "!list", r.used);
	each_rule(rules, keep_allow_rule, &r);
	r.out[r.used] = '\0';
	return r.out;
}

static bool invalid_rule(const char *entry, size_t len, void *data)
{
	if (len == 5 && !memcmp(entry, "!list", 5))
		return false;
	if ((*entry != '+' && *entry != '-') || len < 2 || len - 1 > DOMAIN_MAX_NAME)
		return true;
	char text[DOMAIN_MAX_NAME + 1], name[DOMAIN_MAX_NAME + 1];
	memcpy(text, entry + 1, len - 1);
	text[len - 1] = '\0';
	return !is_ip(text) && !domain_normalize(text, name);
}

bool domain_rules_valid(const char *rules)
{
	return !each_rule(rules, invalid_rule, NULL);
}

enum domain_verdict domain_filter_check(const struct domain_list *list, const char *rules, const char *rules_all, const char *name)
{
	switch (domain_rules_match(rules, name)) {
		case '-':
			return DOMAIN_BLOCKED_BY_RULE;
		case '+':
			return DOMAIN_ALLOWED_BY_RULE;
	}
	switch (domain_rules_match(rules_all, name)) {
		case '-':
			return DOMAIN_BLOCKED_BY_RULE_ALL;
		case '+':
			return DOMAIN_ALLOWED_BY_RULE_ALL;
	}
	if (!domain_rules_list_off(rules) && !domain_rules_list_off(rules_all) && domain_list_contains(list, name))
		return DOMAIN_BLOCKED_BY_LIST;
	return DOMAIN_ALLOWED;
}

enum domain_verdict domain_filter_check_ip(const char *rules, const char *rules_all, const char *ip)
{
	char answer = rules ? rule_for(rules, ip, strlen(ip)) : 0;
	if (answer)
		return answer == '-' ? DOMAIN_BLOCKED_BY_RULE : DOMAIN_ALLOWED_BY_RULE;
	answer = rules_all ? rule_for(rules_all, ip, strlen(ip)) : 0;
	if (answer)
		return answer == '-' ? DOMAIN_BLOCKED_BY_RULE_ALL : DOMAIN_ALLOWED_BY_RULE_ALL;
	return DOMAIN_ALLOWED;
}

static bool has_suffix(const char *name, size_t len, const char *suffix)
{
	size_t suffix_len = strlen(suffix);
	return len >= suffix_len && !memcmp(name + len - suffix_len, suffix, suffix_len);
}

bool domain_normalize(const char *node, char *name)
{
	if (!node)
		return false;
	size_t len = strlen(node);
	if (len && node[len - 1] == '.')
		len--;
	if (!len || len > DOMAIN_MAX_NAME)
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
	return strchr(name, '.') && name[0] != '.' && name[len - 1] != '.' && !has_suffix(name, len, ".localhost") && !has_suffix(name, len, ".local");
}

bool domain_filter_value_off(const char *value)
{
	return value && (!strcasecmp(value, "off") || !strcmp(value, "0") || !strcasecmp(value, "no") || !strcasecmp(value, "false"));
}
