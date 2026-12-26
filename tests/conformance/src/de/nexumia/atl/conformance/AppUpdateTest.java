package de.nexumia.atl.conformance;

import android.app.NotificationChannel;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.service.quicksettings.TileService;
import android.service.voice.VoiceInteractionService;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import android.test.AndroidTestCase;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** API that app updates of December 2026 started to use (Claude, Discord), and session callbacks (Aurora Store). */
public class AppUpdateTest extends AndroidTestCase {
	public static class Tile extends TileService {
	}

	public void testTileServiceNotAdded() {
		assertNull(new Tile().getQsTile());
	}

	public void testSignalStrength() {
		TelephonyManager telephony = (TelephonyManager)getContext().getSystemService(Context.TELEPHONY_SERVICE);
		SignalStrength strength = telephony.getSignalStrength();
		if (strength != null)
			assertTrue(strength.getLevel() >= 0 && strength.getLevel() <= 4);
	}

	public void testNotificationChannelDefaults() {
		NotificationChannel channel = new NotificationChannel("id", "name", 2 /* IMPORTANCE_LOW */);
		assertFalse(channel.canBypassDnd());
		assertFalse(channel.isImportantConversation());
	}

	/* values that the parameters leave unset stay as they were (Claude) */
	public void testEmptySslParameters() throws Exception {
		SSLSocket socket = (SSLSocket)SSLSocketFactory.getDefault().createSocket();
		try {
			String[] protocols = socket.getEnabledProtocols();
			String[] suites = socket.getEnabledCipherSuites();
			socket.setSSLParameters(new SSLParameters());
			assertTrue(protocols.length > 0);
			assertTrue(Arrays.equals(protocols, socket.getEnabledProtocols()));
			assertTrue(Arrays.equals(suites, socket.getEnabledCipherSuites()));
		} finally {
			socket.close();
		}
	}

	/* Claude drops extras it cannot read with replaceExtras(null) and reads on */
	public void testIntentExtras() {
		Intent intent = new Intent().putExtra("a", "1");
		Intent copy = new Intent(intent).putExtra("b", "2");
		assertNull(intent.getStringExtra("b"));
		assertEquals("1", copy.getStringExtra("a"));

		Bundle more = new Bundle();
		more.putString("c", "3");
		copy.putExtras(more).putExtra("d", "4");
		assertEquals("1", copy.getStringExtra("a"));
		assertEquals("3", copy.getStringExtra("c"));
		assertFalse(more.containsKey("d"));

		copy.replaceExtras((Bundle)null);
		assertNull(copy.getStringExtra("a"));
		assertFalse(copy.hasExtra("a"));
		assertEquals(7L, copy.getLongExtra("a", 7L));
		copy.removeExtra("a");
		assertEquals("5", copy.putExtra("e", "5").getStringExtra("e"));
	}

	public void testNotTheActiveAssistant() {
		assertFalse(VoiceInteractionService.isActiveService(getContext(), new ComponentName(getContext(), "de.nexumia.atl.conformance.None")));
	}

	/* Capacitor apps read the version at start (Gruene Flotte) */
	public void testWebViewPackage() {
		PackageInfo info = WebView.getCurrentWebViewPackage();
		assertNotNull(info.packageName);
		assertTrue(Integer.parseInt(info.versionName.split("\\.")[0]) >= 60);
	}

	/* sessions that finish together must not call a callback from several threads */
	public void testSessionCallbackRunsOnItsHandler() throws Exception {
		final int count = 4;
		HandlerThread thread = new HandlerThread("session callback");
		thread.start();
		final Looper looper = thread.getLooper();
		final List<Integer> finished = new ArrayList<>();
		final List<Looper> loopers = new ArrayList<>();
		final CountDownLatch done = new CountDownLatch(count);
		PackageInstaller.SessionCallback callback = new PackageInstaller.SessionCallback() {
			@Override
			public void onCreated(int sessionId) {}

			@Override
			public void onBadgingChanged(int sessionId) {}

			@Override
			public void onActiveChanged(int sessionId, boolean active) {}

			@Override
			public void onProgressChanged(int sessionId, float progress) {}

			@Override
			public void onFinished(int sessionId, boolean success) {
				finished.add(sessionId);
				loopers.add(Looper.myLooper());
				done.countDown();
			}
		};
		final PackageInstaller installer = getContext().getPackageManager().getPackageInstaller();
		installer.registerSessionCallback(callback, new Handler(looper));
		try {
			for (int i = 0; i < count; i++) {
				final int id = installer.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
				new Thread() {
					@Override
					public void run() {
						installer.abandonSession(id);
					}
				}.start();
			}
			assertTrue(done.await(10, TimeUnit.SECONDS));
			assertEquals(count, finished.size());
			for (Looper l : loopers)
				assertSame(looper, l);
		} finally {
			installer.unregisterSessionCallback(callback);
			thread.quit();
		}
	}
}
