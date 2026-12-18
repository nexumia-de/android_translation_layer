package de.nexumia.atl.conformance;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** OnSharedPreferenceChangeListener: which changes it hears of, and on which thread. */
public class SharedPreferencesListenerTest extends AndroidTestCase {
	static class Recorder implements SharedPreferences.OnSharedPreferenceChangeListener {
		final List<String> keys = new ArrayList<>();
		final List<Boolean> onMain = new ArrayList<>();
		CountDownLatch latch = new CountDownLatch(1);

		@Override
		public synchronized void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
			keys.add(key);
			onMain.add(Looper.myLooper() == Looper.getMainLooper());
			latch.countDown();
		}
	}

	private SharedPreferences prefs;

	@Override
	protected void setUp() throws Exception {
		super.setUp();
		prefs = getContext().getSharedPreferences("conformance_listener", 0);
		prefs.edit().clear().commit();
	}

	private interface Body {
		void run() throws Exception;
	}

	private void onMainThread(final Body body) throws Exception {
		final Throwable[] failure = new Throwable[1];
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					body.run();
				} catch (Throwable t) {
					failure[0] = t;
				}
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		if (failure[0] instanceof Exception)
			throw (Exception)failure[0];
		if (failure[0] instanceof Error)
			throw (Error)failure[0];
	}

	/* androidx.preference's switches write with apply() on the main thread; the fragment
	 * learns of the change through its listener before apply() returns */
	public void testApplyOnMainThreadCallsListenerAtOnce() throws Exception {
		final Recorder recorder = new Recorder();
		onMainThread(new Body() {
			@Override
			public void run() {
				prefs.registerOnSharedPreferenceChangeListener(recorder);
				prefs.edit().putBoolean("key_auto_play", false).apply();
				assertEquals(1, recorder.keys.size());
				assertEquals("key_auto_play", recorder.keys.get(0));
				assertTrue(recorder.onMain.get(0));
				prefs.unregisterOnSharedPreferenceChangeListener(recorder);
			}
		});
	}

	public void testCommitOnOtherThreadCallsListenerOnMainThread() throws Exception {
		Recorder recorder = new Recorder();
		prefs.registerOnSharedPreferenceChangeListener(recorder);
		try {
			assertTrue(prefs.edit().putInt("count", 3).commit());
			assertTrue(recorder.latch.await(5, TimeUnit.SECONDS));
			synchronized (recorder) {
				assertEquals("count", recorder.keys.get(0));
				assertTrue(recorder.onMain.get(0));
			}
		} finally {
			prefs.unregisterOnSharedPreferenceChangeListener(recorder);
		}
	}

	public void testOnlyChangedKeys() throws Exception {
		prefs.edit().putString("same", "a").commit();
		final Recorder recorder = new Recorder();
		onMainThread(new Body() {
			@Override
			public void run() {
				prefs.registerOnSharedPreferenceChangeListener(recorder);
				prefs.edit().putString("same", "a").putString("other", "b").apply();
				prefs.edit().remove("same").apply();
				prefs.edit().remove("missing").apply();
				prefs.unregisterOnSharedPreferenceChangeListener(recorder);
				prefs.edit().putString("other", "c").apply();
				assertEquals("[other, same]", recorder.keys.toString());
			}
		});
	}
}
