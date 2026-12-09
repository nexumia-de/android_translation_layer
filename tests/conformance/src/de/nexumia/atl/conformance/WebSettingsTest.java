package de.nexumia.atl.conformance;

import android.test.AndroidTestCase;
import android.webkit.WebSettings;

/** Apps append their name to the WebView's default user agent and web sites look
 * for "Android" and "Mobile" in it (Doctolib's site served its desktop page). */
public class WebSettingsTest extends AndroidTestCase {
	public void testDefaultUserAgentIsAndroidWebView() {
		String agent = WebSettings.getDefaultUserAgent(getContext());
		assertNotNull(agent);
		assertTrue(agent, agent.startsWith("Mozilla/5.0 (Linux; Android "));
		assertTrue(agent, agent.contains("; wv) AppleWebKit/"));
		assertTrue(agent, agent.contains(" Version/4.0 "));
		assertTrue(agent, agent.contains(" Mobile Safari/"));
	}
}
