package android.webkit;

import android.atl.annotation.Export;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Rect;
import android.net.Uri;
import android.os.LocaleList;
import android.util.AttributeSet;
import android.util.Base64;
import android.view.MotionEvent;
import android.view.ViewGroup;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class WebView extends ViewGroup {

	private WebViewClient webViewClient;
	private final WebSettings settings = new WebSettings();

	/* the document height WebKitGTK reports, in CSS pixels as on Android */
	public int getContentHeight() {
		return contentHeight;
	}
	private int contentHeight;

	public WebView(Context context) {
		this(context, null);
	}

	public WebView(Context context, AttributeSet attrs) {
		this(context, attrs, 0);
	}

	public WebView(Context context, AttributeSet attrs, int defStyleAttr) {
		super(context, attrs, defStyleAttr);
		settings.webView = this;
	}

	/* WebKit is loaded with the first page, not with the class: many apps
	 * create a WebView only for its user agent or for ads. Until then no
	 * WebKitWebView exists, so the methods that act on one return early. */
	private static boolean webkitLoaded;

	private static void loadWebKit() {
		if (!webkitLoaded) {
			/* With WebKit's DMA-BUF renderer the page stays black on the phone's GPU (FAIRTIQ's
			 * hCaptcha challenge; headless too with a GLES compositor); its fallback renderer
			 * shows it. Before WebKit starts its processes; a value set by the user wins. */
			try {
				android.system.Os.setenv("WEBKIT_DISABLE_DMABUF_RENDERER", "1", false);
			} catch (android.system.ErrnoException e) {
				e.printStackTrace();
			}
			System.loadLibrary("translation_layer_webkit");
			webkitLoaded = true;
			/* Accept-Language and navigator.language(s) from the app's locales, as Android's
			 * WebView does; WebKit would take them from the environment, where ATL has
			 * LC_ALL=C.UTF-8 (navigator.language was "C") */
			native_setPreferredLanguages(LocaleList.getDefault().toLanguageTags());
			/* the cookies the app set so far, before the first page */
			CookieManager.attachWebKit();
		}
	}

	/* keys and the input method go to the widget that has GTK's focus: the WebKitWebView, not
	 * the box around it. Without it the page's focused field got no typing (Doctolib's search:
	 * the field was document.activeElement, document.hasFocus() false). */
	@Override
	public boolean requestFocus(int direction, Rect previouslyFocusedRect) {
		if (webkitLoaded && isEnabled() && isFocusable() && getVisibility() == VISIBLE && native_grabFocus(widget))
			return true;
		return super.requestFocus(direction, previouslyFocusedRect);
	}

	@Override
	public boolean isFocused() {
		return hasFocus();
	}

	@Override
	public boolean onTouchEvent(MotionEvent event) {
		/* a touched WebView takes the focus, as on Android, so the page's fields get keys */
		if (event.getActionMasked() == MotionEvent.ACTION_DOWN && webkitLoaded && !hasFocus())
			requestFocus();
		if (event.getActionMasked() == MotionEvent.ACTION_DOWN)
			coveredGesture = webkitLoaded && isCoveredForGtk(event.getX(), event.getY());
		if (!coveredGesture)
			return native_gtkEventPropagation();
		dispatchCoveredTouch(event);
		return true;
	}

	/* GTK gives the WebKitWebView no events while a later sibling of it or of a parent covers
	 * the point (React Native apps keep full screen portal and keyboard views above their
	 * screens; Doctolib's home page could not be tapped). The touch then goes to the page from
	 * here: a tap as pointer and mouse events with a click on the element at that point, a
	 * drag as scrolling. Pages see these events as untrusted (isTrusted false). */
	private boolean coveredGesture;
	private float coveredDownX, coveredDownY, coveredLastX, coveredLastY;
	private boolean coveredDragging;

	private void dispatchCoveredTouch(MotionEvent event) {
		/* CSS pixels per view pixel, from the page (1 / density, see docs/hidpi.md) */
		String k = "(innerWidth/" + Math.max(1, getWidth()) + ")";
		float x = event.getX(), y = event.getY();
		switch (event.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				coveredDownX = coveredLastX = x;
				coveredDownY = coveredLastY = y;
				coveredDragging = false;
				break;
			case MotionEvent.ACTION_MOVE:
				if (!coveredDragging && Math.hypot(x - coveredDownX, y - coveredDownY) > android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop())
					coveredDragging = true;
				if (coveredDragging) {
					/* the nearest element under the finger that scrolls, else the window: pages
					 * often scroll a container (Doctolib's home page) */
					evaluateJavascript("(function(x,y,dx,dy){var e=document.elementFromPoint(x,y);"
					    + "for(;e&&e!==document.documentElement&&e!==document.body;e=e.parentElement){var s=getComputedStyle(e);"
					    + "if((/(auto|scroll)/.test(s.overflowY)&&e.scrollHeight>e.clientHeight)||(/(auto|scroll)/.test(s.overflowX)&&e.scrollWidth>e.clientWidth)){e.scrollBy(dx,dy);return}}"
					    + "window.scrollBy(dx,dy)})(" + coveredDownX + "*" + k + "," + coveredDownY + "*" + k + "," + (coveredLastX - x) + "*" + k + "," + (coveredLastY - y) + "*" + k + ")", null);
					coveredLastX = x;
					coveredLastY = y;
				}
				break;
			case MotionEvent.ACTION_UP:
				if (!coveredDragging) {
					requestFocus();
					evaluateJavascript("(function(x,y){var e=document.elementFromPoint(x,y);if(!e)return;"
					    + "var o={bubbles:true,cancelable:true,composed:true,view:window,clientX:x,clientY:y,button:0,pointerId:1,pointerType:'touch',isPrimary:true};"
					    + "function p(t){if(window.PointerEvent)e.dispatchEvent(new PointerEvent(t,o))}"
					    + "p('pointerdown');e.dispatchEvent(new MouseEvent('mousedown',o));"
					    + "if(e.focus)e.focus();"
					    + "p('pointerup');e.dispatchEvent(new MouseEvent('mouseup',o));e.dispatchEvent(new MouseEvent('click',o))"
					    + "})(" + x + "*" + k + "," + y + "*" + k + ")", null);
				}
				coveredGesture = false;
				break;
			case MotionEvent.ACTION_CANCEL:
				coveredGesture = false;
				break;
		}
	}

	public WebSettings getSettings() {
		return settings;
	}

	private WebChromeClient webChromeClient;
	private boolean ownLoadPending;
	/* the app's load that has not finished yet, to start again with a new user agent */
	private Runnable lastLoad;
	private final HashMap<String, Object> javascriptInterfaces = new HashMap<>();
	/* ATL's own calls through the bridge, not visible to the page as an object */
	private static final String BRIDGE_INTERNAL = "atl-internal";

	public void setDownloadListener(DownloadListener downloadListener) {}

	public void setScrollBarStyle(int scrollBarStyle) {}

	public void setWebViewClient(WebViewClient webViewClient) {
		this.webViewClient = webViewClient;
	}

	// to be used by native code
	@Export
	void internalLoadChanged(int loadState, String url) {
		if (loadState == /*WEBKIT_LOAD_STARTED*/ 0) {
			if (webViewClient != null)
				webViewClient.onPageStarted(this, url, null);
			// Android reports some progress right away, too
			if (webChromeClient != null)
				webChromeClient.onProgressChanged(this, 10);
		} else if (loadState == /*WEBKIT_LOAD_FINISHED*/ 3) {
			lastLoad = null;
			if (webChromeClient != null)
				webChromeClient.onProgressChanged(this, 100);
			if (webViewClient != null)
				webViewClient.onPageFinished(this, url);
		}
	}

	@Export
	boolean internalShouldOverrideUrlLoading(String url, boolean isRedirect, boolean hasGesture, String method) {
		// on Android the app's own loadUrl/loadData does not reach the client
		if (ownLoadPending || url.startsWith("about:")) {
			ownLoadPending = false;
			return false;
		}
		if (webViewClient != null)
			return webViewClient.shouldOverrideUrlLoading(this, new NavigationRequest(url, isRedirect, hasGesture, method));
		else
			return false;
	}

	private static class NavigationRequest implements WebResourceRequest {
		private final Uri url;
		private final boolean isRedirect;
		private final boolean hasGesture;
		private final String method;

		NavigationRequest(String url, boolean isRedirect, boolean hasGesture, String method) {
			this.url = Uri.parse(url);
			this.isRedirect = isRedirect;
			this.hasGesture = hasGesture;
			this.method = method != null ? method : "GET";
		}

		public Uri getUrl() { return url; }
		public boolean isForMainFrame() { return true; }
		public boolean isRedirect() { return isRedirect; }
		public boolean hasGesture() { return hasGesture; }
		public String getMethod() { return method; }
		public java.util.Map<String, String> getRequestHeaders() { return new java.util.HashMap<>(); }
	}

	// to be used by native code
	@Export
	void internalContentHeightChanged(int height) {
		// the page script reports changes itself (updateBridgeScript); the one-off measure after loading would undo it
		if (heightFromPage)
			return;
		setContentHeight(height);
	}

	private boolean heightFromPage;

	private void setContentHeight(int height) {
		if (height != contentHeight) {
			contentHeight = height;
			requestLayout();
		}
	}

	// wrap_content means the height of the page, as on Android: CSS pixels are dp
	@Override
	protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
		int height = (int)Math.ceil(contentHeight * getResources().getDisplayMetrics().density);
		setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), widthMeasureSpec), resolveSize(height, heightMeasureSpec));
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldw, int oldh) {
		super.onSizeChanged(w, h, oldw, oldh);
		if (w != oldw && webkitLoaded)
			native_updateContentHeight(widget);
	}

	public void setVerticalScrollBarEnabled(boolean enabled) {}
	public void setVerticalScrollbarOverlay(boolean overlay) {}
	public void setInitialScale(int scaleInPercent) {}

	public void addJavascriptInterface(Object object, String name) {
		// HACK: directly call onRenderingDone for OctoDroid, as the javascript interface is not implemented yet
		if (object.getClass().getName().startsWith("com.gh4a") && "NativeClient".equals(name)) {
			try {
				object.getClass().getMethod("onRenderingDone").invoke(object);
			} catch (ReflectiveOperationException e) {
				e.printStackTrace();
			}
		}
		javascriptInterfaces.put(name, object);
	}

	public void setWebChromeClient(WebChromeClient webChromeClient) {
		this.webChromeClient = webChromeClient;
	}

	public void removeAllViews() {}

	public void destroy() {}

	public void loadDataWithBaseURL(final String baseUrl, final String data, final String mimeType, final String encoding, final String historyUrl) {
		lastLoad = new Runnable() {
			public void run() {
				loadDataWithBaseURLInternal(baseUrl, data, mimeType, encoding);
			}
		};
		lastLoad.run();
	}

	private void loadDataWithBaseURLInternal(String baseUrl, String data, String mimeType, String encoding) {
		if ("base64".equals(encoding)) {
			data = new String(Base64.decode(data, 0));
			encoding = "UTF-8";
		}
		if (mimeType != null && mimeType.contains(";")) {
			mimeType = mimeType.substring(0, mimeType.indexOf(";"));
		}
		// webkit doesn't allow overwriting the file:// uri scheme. So we replace it with the android-asset:// scheme
		data = data.replace("file:///android_asset/", "android-asset:///assets/");
		ownLoadPending = true;
		loadWebKit();
		updateBridgeScript();
		updateUserAgent();
		native_loadDataWithBaseURL(widget, baseUrl, data, mimeType, encoding, settings.getJavaScriptEnabled());
	}

	public void loadUrl(String url) {
		loadUrl(url, null);
	}

	public void loadUrl(final String url, final java.util.Map<String, String> additionalHttpHeaders) {
		if (url.startsWith("javascript:")) {
			evaluateJavascript(url.substring("javascript:".length()), null);
			return;
		}
		lastLoad = new Runnable() {
			public void run() {
				loadUrlInternal(url, additionalHttpHeaders);
			}
		};
		lastLoad.run();
	}

	private void loadUrlInternal(String url, java.util.Map<String, String> additionalHttpHeaders) {
		// webkit doesn't allow overwriting the file:// uri scheme. So we replace it with the android-asset:// scheme
		url = url.replace("file:///android_asset/", "android-asset:///assets/");
		ownLoadPending = true;
		loadWebKit();
		updateBridgeScript();
		updateUserAgent();
		String[] headers = null;
		if (additionalHttpHeaders != null && !additionalHttpHeaders.isEmpty()) {
			headers = new String[additionalHttpHeaders.size() * 2];
			int i = 0;
			for (java.util.Map.Entry<String, String> header : additionalHttpHeaders.entrySet()) {
				headers[i++] = header.getKey();
				headers[i++] = header.getValue();
			}
		}
		native_loadUrl(widget, url, settings.getJavaScriptEnabled(), headers);
	}

	public void stopLoading() {}

	public boolean canGoBack() {
		return webkitLoaded && native_canGoBackOrForward(widget, -1);
	}

	public void goBack() {
		if (webkitLoaded)
			native_goBackOrForward(widget, -1);
	}

	public boolean canGoForward() {
		return webkitLoaded && native_canGoBackOrForward(widget, 1);
	}

	public void goForward() {
		if (webkitLoaded)
			native_goBackOrForward(widget, 1);
	}

	public boolean canGoBackOrForward(int steps) {
		return webkitLoaded && native_canGoBackOrForward(widget, steps);
	}

	public void goBackOrForward(int steps) {
		if (webkitLoaded)
			native_goBackOrForward(widget, steps);
	}

	public void reload() {
		if (webkitLoaded)
			native_reload(widget);
	}

	public String getUrl() {
		return webkitLoaded ? native_getUrl(widget) : null;
	}

	private native String native_getTitle(long widget);
	private native int native_getProgress(long widget);

	public String getTitle() {
		return webkitLoaded ? native_getTitle(widget) : null;
	}

	/**
	 * The progress of the current page, 0 to 100.
	 */
	public int getProgress() {
		return webkitLoaded ? native_getProgress(widget) : 0;
	}

	public WebChromeClient getWebChromeClient() {
		return webChromeClient;
	}

	public WebViewClient getWebViewClient() {
		return webViewClient;
	}

	/* the class loader of the WebView implementation; ATL's is the framework's */
	public static ClassLoader getWebViewClassLoader() {
		return WebView.class.getClassLoader();
	}

	/**
	 * Loads the URL with postData as a POST request. ATL loads it with GET:
	 * WebKitGTK has no POST for loading a page.
	 */
	public void postUrl(String url, byte[] postData) {
		loadUrl(url);
	}

	/**
	 * Transfers a WebView to another thread for a new window (onCreateWindow).
	 */
	public class WebViewTransport {
		private WebView webview;

		public synchronized void setWebView(WebView webview) {
			this.webview = webview;
		}

		public synchronized WebView getWebView() {
			return webview;
		}
	}

	// to be used by native code
	@Export
	AssetManager internalGetAssetManager() {
		return getContext().getResources().getAssets();
	}

	public void onPause() {}

	public void onResume() {}

	public boolean isPaused() {
		return false;
	}

	public void resumeTimers() {}

	public void loadData(String data, String mimeType, String encoding) {
		loadDataWithBaseURL("about:blank", data, mimeType, encoding, "about:blank");
	}

	public void evaluateJavascript(String script, ValueCallback<String> resultCallback) {
		loadWebKit();
		native_evaluateJavascript(widget, script, resultCallback, settings.getJavaScriptEnabled());
	}

	/* QUIRK: WebKitGTK is not an Android package, but apps read the version without a null check
	 * (Capacitor's Bridge.isMinimumWebViewInstalled refuses one older than Chromium 60). AOSP's
	 * package name with a Chromium version of similar age as WebKitGTK; version code 0, so that
	 * androidx.javascriptengine does not look for its service in the package. */
	public static android.content.pm.PackageInfo getCurrentWebViewPackage() {
		android.content.pm.PackageInfo info = new android.content.pm.PackageInfo();
		info.packageName = "com.android.webview";
		info.versionName = "140.0.0.0";
		return info;
	}

	public static void setWebContentsDebuggingEnabled(boolean enabled) {}

	public void clearFormData() {}

	/* deprecated since API 18 */
	public void clearView() {}

	public void clearHistory() {}

	public void clearMatches() {}

	public void clearSslPreferences() {}

	public void clearCache(boolean includeDiskFiles) {}

	// directly accessed by androidx WebViewGlueCommunicator to get ClassLoader
	private static Object getFactory() {
		return new Object();
	}

	public void removeJavascriptInterface(String name) {
		javascriptInterfaces.remove(name);
	}

	/* WebKit keeps its own user agent until the app sets one; null or empty is Android's default then */
	private void updateUserAgent() {
		if (settings.isUserAgentSetByApp())
			native_setUserAgent(widget, settings.getUserAgentString(), settings.getJavaScriptEnabled());
	}

	/* from WebSettings.setUserAgentString: as on Android (Chromium reloads a page that is
	 * loading when the user agent changes), the app's load that has not finished starts
	 * again; it may not have reached WebKit's loading state yet */
	void userAgentChanged() {
		if (lastLoad != null)
			lastLoad.run();
		else if (webkitLoaded)
			native_changeUserAgent(widget, settings.getUserAgentString());
	}

	/* Android's interfaces answer synchronously, WebKit's script messages only asynchronously,
	 * so a call with a result is a synchronous request to the atl-bridge scheme, see
	 * internalBridgeCall. Methods without a result go through the script message handler
	 * atlBridge instead: a page's Content-Security-Policy (connect-src) refuses the requests,
	 * but not the messages, and Android's interfaces work whatever the page's policy. */
	private void updateBridgeScript() {
		if (!settings.getJavaScriptEnabled()) {
			heightFromPage = false;
			return;
		}
		StringBuilder script = new StringBuilder("(function(){var w=window.webkit,p=w&&w.messageHandlers&&w.messageHandlers.atlBridge;");
		/* the user agent the app set, also where WebKit's setting refused it and ATL's web
		 * process extension sends it (android_webkit_WebView.c) */
		if (settings.isUserAgentSetByApp())
			script.append("try{Object.defineProperty(Navigator.prototype,'userAgent',{get:function(){return ").append(JSONObject.quote(settings.getUserAgentString())).append("},configurable:true})}catch(e){}");
		script.append(""
		    + "function u(n,m,a){return 'atl-bridge:///'+encodeURIComponent(n)+'/'+encodeURIComponent(m)+'?'+encodeURIComponent(JSON.stringify(Array.prototype.slice.call(a)))}"
		    + "function call(n,m,a){var x=new XMLHttpRequest();x.open('GET',u(n,m,a),false);x.send();return JSON.parse(x.responseText)}"
		    + "function post(n,m,a){if(p)p.postMessage(u(n,m,a));else call(n,m,a)}"
		    + "function add(n,m,v){var o=window[n]=window[n]||{};o[m]=v?function(){post(n,m,arguments)}:function(){return call(n,m,arguments)}}");
		for (Map.Entry<String, Object> entry : javascriptInterfaces.entrySet()) {
			/* a name is posted only if no method of that name has a result */
			Map<String, Boolean> voidOnly = new java.util.LinkedHashMap<>();
			for (Method method : entry.getValue().getClass().getMethods()) {
				if (method.getDeclaringClass() != Object.class) {
					boolean isVoid = method.getReturnType() == void.class;
					Boolean known = voidOnly.get(method.getName());
					voidOnly.put(method.getName(), known == null ? isVoid : known && isVoid);
				}
			}
			for (Map.Entry<String, Boolean> name : voidOnly.entrySet())
				script.append("add(").append(JSONObject.quote(entry.getKey())).append(",").append(JSONObject.quote(name.getKey())).append(name.getValue() ? ",1);" : ",0);");
		}
		/* The page height for wrap_content, followed as the page changes, like Android's WebView: the
		 * document's height, or for a page of height:100% (equal to the viewport, 0 while the view is 0
		 * high) the height of its content. hCaptcha's challenge appears long after loading, in such a page. */
		script.append("if(window===window.top){var h=-1,q=0;function r(){q=0;var e=document.documentElement;if(!e)return;"
		    + "var n=Math.ceil(e.getBoundingClientRect().height);if(n<=window.innerHeight)n=Math.max(n,e.scrollHeight);"
		    + "if(n!==h){h=n;post('" + BRIDGE_INTERNAL + "','contentHeight',[n])}}"
		    + "function s(){if(!q)q=setTimeout(r,16)}" // not requestAnimationFrame: WebKit runs no frames while the view is 0 high
		    + "new MutationObserver(s).observe(document,{childList:true,subtree:true,attributes:true,characterData:true});"
		    + "addEventListener('load',s);addEventListener('resize',s)}");
		native_setUserScript(widget, script.append("})()").toString(), settings.getJavaScriptEnabled());
	}

	private static Object convertBridgeArgument(JSONArray args, int index, Class<?> type) throws JSONException {
		if (args.isNull(index))
			return type.isPrimitive() ? (type == boolean.class ? (Object)Boolean.FALSE : (Object)Integer.valueOf(0)) : null;
		if (type == boolean.class || type == Boolean.class)
			return args.getBoolean(index);
		if (type == int.class || type == Integer.class)
			return args.getInt(index);
		if (type == long.class || type == Long.class)
			return args.getLong(index);
		if (type == float.class || type == Float.class)
			return (float)args.getDouble(index);
		if (type == double.class || type == Double.class)
			return args.getDouble(index);
		return args.get(index).toString();
	}

	// to be used by native code
	@Export
	String internalBridgeCall(String uri) {
		try {
			Uri parsed = Uri.parse(uri);
			if (BRIDGE_INTERNAL.equals(parsed.getPathSegments().get(0))) {
				heightFromPage = true;
				setContentHeight(new JSONArray(parsed.getQuery()).getInt(0));
				return "null";
			}
			Object object = javascriptInterfaces.get(parsed.getPathSegments().get(0));
			String methodName = parsed.getPathSegments().get(1);
			JSONArray args = new JSONArray(parsed.getQuery());
			if (object == null)
				return "null";
			for (Method method : object.getClass().getMethods()) {
				Class<?>[] types = method.getParameterTypes();
				if (!method.getName().equals(methodName) || types.length != args.length())
					continue;
				Object[] values = new Object[types.length];
				for (int i = 0; i < types.length; i++)
					values[i] = convertBridgeArgument(args, i, types[i]);
				method.setAccessible(true);
				Object result = method.invoke(object, values);
				return result == null ? "null" : result instanceof String ? JSONObject.quote((String)result) : result.toString();
			}
		} catch (ReflectiveOperationException | JSONException | RuntimeException e) {
			e.printStackTrace();
		}
		return "null";
	}

	// to be used by native code
	@Export
	void internalEvaluateDone(ValueCallback<String> callback, String result) {
		callback.onReceiveValue(result != null ? result : "null");
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);
	private native void native_loadDataWithBaseURL(long widget, String baseUrl, String data, String mimeType, String encoding, boolean javaScriptEnabled);
	private native void native_loadUrl(long widget, String url, boolean javaScriptEnabled, String[] headers);
	private native void native_updateContentHeight(long widget);
	private static native void native_setPreferredLanguages(String languageTags);
	private native boolean native_grabFocus(long widget);
	private native void native_setUserScript(long widget, String script, boolean javaScriptEnabled);
	private native void native_setUserAgent(long widget, String userAgent, boolean javaScriptEnabled);
	private native void native_changeUserAgent(long widget, String userAgent);
	private native void native_evaluateJavascript(long widget, String script, ValueCallback callback, boolean javaScriptEnabled);
	private native boolean native_canGoBackOrForward(long widget, int steps);
	private native void native_goBackOrForward(long widget, int steps);
	private native void native_reload(long widget);
	private native String native_getUrl(long widget);

	@Deprecated
	public interface PictureListener {
		void onNewPicture(WebView view, android.graphics.Picture picture);
	}
}
