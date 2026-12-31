/* The server log in the app's process (docs/server-log.md, #254): every server name the app looks up
 * and every fixed IP address it connects to is written once to the app's log, with the time first
 * seen. It only records: every lookup and connection goes on as without it.
 *
 * The main executable is linked with -rdynamic, so getaddrinfo, gethostbyname* and connect here win
 * over libc's for libjavacore (Java's InetAddress and sockets), bionic_translation (the app's native
 * code, whose imports are resolved with dlsym(RTLD_DEFAULT)) and ATL's own libraries; they call
 * libc's with dlsym(RTLD_NEXT). WebView hosts come from ATL's WebKit extension through
 * atl_server_log_note(). Without the log or memory the app runs unlogged. ATL_SERVER_LOG=off turns
 * it off. */

#define _GNU_SOURCE
#include <arpa/inet.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <netdb.h>
#include <netinet/in.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

#include <glib.h>

#include "../server-log/server_log.h"
#include "server_log_hooks.h"

/* the log is rotated to <log>.1 at start above this size and not written above the larger one */
#define LOG_ROTATE_SIZE (256 * 1024)
#define LOG_MAX_SIZE    (1024 * 1024)
/* addresses from lookups, so connections to them are not logged as fixed IPs */
#define MAX_ADDRESSES 4096

static pthread_once_t init_once = PTHREAD_ONCE_INIT;
static pthread_mutex_t mutex = PTHREAD_MUTEX_INITIALIZER;
static bool enabled;
static char *log_path;
static off_t log_size;
static GHashTable *seen;      // names and IPs already in the log
static GHashTable *addresses; // addresses that came from a lookup

/* ~/.var/app/<id>/config/atl/servers in the app's Flatpak; without GLib, which may be busy */
static char *default_log_path(void)
{
	if (!getenv("FLATPAK_ID"))
		return NULL; // a run outside the per-app sandbox has no log of its own
	const char *config = getenv("XDG_CONFIG_HOME");
	const char *home = getenv("HOME");
	if (config && *config)
		return g_strdup_printf("%s/atl/servers", config);
	if (home && *home)
		return g_strdup_printf("%s/.config/atl/servers", home);
	return NULL;
}

static void load_log(void)
{
	struct stat st;
	if (stat(log_path, &st))
		return;
	if (st.st_size > LOG_ROTATE_SIZE) {
		char *old = g_strdup_printf("%s.1", log_path);
		rename(log_path, old);
		g_free(old);
		return;
	}
	log_size = st.st_size;
	FILE *file = fopen(log_path, "re");
	if (!file)
		return;
	char line[SERVER_NAME_MAX + 64];
	while (fgets(line, sizeof(line), file)) {
		line[strcspn(line, "\t\n")] = '\0';
		if (*line)
			g_hash_table_add(seen, g_strdup(line));
	}
	fclose(file);
}

static void log_init(void)
{
	enabled = !server_log_value_off(getenv(SERVER_LOG_ENV));
	if (!enabled)
		return;
	const char *path = getenv("ATL_SERVER_LOG_FILE");
	log_path = path && *path ? g_strdup(path) : default_log_path();
	seen = g_hash_table_new_full(g_str_hash, g_str_equal, g_free, NULL);
	addresses = g_hash_table_new_full(g_str_hash, g_str_equal, g_free, NULL);
	if (log_path)
		load_log();
}

static void append_line(const char *entry)
{
	if (!log_path || log_size > LOG_MAX_SIZE)
		return;
	char *line = g_strdup_printf("%s\t%lld\n", entry, (long long)time(NULL));
	size_t len = strlen(line);
	int fd = open(log_path, O_WRONLY | O_APPEND | O_CREAT | O_CLOEXEC, 0600);
	if (fd < 0 && errno == ENOENT) {
		char *dir = g_path_get_dirname(log_path);
		g_mkdir_with_parents(dir, 0700);
		g_free(dir);
		fd = open(log_path, O_WRONLY | O_APPEND | O_CREAT | O_CLOEXEC, 0600);
	}
	if (fd >= 0) {
		if (write(fd, line, len) == (ssize_t)len)
			log_size += len;
		close(fd);
	}
	g_free(line);
}

/* called with the mutex held */
static void note(const char *entry)
{
	if (g_hash_table_add(seen, g_strdup(entry)))
		append_line(entry);
}

static bool init(void)
{
	pthread_once(&init_once, log_init);
	return enabled;
}

static void note_lookup(const char *node)
{
	char name[SERVER_NAME_MAX + 1];
	if (!node || !init() || !server_name_normalize(node, name))
		return;
	pthread_mutex_lock(&mutex);
	note(name);
	pthread_mutex_unlock(&mutex);
}

