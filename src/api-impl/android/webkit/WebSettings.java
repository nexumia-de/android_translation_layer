package android.webkit;

public class WebSettings {

	private boolean javaScriptEnabled = false;

	public static enum LayoutAlgorithm {
		NORMAL,
		NARROW_COLUMNS,
	}

	public static enum RenderPriority {
		HIGH,
	}

	/* set by the app, null for the default */
	private String userAgent;

	/* QUIRK: Android's WebView reports "Mozilla/5.0 (Linux; Android <release>; <model>
	 * Build/<id>; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/<version>
	 * Mobile Safari/537.36" (Chrome for developers, "User-Agent reduction" and the WebView
	 * documentation). Apps append their name to it and web sites look for "Android" and
	 * "Mobile" in it. Same form here, with the engine WebKitGTK really is and no Chrome token. */
	public static String getDefaultUserAgent(android.content.Context context) {
		StringBuilder agent = new StringBuilder("Mozilla/5.0 (Linux; Android ");
		String release = android.os.Build.VERSION.RELEASE;
		agent.append(release != null && !release.isEmpty() ? release : "1.0");
		String model = android.os.Build.MODEL;
		if (model != null && !model.isEmpty() && !android.os.Build.UNKNOWN.equals(model))
			agent.append("; ").append(model);
		String id = android.os.Build.ID;
		if (id != null && !id.isEmpty() && !android.os.Build.UNKNOWN.equals(id))
			agent.append(" Build/").append(id);
		agent.append("; wv) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/4.0 Mobile Safari/605.1.15");
		return agent.toString();
	}

	public String getUserAgentString() {
		return userAgent != null ? userAgent : getDefaultUserAgent(null);
	}

	/* the WebView these settings belong to */
	WebView webView;
	private boolean userAgentSet;

	/* null or empty: back to the default, as on Android. Since Android 4.4 a change while a
	 * page loads starts loading it again (WebSettings.setUserAgentString); react-native-webview
	 * sets the user agent after the source it loads. */
	public void setUserAgentString(String userAgentString) {
		String value = userAgentString == null || userAgentString.isEmpty() ? null : userAgentString;
		boolean changed = !userAgentSet || (value == null ? userAgent != null : !value.equals(userAgent));
		userAgent = value;
		userAgentSet = true;
		if (changed && webView != null)
			webView.userAgentChanged();
	}

	/* whether the app ever set a user agent: until then WebKit keeps its own */
	boolean isUserAgentSetByApp() {
		return userAgentSet;
	}

	/* the user agent the app set, null for the default */
	String getUserAgentSetByApp() {
		return userAgent;
	}

	public void setDefaultTextEncodingName(String encoding) {}

	public void setSupportMultipleWindows(boolean supportMultipleWindows) {}

	public void setJavaScriptEnabled(boolean javaScriptEnabled) {
		this.javaScriptEnabled = javaScriptEnabled;
	}

	public boolean getJavaScriptEnabled() {
		return javaScriptEnabled;
	}

	public void setSavePassword(boolean savePassword) {}

	public void setGeolocationEnabled(boolean enabled) {}

	public void setCacheMode(int dummy) {}

	public void setLayoutAlgorithm(LayoutAlgorithm layoutAlgorithm) {}

	public void setAllowFileAccess(boolean allowFileAccess) {}

	public void setBuiltInZoomControls(boolean builtInZoomControls) {}

	public void setDisplayZoomControls(boolean displayZoomControls) {}

	public void setLoadsImagesAutomatically(boolean loadsImagesAutomatically) {}

	public void setSupportZoom(boolean supportZoom) {}

	public void setUseWideViewPort(boolean useWideViewPort) {}

	public void setTextZoom(int textZoom) {}

	public void setAppCacheEnabled(boolean enabled) {}

	public void setAppCachePath(String path) {}

	public void setLoadWithOverviewMode(boolean overview) {}

	public void setRenderPriority(RenderPriority priority) {}

	public void setBlockNetworkLoads(boolean block) {}

	public void setMixedContentMode(int mode) {}

	public void setBlockNetworkImage(boolean block) {}

	public void setDomStorageEnabled(boolean flag) {}

	public void setMediaPlaybackRequiresUserGesture(boolean require) {}

	public void setJavaScriptCanOpenWindowsAutomatically(boolean flag) {}

	public void setAppCacheMaxSize(long size) {}

	public void setDatabaseEnabled(boolean enabled) {}

	public void setDatabasePath(String path) {}

	public void setAllowUniversalAccessFromFileURLs(boolean allow) {}

	public void setGeolocationDatabasePath(String path) {}

	public void setSaveFormData(boolean save) {}

	public void setAllowContentAccess(boolean allow) {}

	public void setAllowFileAccessFromFileURLs(boolean allow) {}

	/* WebKitGTK has no Safe Browsing; Android also reports false when
	 * Safe Browsing is unavailable */
	public void setSafeBrowsingEnabled(boolean enabled) {}

	public boolean getSafeBrowsingEnabled() {
		return false;
	}

	public static final int FORCE_DARK_OFF = 0;
	public static final int FORCE_DARK_AUTO = 1;
	public static final int FORCE_DARK_ON = 2;

	private int forceDark = FORCE_DARK_AUTO;
	private int minimumFontSize = 8;

	/* kept for the app; WebKitGTK follows the page's color-scheme */
	public void setForceDark(int forceDark) {
		this.forceDark = forceDark;
	}

	public int getForceDark() {
		return forceDark;
	}

	/* kept for the app; not passed to WebKitGTK yet */
	public void setMinimumFontSize(int size) {
		minimumFontSize = Math.max(1, Math.min(size, 72));
	}

	public int getMinimumFontSize() {
		return minimumFontSize;
	}
}
