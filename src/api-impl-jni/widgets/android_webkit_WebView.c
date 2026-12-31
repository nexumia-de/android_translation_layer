#include <gio/gunixinputstream.h>
#include <gtk/gtk.h>
#include <webkit/webkit.h>
#include <dlfcn.h>
#include <stdlib.h>
#include <string.h>

/* built as libtranslation_layer_webkit.so, which WebView.java loads before
 * the first page, so apps that never load one do not map WebKit; the
 * constructor is in android_webkit_WebView_widget.c */

#include <androidfw/androidfw_c_api.h>

#include "../defines.h"
#include "../util.h"

#include "../AssetInputStream.h"
#include "WrapperWidget.h"
#include "webkit_cookies.h"

#include "../generated_headers/android_view_View.h"
#include "../generated_headers/android_webkit_WebView.h"

static void asset_uri_scheme_request_cb(WebKitURISchemeRequest *request, gpointer user_data)
{
	const gchar *path = webkit_uri_scheme_request_get_path(request);
	if (path == NULL)
		return;
	path += 1; // remove the leading '/'
	JNIEnv *env = get_jni_env();
	WrapperWidget *wrapper = WRAPPER_WIDGET(gtk_widget_get_parent(gtk_widget_get_parent(GTK_WIDGET(webkit_uri_scheme_request_get_web_view(request)))));
	jobject asset_manager_obj = J__WebView__internalGetAssetManager(env, wrapper->jobj);
	struct AssetManager *asset_manager = _PTR(_GET_LONG_FIELD(asset_manager_obj, "mObject"));
	struct Asset *asset = AssetManager_openNonAsset(asset_manager, path, ACCESS_STREAMING);
	GInputStream *stream = asset_input_stream_new(asset);
	webkit_uri_scheme_request_finish(request, stream, Asset_getLength(asset), NULL);
	g_object_unref(stream);
}

static void bridge_uri_scheme_request_cb(WebKitURISchemeRequest *request, gpointer user_data)
{
	JNIEnv *env = get_jni_env();
	WrapperWidget *wrapper = WRAPPER_WIDGET(gtk_widget_get_parent(gtk_widget_get_parent(GTK_WIDGET(webkit_uri_scheme_request_get_web_view(request)))));
	jstring result = J__WebView__internalBridgeCall(env, wrapper->jobj, _JSTRING(webkit_uri_scheme_request_get_uri(request)));
	const char *result_chars = (*env)->GetStringUTFChars(env, result, NULL);
	gsize length = strlen(result_chars);
	GInputStream *stream = g_memory_input_stream_new_from_data(g_strndup(result_chars, length), length, g_free);
	(*env)->ReleaseStringUTFChars(env, result, result_chars);
	WebKitURISchemeResponse *response = webkit_uri_scheme_response_new(stream, length);
	webkit_uri_scheme_response_set_content_type(response, "application/json");
	SoupMessageHeaders *headers = soup_message_headers_new(SOUP_MESSAGE_HEADERS_RESPONSE);
	soup_message_headers_append(headers, "Access-Control-Allow-Origin", "*");
	webkit_uri_scheme_response_set_http_headers(response, headers);
	webkit_uri_scheme_request_finish_with_response(request, response);
	g_object_unref(response);
	g_object_unref(stream);
}

/* the same calls as atl-bridge: requests, for methods without a result. Script messages are
 * not subject to the page's Content-Security-Policy; a page with connect-src (Doctolib's)
 * refused the atl-bridge requests, so window.ReactNativeWebView.postMessage never arrived */
static void bridge_message_cb(WebKitUserContentManager *manager, JSCValue *value, WrapperWidget *wrapper)
{
	JNIEnv *env = get_jni_env();
	char *uri = jsc_value_to_string(value);
	jstring result = J__WebView__internalBridgeCall(env, wrapper->jobj, _JSTRING(uri));
	if (result)
		(*env)->DeleteLocalRef(env, result);
	g_free(uri);
}

