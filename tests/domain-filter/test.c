/* Unit test of the domain filter (docs/domain-filter.md): the core (block list, rules, order) in this
 * process, the hooks of src/main-executable/domain_hooks.c (linked into this executable, so they
 * replace libc's getaddrinfo, gethostbyname2 and connect here like in the main executable) in child
 * processes, each with its own environment, since the hooks read it once. No network needed: real
 * lookups are made to fail at once with an unknown address family. */

#define _GNU_SOURCE
#include <arpa/inet.h>
#include <errno.h>
#include <fcntl.h>
#include <netdb.h>
#include <netinet/in.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>

#include <glib.h>

#include "../../src/domain-filter/domain_filter.h"
#include "../../src/main-executable/domain_hooks.h"

static int failures;

#define CHECK(cond)                                                              \
	do {                                                                     \
		if (!(cond)) {                                                   \
			fprintf(stderr, "%s:%d: FAILED: %s\n", __FILE__, __LINE__, #cond); \
			failures++;                                              \
		}                                                                \
	} while (0)

static char *list_path;

static void test_normalize(void)
{
	char name[DOMAIN_MAX_NAME + 1];
	CHECK(domain_normalize("WWW.Example.COM.", name) && !strcmp(name, "www.example.com"));
	CHECK(!domain_normalize("192.0.2.1", name));
	CHECK(!domain_normalize("2001:db8::1", name));
	CHECK(!domain_normalize("localhost", name));
	CHECK(!domain_normalize("printer.local", name));
	CHECK(!domain_normalize("a.localhost", name));
	CHECK(!domain_normalize("", name));
	CHECK(!domain_normalize("bad name.com", name));
	CHECK(!domain_normalize(NULL, name));
	char long_name[300];
	memset(long_name, 'a', sizeof(long_name) - 5);
	strcpy(long_name + sizeof(long_name) - 5, ".com");
	CHECK(!domain_normalize(long_name, name));
}

static void test_list(void)
{
	struct domain_list *list = domain_list_open(list_path);
	CHECK(list);
	CHECK(domain_list_contains(list, "tracker.test"));
	CHECK(domain_list_contains(list, "a.b.tracker.test")); // subdomains
	CHECK(domain_list_contains(list, "ads.example.org"));
	CHECK(domain_list_contains(list, "analytics.example.org"));
	CHECK(domain_list_contains(list, "app-measurement.com")); // first and last lines and between
	CHECK(!domain_list_contains(list, "example.org"));         // not the parent
	CHECK(!domain_list_contains(list, "notads.example.org"));
	CHECK(!domain_list_contains(list, "test"));
	CHECK(!domain_list_contains(list, "zzz.test"));
	CHECK(!domain_list_contains(list, "aaa.org"));
	CHECK(!domain_list_contains(NULL, "tracker.test"));
	domain_list_close(list);
	CHECK(!domain_list_open("/nonexistent/blocked-domains"));
}

static void test_rules(void)
{
	CHECK(domain_rules_match("-sentry.io,+o1.ingest.sentry.io", "o1.ingest.sentry.io") == '+');
	CHECK(domain_rules_match("-sentry.io,+o1.ingest.sentry.io", "x.o1.ingest.sentry.io") == '+');
	CHECK(domain_rules_match("+o1.ingest.sentry.io,-sentry.io", "o2.ingest.sentry.io") == '-');
	CHECK(domain_rules_match("-sentry.io", "notsentry.io") == 0);
	CHECK(domain_rules_match(" -Sentry.IO , +api.dhl.de ", "sentry.io") == '-');
	CHECK(domain_rules_match("-a.test,+a.test", "a.test") == '+'); // the last one counts
	CHECK(domain_rules_match("-192.0.2.1", "192.0.2.1") == '-');
	CHECK(domain_rules_match("-192.0.2.1", "192.0.2.10") == 0);
	CHECK(domain_rules_match("", "a.test") == 0);
	CHECK(domain_rules_match(NULL, "a.test") == 0);
	CHECK(domain_rules_match(",,-a.test,", "a.test") == '-');
	CHECK(domain_rules_list_off("-a.test, !list"));
	CHECK(!domain_rules_list_off("-a.test,+list.test"));
	CHECK(!domain_rules_list_off(NULL));

	/* addresses are compared as addresses */
	const char *written[] = {"-2001:db8:0:0::1", "-2001:0db8::1", "-2001:DB8::1", "-2001:db8::1."};
	for (size_t i = 0; i < G_N_ELEMENTS(written); i++)
		CHECK(domain_filter_check_ip(written[i], NULL, "2001:db8::1") == DOMAIN_BLOCKED_BY_RULE);
	CHECK(domain_filter_check_ip("-::ffff:192.0.2.1", NULL, "192.0.2.1") == DOMAIN_BLOCKED_BY_RULE);
	CHECK(domain_filter_check_ip(NULL, "-192.0.2.1", "::ffff:192.0.2.1") == DOMAIN_BLOCKED_BY_RULE_ALL);
	CHECK(domain_filter_check_ip("-192.0.2.1", NULL, "::ffff:c000:201") == DOMAIN_BLOCKED_BY_RULE);
	CHECK(domain_filter_check_ip("-2001:db8::1", NULL, "2001:db8::2") == DOMAIN_ALLOWED);
	CHECK(domain_rules_match("-::ffff:192.0.2.1", "192.0.2.1") == '-');
	char *same = domain_rules_set("-2001:0db8::1,-::ffff:192.0.2.1", "2001:db8::1", 0);
	CHECK(same && !strcmp(same, "-::ffff:192.0.2.1"));
	free(same);

	char *set = domain_rules_set("-a.test, +b.test,-A.TEST,!list", "a.test", '+');
	CHECK(set && !strcmp(set, "+b.test,!list,+a.test"));
	free(set);
	set = domain_rules_set("-a.test,+b.test", "a.test", 0);
	CHECK(set && !strcmp(set, "+b.test"));
	free(set);
	set = domain_rules_set(NULL, "list", '!');
	CHECK(set && !strcmp(set, "!list"));
	free(set);
	set = domain_rules_set("-a.test,!list", "list", 0); // the tracker list on again
	CHECK(set && !strcmp(set, "-a.test"));
	CHECK(!domain_rules_list_off(set));
	free(set);
	set = domain_rules_set("!list", "list", 0);
	CHECK(set && !*set);
	free(set);
	set = domain_rules_set("!list,-a.test", "list", '!'); // off twice: one entry
	CHECK(set && !strcmp(set, "-a.test,!list"));
	free(set);
	/* a trailing dot is the same name */
	CHECK(domain_rules_match("-example.com.", "example.com") == '-');
	CHECK(domain_rules_match("-example.com.", "www.example.com") == '-');
	CHECK(domain_rules_match("-192.0.2.1.", "192.0.2.1") == '-');
	CHECK(domain_rules_match("-example.com..", "example.com") == 0);
	CHECK(domain_rules_valid("-example.com."));
	CHECK(!domain_rules_valid("-example.com.."));
	set = domain_rules_set("-example.com.,+b.test", "example.com", 0);
	CHECK(set && !strcmp(set, "+b.test"));
	free(set);
	set = domain_rules_set("-example.com", "example.com.", '+');
	CHECK(set && !strcmp(set, "+example.com"));
	free(set);
	set = domain_rules_set("", "192.0.2.1", '-');
	CHECK(set && !strcmp(set, "-192.0.2.1"));
	free(set);
	set = domain_rules_allow_all("-a.test, +b.test,!list,-192.0.2.1,+c.test");
	CHECK(set && !strcmp(set, "!list,+b.test,+c.test"));
	free(set);
	set = domain_rules_allow_all(NULL);
	CHECK(set && !strcmp(set, "!list"));
	free(set);
	CHECK(domain_rules_valid("-sentry.io, +api.dhl.de,!list,-192.0.2.1,-2001:db8::1"));
	CHECK(domain_rules_valid(""));
	CHECK(!domain_rules_valid("sentry.io"));
	CHECK(!domain_rules_valid("-localhost"));
	CHECK(!domain_rules_valid("-a b.test"));
	CHECK(!domain_rules_valid("!other"));

	struct domain_list *list = domain_list_open(list_path);
	CHECK(domain_filter_check(list, NULL, NULL, "tracker.test") == DOMAIN_BLOCKED_BY_LIST);
	CHECK(domain_filter_check(list, NULL, NULL, "example.org") == DOMAIN_ALLOWED);
	CHECK(domain_filter_check(list, "+tracker.test", NULL, "tracker.test") == DOMAIN_ALLOWED_BY_RULE);
	CHECK(domain_filter_check(list, NULL, "+tracker.test", "x.tracker.test") == DOMAIN_ALLOWED_BY_RULE_ALL);
	CHECK(domain_filter_check(list, "!list", NULL, "tracker.test") == DOMAIN_ALLOWED);
	CHECK(domain_filter_check(list, NULL, "!list", "tracker.test") == DOMAIN_ALLOWED);
	CHECK(domain_filter_check(list, "-example.org", NULL, "www.example.org") == DOMAIN_BLOCKED_BY_RULE);
	CHECK(domain_filter_check(list, NULL, "-example.org", "www.example.org") == DOMAIN_BLOCKED_BY_RULE_ALL);
	/* this app's rules beat the rules for all apps, whatever the name's length */
	CHECK(domain_filter_check(list, "+example.org", "-www.example.org", "www.example.org") == DOMAIN_ALLOWED_BY_RULE);
	CHECK(domain_filter_check(list, "-example.org", "+www.example.org", "www.example.org") == DOMAIN_BLOCKED_BY_RULE);
	/* the list blocks only when no rule names the host or a parent */
	CHECK(domain_filter_check(list, "+example.org", NULL, "ads.example.org") == DOMAIN_ALLOWED_BY_RULE);
	CHECK(domain_filter_check(NULL, NULL, NULL, "tracker.test") == DOMAIN_ALLOWED);
	CHECK(domain_filter_check_ip(NULL, NULL, "192.0.2.1") == DOMAIN_ALLOWED); // never by the list
	CHECK(domain_filter_check_ip("-192.0.2.1", NULL, "192.0.2.1") == DOMAIN_BLOCKED_BY_RULE);
	CHECK(domain_filter_check_ip("+192.0.2.1", "-192.0.2.1", "192.0.2.1") == DOMAIN_ALLOWED_BY_RULE);
	CHECK(domain_filter_check_ip(NULL, "-192.0.2.1", "192.0.2.1") == DOMAIN_BLOCKED_BY_RULE_ALL);
	CHECK(domain_verdict_blocked(DOMAIN_BLOCKED_BY_LIST) && !domain_verdict_blocked(DOMAIN_ALLOWED_BY_RULE_ALL));
	CHECK(domain_filter_value_off("off") && domain_filter_value_off("0") && !domain_filter_value_off("on") && !domain_filter_value_off(NULL));
	domain_list_close(list);
}

/* ---- hooks, in child processes ---- */

/* the real lookup fails at once without the network: unknown address family */
static int lookup(const char *name)
{
	struct addrinfo hints = {.ai_family = 12345};
	struct addrinfo *res = NULL;
	int ret = getaddrinfo(name, "443", &hints, &res);
	if (!ret)
		freeaddrinfo(res);
	return ret;
}

static int connect_to(int family, const char *ip)
{
	int fd = socket(family, SOCK_STREAM | SOCK_NONBLOCK | SOCK_CLOEXEC, 0);
	/* a kernel without IPv6: the hook decides before the kernel sees the address */
	if (fd < 0 && family == AF_INET6 && errno == EAFNOSUPPORT)
		fd = socket(AF_INET, SOCK_STREAM | SOCK_NONBLOCK | SOCK_CLOEXEC, 0);
	if (fd < 0)
		return -1;
	int ret;
	if (family == AF_INET) {
		struct sockaddr_in a = {.sin_family = AF_INET, .sin_port = htons(9)};
		inet_pton(AF_INET, ip, &a.sin_addr);
		ret = connect(fd, (struct sockaddr *)&a, sizeof(a));
	} else {
		struct sockaddr_in6 a = {.sin6_family = AF_INET6, .sin6_port = htons(9)};
		inet_pton(AF_INET6, ip, &a.sin6_addr);
		ret = connect(fd, (struct sockaddr *)&a, sizeof(a));
	}
	int saved = errno;
	close(fd);
	errno = saved;
	return ret;
}

static int count_lines(const char *path, const char *entry)
{
	char *contents = NULL;
	int count = 0;
	if (!g_file_get_contents(path, &contents, NULL, NULL))
		return -1;
	char **lines = g_strsplit(contents, "\n", -1);
	for (char **line = lines; *line; line++) {
		char *tab = strchr(*line, '\t');
		if (tab && tab[1] >= '1' && tab[1] <= '9')
			*tab = '\0';
		else if (**line)
			count += 1000; // a line without a time
		if (!strcmp(*line, entry))
			count++;
	}
	g_strfreev(lines);
	g_free(contents);
	return count;
}

static void scenario_basic(const char *dir)
{
	char *log = g_build_filename(dir, "new-dir", "domains", NULL);
	setenv("ATL_DOMAIN_LOG", log, 1);
	setenv("ATL_DOMAIN_RULES", "-blocked.test,+ads.example.org,-192.0.2.1", 1);
	setenv("ATL_DOMAIN_RULES_ALL", "-all.test,-198.51.100.1", 1);
	CHECK(lookup("x.tracker.test") == EAI_NONAME);   // list
	CHECK(lookup("X.Tracker.Test.") == EAI_NONAME);  // the same, logged once
	CHECK(lookup("www.blocked.test") == EAI_NONAME); // rule for this app
	CHECK(lookup("a.all.test") == EAI_NONAME);       // rule for all apps
	CHECK(lookup("ads.example.org") != EAI_NONAME);  // allowed by a rule over the list
	CHECK(lookup("allowed.test") != EAI_NONAME);
	CHECK(lookup("localhost") != EAI_NONAME); // not logged
	h_errno = 0;
	CHECK(!gethostbyname2("app-measurement.com", AF_INET) && h_errno == HOST_NOT_FOUND);
	CHECK(!gethostbyname("www.blocked.test") && h_errno == HOST_NOT_FOUND);
	CHECK(connect_to(AF_INET, "192.0.2.1") < 0 && errno == ECONNREFUSED);
	CHECK(connect_to(AF_INET, "198.51.100.1") < 0 && errno == ECONNREFUSED);
	CHECK(connect_to(AF_INET6, "::ffff:192.0.2.1") < 0 && errno == ECONNREFUSED); // as Java connects
	errno = 0;
	CHECK(!(connect_to(AF_INET, "192.0.2.2") < 0 && errno == ECONNREFUSED));
	connect_to(AF_INET, "127.0.0.1"); // not logged
	connect_to(AF_INET6, "::1");
	CHECK(atl_domain_filter_note("::ffff:192.0.2.1")); // a WebView URL's address
	CHECK(!atl_domain_filter_note("2001:0db8:0:0::7"));
	CHECK(!atl_domain_filter_note("127.0.0.1"));
	CHECK(count_lines(log, "2001:db8::7") == 1);
	CHECK(count_lines(log, "::ffff:192.0.2.1") == 0);
	CHECK(count_lines(log, "x.tracker.test") == 1);
	CHECK(count_lines(log, "www.blocked.test") == 1);
	CHECK(count_lines(log, "a.all.test") == 1);
	CHECK(count_lines(log, "ads.example.org") == 1);
	CHECK(count_lines(log, "allowed.test") == 1);
	CHECK(count_lines(log, "app-measurement.com") == 1);
	CHECK(count_lines(log, "192.0.2.1") == 1);
	CHECK(count_lines(log, "192.0.2.2") == 1);
	CHECK(count_lines(log, "198.51.100.1") == 1);
	CHECK(count_lines(log, "localhost") == 0);
	CHECK(count_lines(log, "127.0.0.1") == 0);
	CHECK(count_lines(log, "::1") == 0);
	struct stat st;
	CHECK(!stat(log, &st) && (st.st_mode & 0777) == 0600);
	g_free(log);
}

static void scenario_existing_log(const char *dir)
{
	char *log = g_build_filename(dir, "domains", NULL);
	g_file_set_contents(log, "known.test\t1700000000\n", -1, NULL);
	setenv("ATL_DOMAIN_LOG", log, 1);
	lookup("known.test");
	lookup("new.test");
	CHECK(count_lines(log, "known.test") == 1);
	CHECK(count_lines(log, "new.test") == 1);
	g_free(log);
}

/* a server the log already has is still named in the output when it is blocked, once */
static void scenario_blocked_known(const char *dir)
{
	char *log = g_build_filename(dir, "domains", NULL);
	char *output = g_build_filename(dir, "stderr", NULL);
	g_file_set_contents(log, "x.tracker.test\t1700000000\n", -1, NULL);
	setenv("ATL_DOMAIN_LOG", log, 1);
	CHECK(freopen(output, "w", stderr));
	lookup("x.tracker.test");
	lookup("x.tracker.test");
	fflush(stderr);
	char *contents = NULL;
	g_file_get_contents(output, &contents, NULL, NULL);
	/* failures from here on go to stdout: stderr is the file under test */
	if (g_strcmp0(contents, "ATL domain filter: blocked x.tracker.test (tracker list)\n") || count_lines(log, "x.tracker.test") != 1) {
		printf("blocked known server: output \"%s\"\n", contents);
		failures++;
	}
	g_free(contents);
	g_free(output);
	g_free(log);
}

static void scenario_rotation(const char *dir)
{
	char *log = g_build_filename(dir, "domains", NULL);
	char *old = g_build_filename(dir, "domains.1", NULL);
	GString *big = g_string_new(NULL);
	while (big->len <= 256 * 1024)
		g_string_append_printf(big, "host%zu.test\t1700000000\n", big->len);
	g_file_set_contents(log, big->str, big->len, NULL);
	setenv("ATL_DOMAIN_LOG", log, 1);
	lookup("host0.test"); // in the old log only: logged again
	CHECK(g_file_test(old, G_FILE_TEST_EXISTS));
	CHECK(count_lines(log, "host0.test") == 1);
	struct stat st;
	CHECK(!stat(log, &st) && st.st_size < 100);
	g_string_free(big, TRUE);
	g_free(log);
	g_free(old);
}

static void scenario_off(const char *dir)
{
	char *log = g_build_filename(dir, "domains", NULL);
	setenv("ATL_DOMAIN_LOG", log, 1);
	setenv("ATL_DOMAIN_FILTER", "off", 1);
	setenv("ATL_DOMAIN_RULES", "-192.0.2.1", 1);
	CHECK(lookup("x.tracker.test") != EAI_NONAME);
	errno = 0;
	CHECK(!(connect_to(AF_INET, "192.0.2.1") < 0 && errno == ECONNREFUSED));
	CHECK(!g_file_test(log, G_FILE_TEST_EXISTS));
	g_free(log);
}

static void scenario_no_list_no_log(const char *dir)
{
	/* fails open: no list, a log that cannot be written */
	setenv("ATL_DOMAIN_LIST", "/nonexistent/blocked-domains", 1);
	setenv("ATL_DOMAIN_LOG", "/proc/version/domains", 1);
	CHECK(lookup("x.tracker.test") != EAI_NONAME);
	setenv("ATL_DOMAIN_RULES", "-blocked.test", 1); // read once, at the first call: no effect now
	CHECK(lookup("blocked.test") != EAI_NONAME);
}

static void run_child(const char *name, void (*scenario)(const char *dir))
{
	char *dir = g_dir_make_tmp("atl-domain-filter-XXXXXX", NULL);
	pid_t pid = fork();
	if (!pid) {
		unsetenv("FLATPAK_ID");
		unsetenv("ATL_DOMAIN_FILTER");
		unsetenv("ATL_DOMAIN_RULES");
		unsetenv("ATL_DOMAIN_RULES_ALL");
		setenv("ATL_DOMAIN_LIST", list_path, 1);
		failures = 0; // only this scenario's
		scenario(dir);
		_exit(failures ? 1 : 0);
	}
	int status = 0;
	waitpid(pid, &status, 0);
	if (!WIFEXITED(status) || WEXITSTATUS(status)) {
		fprintf(stderr, "scenario %s failed\n", name);
		failures++;
	}
	char *argv[] = {"rm", "-rf", dir, NULL};
	g_spawn_sync(NULL, argv, NULL, G_SPAWN_SEARCH_PATH, NULL, NULL, NULL, NULL, NULL, NULL);
	g_free(dir);
}

int main(int argc, char **argv)
{
	list_path = g_build_filename(argc > 1 ? argv[1] : ".", "blocked-domains", NULL);
	test_normalize();
	test_list();
	test_rules();
	run_child("basic", scenario_basic);
	run_child("existing log", scenario_existing_log);
	run_child("blocked, known", scenario_blocked_known);
	run_child("rotation", scenario_rotation);
	run_child("off", scenario_off);
	run_child("no list, no log", scenario_no_list_no_log);
	if (failures)
		fprintf(stderr, "%d failures\n", failures);
	else
		printf("domain filter: all passed\n");
	return failures ? 1 : 0;
}
