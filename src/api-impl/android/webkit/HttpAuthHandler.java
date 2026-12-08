package android.webkit;

import android.os.Handler;

/**
 * Answers an HTTP authentication request (WebViewClient.onReceivedHttpAuthRequest).
 * ATL's WebView asks no such questions yet; cancel and proceed do nothing.
 */
public class HttpAuthHandler extends Handler {
	public boolean useHttpAuthUsernamePassword() {
		return false;
	}

	public void cancel() {}

	public void proceed(String username, String password) {}
}
