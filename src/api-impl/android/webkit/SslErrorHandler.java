package android.webkit;

import android.os.Handler;

/**
 * Answers a TLS certificate error (WebViewClient.onReceivedSslError). ATL's
 * WebView does not ask: WebKitGTK refuses invalid certificates itself.
 */
public class SslErrorHandler extends Handler {
	public void proceed() {}

	public void cancel() {}
}
