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
 * It also tells the app's process the host of each request, once per host, for the server log
 * (docs/server-log.md): WebKit's network process resolves names itself, so the main executable's
 * getaddrinfo never sees WebView hosts. */

#include <webkit/webkit-web-process-extension.h>

#define PAGE_USER_AGENT "atl-user-agent"

static char *process_user_agent;
static GHashTable *hosts_sent;

static const char *page_user_agent(WebKitWebPage *page)
{
	/* a page that got a message follows it; others the process' value */
	if (g_object_get_data(G_OBJECT(page), "atl-user-agent-set"))
		return g_object_get_data(G_OBJECT(page), PAGE_USER_AGENT);
	return process_user_agent;
}

static void report_host(WebKitWebPage *page, const char *uri)
{
	char *scheme = NULL, *host = NULL;
	if (uri && g_uri_split(uri, G_URI_FLAGS_NONE, &scheme, NULL, &host, NULL, NULL, NULL, NULL, NULL) && host &&
	    (!g_strcmp0(scheme, "http") || !g_strcmp0(scheme, "https"))) {
		if (!hosts_sent)
			hosts_sent = g_hash_table_new_full(g_str_hash, g_str_equal, g_free, NULL);
		if (g_hash_table_add(hosts_sent, g_strdup(host)))
			webkit_web_page_send_message_to_view(page, webkit_user_message_new("atl-server", g_variant_new_string(host)), NULL, NULL, NULL);
	}
	g_free(scheme);
	g_free(host);
}

static gboolean send_request(WebKitWebPage *page, WebKitURIRequest *request, WebKitURIResponse *redirected_response, gpointer data)
{
	report_host(page, webkit_uri_request_get_uri(request));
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

G_MODULE_EXPORT void webkit_web_process_extension_initialize_with_user_data(WebKitWebProcessExtension *extension, GVariant *user_data)
{
	if (user_data && g_variant_is_of_type(user_data, G_VARIANT_TYPE_STRING) && *g_variant_get_string(user_data, NULL))
		process_user_agent = g_variant_dup_string(user_data, NULL);
	g_signal_connect(extension, "page-created", G_CALLBACK(page_created), NULL);
}