static void evaluate_cb(GObject *source, GAsyncResult *result, gpointer user_data)
{
	JNIEnv *env = get_jni_env();
	jobject callback = user_data;
	JSCValue *value = webkit_web_view_evaluate_javascript_finish(WEBKIT_WEB_VIEW(source), result, NULL);
	if (callback) {
		char *json = value ? jsc_value_to_json(value, 0) : NULL;
		WrapperWidget *wrapper = WRAPPER_WIDGET(gtk_widget_get_parent(gtk_widget_get_parent(GTK_WIDGET(source))));
		J__WebView__internalEvaluateDone(env, wrapper->jobj, callback, json ? _JSTRING(json) : NULL);
		g_free(json);
		(*env)->DeleteGlobalRef(env, callback);
	}
	if (value)
		g_object_unref(value);
}

#define CONTENT_HEIGHT_SCRIPT "Math.ceil(document.documentElement.getBoundingClientRect().height)"

static void content_height_cb(GObject *source, GAsyncResult *result, gpointer user_data)
{
	WrapperWidget *wrapper = user_data;
	JSCValue *value = webkit_web_view_evaluate_javascript_finish(WEBKIT_WEB_VIEW(source), result, NULL);
	if (value) {
		J__WebView__internalContentHeightChanged(get_jni_env(), wrapper->jobj, jsc_value_to_int32(value));
		g_object_unref(value);
	}
	g_object_unref(wrapper);
}

static void update_content_height(WebKitWebView *web_view, WrapperWidget *wrapper)
{
	webkit_web_view_evaluate_javascript(web_view, CONTENT_HEIGHT_SCRIPT, -1, NULL, NULL, NULL, content_height_cb, g_object_ref(wrapper));
}

struct page_finished {
	WrapperWidget *wrapper;
	char *uri;
};

static void page_finished_cb(gpointer user_data)
{
	struct page_finished *p = user_data;
	JNIEnv *env = get_jni_env();
	J__WebView__internalLoadChanged(env, p->wrapper->jobj, WEBKIT_LOAD_FINISHED, _JSTRING(p->uri));
	g_object_unref(p->wrapper);
	g_free(p->uri);
	g_free(p);
}

static void web_view_load_changed(WebKitWebView *web_view, WebKitLoadEvent load_event, WrapperWidget *wrapper)
{
	if (load_event == WEBKIT_LOAD_FINISHED) {
		/* onPageFinished once the page's cookies are in CookieManager:
		 * Aurora Store reads its login token there */
		struct page_finished *p = g_new(struct page_finished, 1);
		p->wrapper = g_object_ref(wrapper);
		p->uri = g_strdup(webkit_web_view_get_uri(web_view));
		atl_cookies_fetch_then(page_finished_cb, p);
		update_content_height(web_view, wrapper);
		return;
	}
	JNIEnv *env = get_jni_env();
	J__WebView__internalLoadChanged(env, wrapper->jobj, load_event, _JSTRING(webkit_web_view_get_uri(web_view)));
}

/* Android's WebView also reports onPageFinished for same-document
 * navigations (history.pushState, fragments); WebKitGTK only changes the
 * URI. Google's sign-in page moves on that way after "I agree", and
 * Aurora Store reads its login token in onPageFinished. */
static void web_view_uri_changed(WebKitWebView *web_view, GParamSpec *pspec, WrapperWidget *wrapper)
{
	const char *uri = webkit_web_view_get_uri(web_view);
	if (!uri || webkit_web_view_is_loading(web_view))
		return;
	struct page_finished *p = g_new(struct page_finished, 1);
	p->wrapper = g_object_ref(wrapper);
	p->uri = g_strdup(uri);
	atl_cookies_fetch_then(page_finished_cb, p);
}

