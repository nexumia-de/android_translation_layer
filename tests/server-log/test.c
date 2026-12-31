/* Unit test of the server log (docs/server-log.md): the names in this process, the hooks of
 * src/main-executable/server_log_hooks.c (linked into this executable, so they replace libc's
 * getaddrinfo, gethostbyname2 and connect here like in the main executable) in child processes, each
 * with its own environment, since the hooks read it once. No network needed: real lookups are made to
 * fail at once with an unknown address family. */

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

#include "../../src/main-executable/server_log_hooks.h"
#include "../../src/server-log/server_log.h"

static int failures;

#define CHECK(cond)                                                              \
	do {                                                                     \
		if (!(cond)) {                                                   \
			fprintf(stderr, "%s:%d: FAILED: %s\n", __FILE__, __LINE__, #cond); \
			failures++;                                              \
		}                                                                \
	} while (0)

static void test_names(void)
{
	char name[SERVER_NAME_MAX + 1];
	CHECK(server_name_normalize("WWW.Example.COM.", name) && !strcmp(name, "www.example.com"));
	CHECK(!server_name_normalize("www.example.com..", name));
	CHECK(!server_name_normalize("192.0.2.1", name));
	CHECK(!server_name_normalize("2001:db8::1", name));
	CHECK(!server_name_normalize("localhost", name));
	CHECK(!server_name_normalize("printer.local", name));
	CHECK(!server_name_normalize("a.localhost", name));
	CHECK(!server_name_normalize("", name));
	CHECK(!server_name_normalize("bad name.com", name));
	CHECK(!server_name_normalize(NULL, name));
	char long_name[300];
	memset(long_name, 'a', sizeof(long_name) - 5);
	strcpy(long_name + sizeof(long_name) - 5, ".com");
	CHECK(!server_name_normalize(long_name, name));
	CHECK(server_log_value_off("off") && server_log_value_off("0") && !server_log_value_off("on") && !server_log_value_off(NULL));
}

/* ---- hooks, in child processes ---- */

/* the real lookup fails at once without the network: unknown address family. Its own answer must
 * come back, whatever the name. */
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
	char *log = g_build_filename(dir, "new-dir", "servers", NULL);
	setenv("ATL_SERVER_LOG_FILE", log, 1);
	/* every lookup reaches libc, also of a tracker's name */
	CHECK(lookup("app-measurement.com") == EAI_FAMILY);
	CHECK(lookup("App-Measurement.Com.") == EAI_FAMILY); // logged once
	CHECK(lookup("allowed.test") == EAI_FAMILY);
	CHECK(lookup("localhost") != 0); // not logged
	gethostbyname("one.test");
	gethostbyname2("two.test", AF_INET);
	/* no connection is refused by the hook */
	errno = 0;
	CHECK(!(connect_to(AF_INET, "192.0.2.1") < 0 && errno == ECONNREFUSED));
	connect_to(AF_INET6, "::ffff:192.0.2.1"); // as Java connects: the same address
	connect_to(AF_INET6, "2001:db8::1");
	connect_to(AF_INET, "127.0.0.1"); // not logged
	connect_to(AF_INET6, "::1");
	/* hosts of WebView pages: names and addresses in the same form */
	atl_server_log_note("Web.Test.");
	atl_server_log_note("::ffff:192.0.2.9");
	atl_server_log_note("2001:0db8:0:0::2");
	atl_server_log_note("127.0.0.1");
	atl_server_log_note("localhost");
	atl_server_log_note(NULL);
	const char *once[] = {"app-measurement.com", "allowed.test", "one.test", "two.test", "192.0.2.1",
	                      "2001:db8::1", "web.test", "192.0.2.9", "2001:db8::2"};
	for (size_t i = 0; i < G_N_ELEMENTS(once); i++)
		CHECK(count_lines(log, once[i]) == 1);
	CHECK(count_lines(log, "localhost") == 0);
	CHECK(count_lines(log, "127.0.0.1") == 0);
	CHECK(count_lines(log, "::1") == 0);
	struct stat st;
	CHECK(!stat(log, &st) && (st.st_mode & 0777) == 0600);
	g_free(log);
}

static void scenario_existing_log(const char *dir)
{
	char *log = g_build_filename(dir, "servers", NULL);
	g_file_set_contents(log, "known.test\t1700000000\n", -1, NULL);
	setenv("ATL_SERVER_LOG_FILE", log, 1);
	lookup("known.test");
	lookup("new.test");
	CHECK(count_lines(log, "known.test") == 1);
	CHECK(count_lines(log, "new.test") == 1);
	g_free(log);
}

static void scenario_rotation(const char *dir)
{
	char *log = g_build_filename(dir, "servers", NULL);
	char *old = g_build_filename(dir, "servers.1", NULL);
	GString *big = g_string_new(NULL);
	while (big->len <= 256 * 1024)
		g_string_append_printf(big, "host%zu.test\t1700000000\n", big->len);
	g_file_set_contents(log, big->str, big->len, NULL);
	setenv("ATL_SERVER_LOG_FILE", log, 1);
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
	char *log = g_build_filename(dir, "servers", NULL);
	setenv("ATL_SERVER_LOG_FILE", log, 1);
	setenv("ATL_SERVER_LOG", "off", 1);
	CHECK(lookup("x.test") == EAI_FAMILY);
	connect_to(AF_INET, "192.0.2.1");
	atl_server_log_note("web.test");
	CHECK(!g_file_test(log, G_FILE_TEST_EXISTS));
	g_free(log);
}

static void scenario_unwritable(const char *dir)
{
	setenv("ATL_SERVER_LOG_FILE", "/proc/version/servers", 1);
	CHECK(lookup("x.test") == EAI_FAMILY);
}

static void run_child(const char *name, void (*scenario)(const char *dir))
{
	char *dir = g_dir_make_tmp("atl-server-log-XXXXXX", NULL);
	pid_t pid = fork();
	if (!pid) {
		unsetenv("FLATPAK_ID");
		unsetenv("ATL_SERVER_LOG");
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

int main(void)
{
	test_names();
	run_child("basic", scenario_basic);
	run_child("existing log", scenario_existing_log);
	run_child("rotation", scenario_rotation);
	run_child("off", scenario_off);
	run_child("unwritable log", scenario_unwritable);
	if (failures)
		fprintf(stderr, "%d failures\n", failures);
	else
		printf("server log: all passed\n");
	return failures ? 1 : 0;
}
