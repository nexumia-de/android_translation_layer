#ifndef SERVER_LOG_HOOKS_H
#define SERVER_LOG_HOOKS_H

/* a host a WebView page requested (src/webkit-extension), logged like a lookup. Exported from the
 * main executable, found with dlsym(RTLD_DEFAULT) by the WebView code. */
void atl_server_log_note(const char *host);

#endif