/* the app's WebViewClient.shouldOverrideUrlLoading for a main-frame navigation */
static gboolean should_override(WrapperWidget *wrapper, const gchar *uri, gboolean redirect, gboolean gesture, const gchar *method)
{
	JNIEnv *env = get_jni_env();
	jboolean result = J__WebView__internalShouldOverrideUrlLoading(env, wrapper->jobj, _JSTRING(uri), redirect, gesture, _JSTRING(method));
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	return result;
}

/* Android asks the WebViewClient before main-frame navigations; WebKitGTK's
 * navigation decision comes for iframes too and does not say which frame it is.
 * A script navigation without a gesture to an http(s) page is what iframes do
 * (and some main-frame redirects), so those wait for the response, which says
 * whether it is the main frame's. Before, iframes reached the app as main-frame
 * navigations, and react-native-webview loaded them into the main frame
 * (Discord's hCaptcha page turned white). */
static gboolean decide_policy(WebKitWebView *web_view, WebKitPolicyDecision *decision, WebKitPolicyDecisionType type, WrapperWidget *wrapper)
{
	if (type == WEBKIT_POLICY_DECISION_TYPE_NAVIGATION_ACTION) {
		WebKitNavigationPolicyDecision *nav = WEBKIT_NAVIGATION_POLICY_DECISION(decision);
		WebKitNavigationAction *action = webkit_navigation_policy_decision_get_navigation_action(nav);
		WebKitURIRequest *request = webkit_navigation_action_get_request(action);
		const gchar *uri = webkit_uri_request_get_uri(request);
		gboolean gesture = webkit_navigation_action_is_user_gesture(action);
		gboolean redirect = webkit_navigation_action_is_redirect(action);

		if (!gesture && !redirect && webkit_navigation_action_get_navigation_type(action) == WEBKIT_NAVIGATION_TYPE_OTHER &&
		    (g_str_has_prefix(uri, "https:") || g_str_has_prefix(uri, "http:"))) {
			g_object_set_data(G_OBJECT(web_view), "atl-ask-on-response", GINT_TO_POINTER(1));
			webkit_policy_decision_use(decision);
			return TRUE;
		}
		g_object_set_data(G_OBJECT(web_view), "atl-ask-on-response", NULL);
		gboolean result = should_override(wrapper, uri, redirect, gesture, webkit_uri_request_get_http_method(request));
		if (result)
			webkit_policy_decision_ignore(decision);
		else
			webkit_policy_decision_use(decision);
		return TRUE;
	}
	if (type == WEBKIT_POLICY_DECISION_TYPE_RESPONSE) {
		WebKitResponsePolicyDecision *response = WEBKIT_RESPONSE_POLICY_DECISION(decision);
		if (!webkit_response_policy_decision_is_main_frame_main_resource(response) ||
		    !g_object_get_data(G_OBJECT(web_view), "atl-ask-on-response"))
			return FALSE;
		g_object_set_data(G_OBJECT(web_view), "atl-ask-on-response", NULL);
		WebKitURIRequest *request = webkit_response_policy_decision_get_request(response);
		if (should_override(wrapper, webkit_uri_request_get_uri(request), FALSE, FALSE, webkit_uri_request_get_http_method(request))) {
			webkit_policy_decision_ignore(decision);
			return TRUE;
		}
		return FALSE;
	}
	return FALSE;
}

/* initialization data of ATL's web process extension (src/webkit-extension): the user agent the
 * app set where WebKit refuses it, and the domain filter's settings (docs/domain-filter.md), so web
 * processes check WebView requests like the app's own lookups */
