package de.nexumia.atl.conformance;

import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;

/** What androidx.media3's MediaSession calls on Android 10 (Crunchyroll 3.132). */
public class MediaSessionTest extends AndroidTestCase {
	public void testSessionInfo() {
		Bundle info = new Bundle();
		info.putString("key", "value");
		MediaSession session = new MediaSession(getContext(), "tag", info);
		try {
			session.setCallback(new MediaSession.Callback() {}, new Handler(Looper.getMainLooper()));
			assertEquals(session.getSessionToken(), session.getSessionToken());
			session.sendSessionEvent("event", null);
		} finally {
			session.release();
		}
		new MediaSession(getContext(), "tag", null).release();
	}

	public void testEmptyTag() {
		try {
			new MediaSession(getContext(), "", null);
			fail("empty tag accepted");
		} catch (IllegalArgumentException e) {
			// expected
		}
	}

	public void testRemoteUserInfo() {
		MediaSessionManager.RemoteUserInfo info = new MediaSessionManager.RemoteUserInfo("a.b", 1, 2);
		assertEquals("a.b", info.getPackageName());
		assertEquals(1, info.getPid());
		assertEquals(2, info.getUid());
	}
}