/* IPv4 as a.b.c.d also when it comes as an IPv4-mapped IPv6 address (Java's sockets) */
static bool address_text(const struct sockaddr *addr, socklen_t len, char *text)
{
	if (addr->sa_family == AF_INET && len >= sizeof(struct sockaddr_in)) {
		const struct in_addr *a = &((const struct sockaddr_in *)addr)->sin_addr;
		if ((ntohl(a->s_addr) >> 24) == 127 || a->s_addr == INADDR_ANY)
			return false;
		return inet_ntop(AF_INET, a, text, INET6_ADDRSTRLEN);
	}
	if (addr->sa_family == AF_INET6 && len >= sizeof(struct sockaddr_in6)) {
		const struct in6_addr *a = &((const struct sockaddr_in6 *)addr)->sin6_addr;
		if (IN6_IS_ADDR_V4MAPPED(a)) {
			struct sockaddr_in v4 = {.sin_family = AF_INET};
			memcpy(&v4.sin_addr, &a->s6_addr[12], 4);
			return address_text((struct sockaddr *)&v4, sizeof(v4), text);
		}
		if (IN6_IS_ADDR_LOOPBACK(a) || IN6_IS_ADDR_UNSPECIFIED(a))
			return false;
		return inet_ntop(AF_INET6, a, text, INET6_ADDRSTRLEN);
	}
	return false;
}

static void remember_addresses(const char *node, const struct addrinfo *list)
{
	char name[SERVER_NAME_MAX + 1];
	if (!node || !init() || !server_name_normalize(node, name))
		return;
	pthread_mutex_lock(&mutex);
	for (const struct addrinfo *ai = list; ai; ai = ai->ai_next) {
		char text[INET6_ADDRSTRLEN];
		if (!ai->ai_addr || !address_text(ai->ai_addr, ai->ai_addrlen, text))
			continue;
		if (g_hash_table_size(addresses) >= MAX_ADDRESSES)
			g_hash_table_remove_all(addresses);
		g_hash_table_add(addresses, g_strdup(text));
	}
	pthread_mutex_unlock(&mutex);
}

static void note_connect(const struct sockaddr *addr, socklen_t len)
{
	char text[INET6_ADDRSTRLEN];
	if (!addr || (addr->sa_family != AF_INET && addr->sa_family != AF_INET6) || !init() || !address_text(addr, len, text))
		return;
	pthread_mutex_lock(&mutex);
	if (!g_hash_table_contains(addresses, text))
		note(text); // a fixed IP, not from a lookup
	pthread_mutex_unlock(&mutex);
}

void atl_server_log_note(const char *host)
{
	if (!host)
		return;
	/* an address as connect() would log it: canonical, IPv4-mapped as IPv4, no loopback */
	struct sockaddr_in v4 = {.sin_family = AF_INET};
	struct sockaddr_in6 v6 = {.sin6_family = AF_INET6};
	char text[INET6_ADDRSTRLEN];
	const struct sockaddr *addr = NULL;
	socklen_t len = 0;
	if (inet_pton(AF_INET, host, &v4.sin_addr) == 1) {
		addr = (const struct sockaddr *)&v4;
		len = sizeof(v4);
	} else if (inet_pton(AF_INET6, host, &v6.sin6_addr) == 1) {
		addr = (const struct sockaddr *)&v6;
		len = sizeof(v6);
	}
	if (!addr) {
		note_lookup(host);
	} else if (init() && address_text(addr, len, text)) {
		pthread_mutex_lock(&mutex);
		note(text);
		pthread_mutex_unlock(&mutex);
	}
}

#define REAL(name)                                   \
	static __typeof__(name) *real_##name;        \
	if (!real_##name)                            \
		real_##name = dlsym(RTLD_NEXT, #name);

int getaddrinfo(const char *node, const char *service, const struct addrinfo *hints, struct addrinfo **res)
{
	REAL(getaddrinfo);
	if (!real_getaddrinfo)
		return EAI_FAIL;
	note_lookup(node);
	int ret = real_getaddrinfo(node, service, hints, res);
	if (!ret && res)
		remember_addresses(node, *res);
	return ret;
}

struct hostent *gethostbyname(const char *name)
{
	REAL(gethostbyname);
	if (!real_gethostbyname) {
		h_errno = NO_RECOVERY;
		return NULL;
	}
	note_lookup(name);
	return real_gethostbyname(name);
}

struct hostent *gethostbyname2(const char *name, int af)
{
	REAL(gethostbyname2);
	if (!real_gethostbyname2) {
		h_errno = NO_RECOVERY;
		return NULL;
	}
	note_lookup(name);
	return real_gethostbyname2(name, af);
}

int gethostbyname_r(const char *name, struct hostent *ret, char *buf, size_t buflen, struct hostent **result, int *h_errnop)
{
	REAL(gethostbyname_r);
	if (!real_gethostbyname_r) {
		*result = NULL;
		*h_errnop = NO_RECOVERY;
		return ENOSYS;
	}
	note_lookup(name);
	return real_gethostbyname_r(name, ret, buf, buflen, result, h_errnop);
}

int gethostbyname2_r(const char *name, int af, struct hostent *ret, char *buf, size_t buflen, struct hostent **result, int *h_errnop)
{
	REAL(gethostbyname2_r);
	if (!real_gethostbyname2_r) {
		*result = NULL;
		*h_errnop = NO_RECOVERY;
		return ENOSYS;
	}
	note_lookup(name);
	return real_gethostbyname2_r(name, af, ret, buf, buflen, result, h_errnop);
}

int connect(int fd, const struct sockaddr *addr, socklen_t len)
{
	REAL(connect);
	if (!real_connect) {
		errno = ENOSYS;
		return -1;
	}
	int saved = errno;
	note_connect(addr, len);
	errno = saved;
	return real_connect(fd, addr, len);
}