static GVariant *extension_data(const char *user_agent)
{
	GVariantBuilder builder;
	g_variant_builder_init(&builder, G_VARIANT_TYPE_VARDICT);
	g_variant_builder_add(&builder, "{sv}", "user-agent", g_variant_new_string(user_agent ? user_agent : ""));
	const char *const settings[][2] = {
		{"domain-filter", "ATL_DOMAIN_FILTER"},
		{"domain-rules", "ATL_DOMAIN_RULES"},
		{"domain-rules-all", "ATL_DOMAIN_RULES_ALL"},
		{"domain-list", "ATL_DOMAIN_LIST"},
	};
	for (size_t i = 0; i < G_N_ELEMENTS(settings); i++) {
		const char *value = getenv(settings[i][1]);
		if (value)
			g_variant_builder_add(&builder, "{sv}", settings[i][0], g_variant_new_string(value));
	}
	return g_variant_builder_end(&builder);
}

/* a host a page requested, sent once per web process by the extension: written to the app's
 * server log by the main executable (src/main-executable/domain_hooks.c) */
static gboolean web_view_user_message(WebKitWebView *webview, WebKitUserMessage *message, gpointer data)
{
	if (g_strcmp0(webkit_user_message_get_name(message), "atl-domain"))
		return FALSE;
	static int (*note)(const char *host);
	if (!note)
		note = dlsym(RTLD_DEFAULT, "atl_domain_filter_note");
	GVariant *parameters = webkit_user_message_get_parameters(message);
	if (note && parameters && g_variant_is_of_type(parameters, G_VARIANT_TYPE_STRING))
		note(g_variant_get_string(parameters, NULL));
	return TRUE;
}

/* many apps use webview just for fingerprinting or displaying ads, which seems like a waste of
 * resources even if we deal with fingerprinting and ads in some other way in the future. So the
 * widget of a WebView is an empty box, and the web view goes into it when the first page is loaded.
 */
static WebKitWebView *get_web_view(GtkWidget *box, gboolean javascript_enabled)
{
	if (getenv("ATL_UGLY_DISABLE_WEBVIEW"))
		return NULL;

	GtkWidget *webview = gtk_widget_get_first_child(box);
	if (!webview) {
		WrapperWidget *wrapper = WRAPPER_WIDGET(gtk_widget_get_parent(box));
		webview = webkit_web_view_new();
		gtk_widget_set_hexpand(webview, TRUE);
		gtk_widget_set_vexpand(webview, TRUE);
		gtk_box_append(GTK_BOX(box), webview);
		static gboolean uri_scheme_registered = FALSE;
		if (!uri_scheme_registered) {
			webkit_web_context_register_uri_scheme(webkit_web_view_get_context(WEBKIT_WEB_VIEW(webview)), "android-asset", asset_uri_scheme_request_cb, NULL, NULL);
			webkit_web_context_register_uri_scheme(webkit_web_view_get_context(WEBKIT_WEB_VIEW(webview)), "atl-bridge", bridge_uri_scheme_request_cb, NULL, NULL);
			WebKitSecurityManager *security_manager = webkit_web_context_get_security_manager(webkit_web_view_get_context(WEBKIT_WEB_VIEW(webview)));
			webkit_security_manager_register_uri_scheme_as_cors_enabled(security_manager, "atl-bridge");
			webkit_security_manager_register_uri_scheme_as_secure(security_manager, "atl-bridge");
			webkit_web_context_set_web_process_extensions_directory(webkit_web_view_get_context(WEBKIT_WEB_VIEW(webview)), ATL_WEBKIT_EXTENSION_DIR);
			webkit_web_context_set_web_process_extensions_initialization_user_data(webkit_web_view_get_context(WEBKIT_WEB_VIEW(webview)), extension_data(NULL));
			uri_scheme_registered = TRUE;
		}
		/* debugging: the page's console.log and errors on stdout */
		if (getenv("ATL_WEBVIEW_CONSOLE"))
			webkit_settings_set_enable_write_console_messages_to_stdout(webkit_web_view_get_settings(WEBKIT_WEB_VIEW(webview)), TRUE);
		WebKitUserContentManager *manager = webkit_web_view_get_user_content_manager(WEBKIT_WEB_VIEW(webview));
		g_signal_connect(manager, "script-message-received::atlBridge", G_CALLBACK(bridge_message_cb), wrapper);
		webkit_user_content_manager_register_script_message_handler(manager, "atlBridge", NULL);
		g_signal_connect(webview, "load-changed", G_CALLBACK(web_view_load_changed), wrapper);
		g_signal_connect(webview, "user-message-received", G_CALLBACK(web_view_user_message), NULL);
		g_signal_connect(webview, "decide-policy", G_CALLBACK(decide_policy), wrapper);
		g_signal_connect(webview, "notify::uri", G_CALLBACK(web_view_uri_changed), wrapper);
	}
	/* scripts of the page; the ones we evaluate ourselves still run */
	webkit_settings_set_enable_javascript_markup(webkit_web_view_get_settings(WEBKIT_WEB_VIEW(webview)), javascript_enabled);
	return WEBKIT_WEB_VIEW(webview);
}

JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1loadUrl(JNIEnv *env, jobject this, jlong widget_ptr, jstring url, jboolean javascript_enabled, jobjectArray headers)
{
	WebKitWebView *webview = get_web_view(_PTR(widget_ptr), javascript_enabled);
	if (!webview)
		return;

	WebKitURIRequest *request = webkit_uri_request_new(_CSTRING(url));
	/* headers: name and value alternating */
	SoupMessageHeaders *http_headers = webkit_uri_request_get_http_headers(request);
	int n = headers ? (*env)->GetArrayLength(env, headers) : 0;
	for (int i = 0; http_headers && i + 1 < n; i += 2) {
		jstring name = (*env)->GetObjectArrayElement(env, headers, i);
		jstring value = (*env)->GetObjectArrayElement(env, headers, i + 1);
		if (name && value)
			soup_message_headers_replace(http_headers, _CSTRING(name), _CSTRING(value));
		(*env)->DeleteLocalRef(env, name);
		(*env)->DeleteLocalRef(env, value);
	}
	if (!atl_cookies_defer_load(webview, request))
		webkit_web_view_load_request(webview, request);
	g_object_unref(request);
}

JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1loadDataWithBaseURL(JNIEnv *env, jobject this, jlong widget_ptr, jstring base_url, jstring data_jstr, jstring mime_type, jstring encoding, jboolean javascript_enabled)
{
	WebKitWebView *webview = get_web_view(_PTR(widget_ptr), javascript_enabled);
	if (!webview)
		return;

	jsize data_len = (*env)->GetStringUTFLength(env, data_jstr);
	jsize data_jlen = (*env)->GetStringLength(env, data_jstr);
	char *data = malloc(data_len + 1); // + 1 for NUL
	(*env)->GetStringUTFRegion(env, data_jstr, 0, data_jlen, data);
	webkit_web_view_load_bytes(webview, g_bytes_new(data, data_len), mime_type ? _CSTRING(mime_type) : "text/html", encoding ? _CSTRING(encoding) : NULL, base_url ? _CSTRING(base_url) : NULL);
}

JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1setUserScript(JNIEnv *env, jobject this, jlong widget_ptr, jstring script, jboolean javascript_enabled)
{
	WebKitWebView *webview = get_web_view(_PTR(widget_ptr), javascript_enabled);
	if (!webview)
		return;

	WebKitUserContentManager *manager = webkit_web_view_get_user_content_manager(webview);
	WebKitUserScript *user_script = webkit_user_script_new(_CSTRING(script), WEBKIT_USER_CONTENT_INJECT_ALL_FRAMES, WEBKIT_USER_SCRIPT_INJECT_AT_DOCUMENT_START, NULL, NULL);
	webkit_user_content_manager_remove_all_scripts(manager);
	webkit_user_content_manager_add_script(manager, user_script);
	webkit_user_script_unref(user_script);
}

/* WebKit's check of a user agent (isValidUserAgentHeaderValue, RFC 9110):
 * product *( RWS ( product / comment ) ), product = token [ "/" token ] */
static gboolean is_token_char(char c)
{
	return g_ascii_isalnum(c) || (c && strchr("!#$%&'*+-.^_`|~", c));
}

