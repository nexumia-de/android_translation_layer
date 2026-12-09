package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** An object given to addJavascriptInterface is callable from a page whatever the page's
 * Content-Security-Policy: Doctolib's site (connect-src) sends react-native-webview's
 * ReactNativeWebView.postMessage, and nothing else tells the app the page is ready. */
public class WebViewBridgeTest extends AndroidTestCase {
	public static class Receiver {
		final CountDownLatch received = new CountDownLatch(1);
		volatile String message;

		@JavascriptInterface
		public void postMessage(String message) {
			this.message = message;
			received.countDown();
		}
	}

	private WebView webView;

	public void testInterfaceCallUnderContentSecurityPolicy() throws Exception {
		final Receiver receiver = new Receiver();
		final String page = "<html><head><meta http-equiv=\"Content-Security-Policy\" "
		    + "content=\"default-src 'none'; script-src 'unsafe-inline'; connect-src 'none'\"></head>"
		    + "<body><script>Bridge.postMessage('ready')</script></body></html>";
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				webView = new WebView(getContext());
				webView.getSettings().setJavaScriptEnabled(true);
				webView.addJavascriptInterface(receiver, "Bridge");
				webView.loadDataWithBaseURL("https://conformance.invalid/", page, "text/html", "UTF-8", null);
			}
		});
		assertTrue("no call from the page", receiver.received.await(30, TimeUnit.SECONDS));
		assertEquals("ready", receiver.message);
	}
}
