package android.webkit;

/**
 * An error while loading a resource (WebViewClient.onReceivedError).
 */
public abstract class WebResourceError {
	public abstract int getErrorCode();

	public abstract CharSequence getDescription();
}