static gboolean skip_token(const char **p)
{
	const char *start = *p;
	while (is_token_char(**p))
		(*p)++;
	return *p != start;
}

static gboolean skip_comment(const char **p)
{
	int depth = 0;
	do {
		char c = **p;
		if (!c)
			return FALSE;
		(*p)++;
		if (c == '(')
			depth++;
		else if (c == ')')
			depth--;
		else if (c == '\\') {
			if (!**p)
				return FALSE;
			(*p)++;
		}
	} while (depth > 0);
	return TRUE;
}

static gboolean skip_product(const char **p)
{
	if (!skip_token(p))
		return FALSE;
	if (**p == '/') {
		(*p)++;
		return skip_token(p);
	}
	return TRUE;
}

static gboolean user_agent_valid_for_webkit(const char *user_agent)
{
	const char *p = user_agent;
	if (!skip_product(&p))
		return FALSE;
	while (*p) {
		const char *before = p;
		while (*p == ' ' || *p == '\t')
			p++;
		if (p == before)
			return FALSE;
		if (*p == '(' ? !skip_comment(&p) : !skip_product(&p))
			return FALSE;
	}
	return TRUE;
}

/* the user agent the app set: in WebKit's settings where WebKit takes it, else through
 * ATL's web process extension (src/webkit-extension), which sets the header of each
 * request; per page by a message, and for web processes started later, which the
 * message may not reach, as the extension's initialization data */
static void set_user_agent(WebKitWebView *webview, const char *user_agent)
{
	gboolean valid = !user_agent || !*user_agent || user_agent_valid_for_webkit(user_agent);
	if (valid)
		webkit_settings_set_user_agent(webkit_web_view_get_settings(webview), user_agent);
	const char *for_extension = valid ? "" : user_agent;
	webkit_web_context_set_web_process_extensions_initialization_user_data(webkit_web_view_get_context(webview), extension_data(for_extension));
	webkit_web_view_send_message_to_page(webview, webkit_user_message_new("atl-user-agent", g_variant_new_string(for_extension)), NULL, NULL, NULL);
}

JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1setUserAgent(JNIEnv *env, jobject this, jlong widget_ptr, jstring user_agent, jboolean javascript_enabled)
{
	WebKitWebView *webview = get_web_view(_PTR(widget_ptr), javascript_enabled);
	if (!webview)
		return;

	set_user_agent(webview, user_agent ? _CSTRING(user_agent) : NULL);
}

JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1evaluateJavascript(JNIEnv *env, jobject this, jlong widget_ptr, jstring script, jobject callback, jboolean javascript_enabled)
{
	WebKitWebView *webview = get_web_view(_PTR(widget_ptr), javascript_enabled);
	if (!webview)
		return;

	webkit_web_view_evaluate_javascript(webview, _CSTRING(script), -1, NULL, NULL, NULL, evaluate_cb, callback ? (*env)->NewGlobalRef(env, callback) : NULL);
}

/* LocaleList.toLanguageTags() of the app ("de-DE,en"): WebKit's Accept-Language header and
 * navigator.language(s), as Android's WebView takes them from the app's locales */
JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1setPreferredLanguages(JNIEnv *env, jclass class, jstring tags_jstr)
{
	if (!tags_jstr)
		return;
	const char *tags = (*env)->GetStringUTFChars(env, tags_jstr, NULL);
	char **languages = g_strsplit(tags, ",", -1);
	(*env)->ReleaseStringUTFChars(env, tags_jstr, tags);
	if (languages[0] && languages[0][0])
		webkit_web_context_set_preferred_languages(webkit_web_context_get_default(), (const char *const *)languages);
	g_strfreev(languages);
}

