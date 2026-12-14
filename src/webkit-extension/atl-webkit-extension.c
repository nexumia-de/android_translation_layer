/* WebKit web process extension of ATL's WebView: the user agent an app sets
 * with WebSettings.setUserAgentString where WebKit's own setting refuses it.
 *
 * WebKit takes only a valid User-Agent header value (product tokens and
 * comments, RFC 9110) and keeps its own user agent otherwise; Android's
 * WebView sends any string. Doctolib sets "react-native/android/5.19.0/...",
 * from which its site decides whether the page belongs to the app. The value
 * comes from android_webkit_WebView.c: per page as the user message
 * "atl-user-agent" (an empty string: WebKit's setting applies), and for web
 * processes started later as the initialization data of the extension.
 *
 * It also checks every request against the domain filter (docs/domain-filter.md): WebKit's network
 * process resolves names itself, so the main executable's getaddrinfo never sees WebView hosts.
 * Requests to blocked hosts are cancelled; each new host is sent once to the app's process, which
 * writes it to the app's server log. The filter's settings come with the initialization data. */

#include <webkit/webkit-web-process-extension.h>

#include "../domain-filter/domain_filter.h"

#ifndef INSTALL_DATADIR
#define INSTALL_DATADIR "/usr/share"
#endif

#define PAGE_USER_AGENT "atl-user-agent"

static char *process_user_agent;

static gboolean filter_enabled = TRUE;
static char *domain_rules, *domain_rules_all;
static struct domain_list *block_list;
static GHashTable *hosts_sent;

static const char *page_user_agent(WebKitWebPage *page)
{
	/* a page that got a message follows it; others the process' value */
	if (g_object_get_data(G_OBJECT(page), "atl-user-agent-set"))
		return g_object_get_data(G_OBJECT(page), PAGE_USER_AGENT);
	return process_user_agent;
}

/* TRUE if the request must be cancelled; fails open */
static gboolean host_blocked(WebKitWebPage *page, const char *uri)
{
	if (!filter_enabled || !uri)
		return FALSE;
	GUri *parsed = g_uri_parse(uri, G_URI_FLAGS_NONE, NULL);
	if (!parsed)
		return FALSE;
	const char *scheme = g_uri_get_scheme(parsed);
	const char *host = g_uri_get_host(parsed);
	gboolean blocked = FALSE;
	char name[DOMAIN_MAX_NAME + 1];
	if (host && scheme && (!g_ascii_strcasecmp(scheme, "http") || !g_ascii_strcasecmp(scheme, "https") || !g_ascii_strcasecmp(scheme, "ws") || !g_ascii_strcasecmp(scheme, "wss"))) {
		gboolean is_name = domain_normalize(host, name);
		if (is_name)
			blocked = domain_verdict_blocked(domain_filter_check(block_list, domain_rules, domain_rules_all, name));
		else
			blocked = domain_verdict_blocked(domain_filter_check_ip(domain_rules, domain_rules_all, host));
		const char *key = is_name ? name : host;
		if (!g_hash_table_contains(hosts_sent, key)) {
			g_hash_table_add(hosts_sent, g_strdup(key));
			webkit_web_page_send_message_to_view(page, webkit_user_message_new("atl-domain", g_variant_new_string(key)), NULL, NULL, NULL);
		}
	}
	g_uri_unref(parsed);
	return blocked;
}

static gboolean send_request(WebKitWebPage *page, WebKitURIRequest *request, WebKitURIResponse *redirected_response, gpointer data)
{
	if (host_blocked(page, webkit_uri_request_get_uri(request)))
		return TRUE; // cancelled, the page sees a network error
	const char *user_agent = page_user_agent(page);
	SoupMessageHeaders *headers = webkit_uri_request_get_http_headers(request);
	if (user_agent && *user_agent && headers)
		soup_message_headers_replace(headers, "User-Agent", user_agent);
	return FALSE;
}

static gboolean user_message_received(WebKitWebPage *page, WebKitUserMessage *message, gpointer data)
{
	if (g_strcmp0(webkit_user_message_get_name(message), PAGE_USER_AGENT))
		return FALSE;
	GVariant *parameters = webkit_user_message_get_parameters(message);
	const char *user_agent = parameters && g_variant_is_of_type(parameters, G_VARIANT_TYPE_STRING) ? g_variant_get_string(parameters, NULL) : "";
	g_object_set_data_full(G_OBJECT(page), PAGE_USER_AGENT, g_strdup(user_agent), g_free);
	g_object_set_data(G_OBJECT(page), "atl-user-agent-set", GINT_TO_POINTER(1));
	return TRUE;
}

static void page_created(WebKitWebProcessExtension *extension, WebKitWebPage *page, gpointer data)
{
	g_signal_connect(page, "send-request", G_CALLBACK(send_request), NULL);
	g_signal_connect(page, "user-message-received", G_CALLBACK(user_message_received), NULL);
}

static char *lookup_string(GVariant *dict, const char *key)
{
	const char *value = NULL;
	return g_variant_lookup(dict, key, "&s", &value) ? g_strdup(value) : NULL;
}

G_MODULE_EXPORT void webkit_web_process_extension_initialize_with_user_data(WebKitWebProcessExtension *extension, GVariant *user_data)
{
	char *list_path = NULL;
	if (user_data && g_variant_is_of_type(user_data, G_VARIANT_TYPE_VARDICT)) {
		process_user_agent = lookup_string(user_data, "user-agent");
		char *filter = lookup_string(user_data, "domain-filter");
		filter_enabled = !domain_filter_value_off(filter);
		g_free(filter);
		domain_rules = lookup_string(user_data, "domain-rules");
		domain_rules_all = lookup_string(user_data, "domain-rules-all");
		list_path = lookup_string(user_data, "domain-list");
	}
	if (process_user_agent && !*process_user_agent)
		g_clear_pointer(&process_user_agent, g_free);
	if (filter_enabled)
		block_list = domain_list_open(list_path && *list_path ? list_path : INSTALL_DATADIR "/atl/" DOMAIN_FILTER_LIST);
	g_free(list_path);
	hosts_sent = g_hash_table_new_full(g_str_hash, g_str_equal, g_free, NULL);
	g_signal_connect(extension, "page-created", G_CALLBACK(page_created), NULL);
}
