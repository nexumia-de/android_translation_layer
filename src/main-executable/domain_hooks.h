#ifndef DOMAIN_HOOKS_H
#define DOMAIN_HOOKS_H

/* a host a WebView page requested (src/webkit-extension): logged like a lookup; returns 1 if it is
 * blocked. Exported from the main executable, found with dlsym(RTLD_DEFAULT) by the WebView code. */
int atl_domain_filter_note(const char *host);

#endif
