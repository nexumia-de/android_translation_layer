package android.webkit;

/**
 * Why a WebView's renderer process ended (WebViewClient.onRenderProcessGone).
 */
public abstract class RenderProcessGoneDetail {
	public abstract boolean didCrash();

	public abstract int rendererPriorityAtExit();
}
