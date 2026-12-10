package de.nexumia.atl.conformance;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.os.LocaleList;
import android.test.AndroidTestCase;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The app's locale: Locale.getDefault(), its Configuration and a WebView's page agree. */
public class LocaleTest extends AndroidTestCase {
	public void testConfigurationLocaleIsDefault() {
		Configuration config = getContext().getResources().getConfiguration();
		assertEquals(Locale.getDefault(), config.locale);
		assertEquals(Locale.getDefault(), config.getLocales().get(0));
		assertEquals(Locale.getDefault(), LocaleList.getDefault().get(0));
	}

	/* a new Configuration has no locale; given to createConfigurationContext (AppCompat's night
	 * mode does that) it keeps the app's locale. ATL's had en-US and switched the app to it. */
	public void testNewConfigurationHasNoLocale() {
		Configuration empty = new Configuration();
		assertNull(empty.locale);
		assertTrue(empty.getLocales().isEmpty());
		Context context = getContext().createConfigurationContext(new Configuration());
		assertEquals(getContext().getResources().getConfiguration().locale, context.getResources().getConfiguration().locale);
	}

	/* resources are chosen by the locale (values-de); ATL passed none to the resource table, so
	 * every app showed its default strings. android.R.string.cancel is localized in framework-res. */
	public void testResourcesFollowLocale() {
		Configuration german = new Configuration(getContext().getResources().getConfiguration());
		german.setLocale(Locale.GERMANY);
		assertEquals("Abbrechen", getContext().createConfigurationContext(german).getResources().getString(android.R.string.cancel));
		Configuration english = new Configuration(getContext().getResources().getConfiguration());
		english.setLocale(Locale.US);
		assertEquals("Cancel", getContext().createConfigurationContext(english).getResources().getString(android.R.string.cancel));
	}

	public void testSetLocales() {
		Configuration config = new Configuration();
		config.setLocales(LocaleList.forLanguageTags("de-DE,en"));
		assertEquals(Locale.forLanguageTag("de-DE"), config.locale);
		assertEquals(Locale.forLanguageTag("de-DE"), config.getLocales().get(0));
	}

	public static class Receiver {
		final CountDownLatch received = new CountDownLatch(1);
		volatile String language;

		@JavascriptInterface
		public void postMessage(String language) {
			this.language = language;
			received.countDown();
		}
	}

	private WebView webView;

	/* navigator.language is the app's locale, as in Android's WebView; WebKitGTK took it from
	 * the environment, where ATL has LC_ALL=C.UTF-8 ("C") */
	public void testWebViewLanguage() throws Exception {
		final Receiver receiver = new Receiver();
		final String page = "<html><body><script>Bridge.postMessage(navigator.language)</script></body></html>";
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
		assertEquals(Locale.getDefault().toLanguageTag(), receiver.language);
	}
}