/* the WebKitWebView itself takes GTK's focus (keys, the input method); FALSE before it exists */
JNIEXPORT jboolean JNICALL Java_android_webkit_WebView_native_1grabFocus(JNIEnv *env, jobject this, jlong widget_ptr)
{
	GtkWidget *webview = gtk_widget_get_first_child(GTK_WIDGET(_PTR(widget_ptr)));
	if (!webview || !WEBKIT_IS_WEB_VIEW(webview))
		return FALSE;
	return gtk_widget_grab_focus(webview);
}

JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1updateContentHeight(JNIEnv *env, jobject this, jlong widget_ptr)
{
	GtkWidget *box = _PTR(widget_ptr);
	GtkWidget *webview = gtk_widget_get_first_child(box);
	if (webview && !webkit_web_view_is_loading(WEBKIT_WEB_VIEW(webview)))
		update_content_height(WEBKIT_WEB_VIEW(webview), WRAPPER_WIDGET(gtk_widget_get_parent(box)));
}

/* the WebKitWebView only exists after the first load */
static WebKitWebView *existing_web_view(jlong widget_ptr)
{
	GtkWidget *webview = gtk_widget_get_first_child(GTK_WIDGET(_PTR(widget_ptr)));
	return webview ? WEBKIT_WEB_VIEW(webview) : NULL;
}

JNIEXPORT jboolean JNICALL Java_android_webkit_WebView_native_1canGoBackOrForward(JNIEnv *env, jobject this, jlong widget_ptr, jint steps)
{
	WebKitWebView *webview = existing_web_view(widget_ptr);
	if (!webview)
		return false;
	WebKitBackForwardList *list = webkit_web_view_get_back_forward_list(webview);
	return webkit_back_forward_list_get_nth_item(list, steps) != NULL;
}

JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1goBackOrForward(JNIEnv *env, jobject this, jlong widget_ptr, jint steps)
{
	WebKitWebView *webview = existing_web_view(widget_ptr);
	if (!webview)
		return;
	WebKitBackForwardList *list = webkit_web_view_get_back_forward_list(webview);
	WebKitBackForwardListItem *item = webkit_back_forward_list_get_nth_item(list, steps);
	if (item)
		webkit_web_view_go_to_back_forward_list_item(webview, item);
}

/* for the next requests of the page and the next load; WebView.java loads a page that is
 * loading again. Without a web view yet, the next load sets it (native_setUserAgent) */
JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1changeUserAgent(JNIEnv *env, jobject this, jlong widget_ptr, jstring user_agent)
{
	WebKitWebView *webview = existing_web_view(widget_ptr);
	if (!webview)
		return;
	set_user_agent(webview, user_agent ? _CSTRING(user_agent) : NULL);
}

JNIEXPORT void JNICALL Java_android_webkit_WebView_native_1reload(JNIEnv *env, jobject this, jlong widget_ptr)
{
	WebKitWebView *webview = existing_web_view(widget_ptr);
	if (webview)
		webkit_web_view_reload(webview);
}

JNIEXPORT jstring JNICALL Java_android_webkit_WebView_native_1getUrl(JNIEnv *env, jobject this, jlong widget_ptr)
{
	WebKitWebView *webview = existing_web_view(widget_ptr);
	const char *uri = webview ? webkit_web_view_get_uri(webview) : NULL;
	return uri ? _JSTRING(uri) : NULL;
}

JNIEXPORT jstring JNICALL Java_android_webkit_WebView_native_1getTitle(JNIEnv *env, jobject this, jlong widget_ptr)
{
	WebKitWebView *webview = existing_web_view(widget_ptr);
	const char *title = webview ? webkit_web_view_get_title(webview) : NULL;
	return title ? _JSTRING(title) : NULL;
}

JNIEXPORT jint JNICALL Java_android_webkit_WebView_native_1getProgress(JNIEnv *env, jobject this, jlong widget_ptr)
{
	WebKitWebView *webview = existing_web_view(widget_ptr);
	return webview ? (jint)(webkit_web_view_get_estimated_load_progress(webview) * 100) : 0;
}
