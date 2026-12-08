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

	public static String getDefaultUserAgent(android.content.Context context) {
		return "GDPR VIOLATION";
	}

	public String getUserAgentString() {
		return "GDPR VIOLATION";
	}

	public void setUserAgentString(String userAgentString) {}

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
