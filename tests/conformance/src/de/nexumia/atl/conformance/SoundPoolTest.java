package de.nexumia.atl.conformance;

import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Handler;
import android.os.HandlerThread;
import android.test.AndroidTestCase;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** SoundPool: load reports to the listener on its looper, play returns stream ids, priorities steal streams. */
public class SoundPoolTest extends AndroidTestCase {
	private HandlerThread listenerThread;
	private final File[] files = new File[3];

	@Override
	protected void setUp() throws Exception {
		super.setUp();
		listenerThread = new HandlerThread("SoundPoolTestListener");
		listenerThread.start();
	}

	@Override
	protected void tearDown() throws Exception {
		listenerThread.quit();
		for (File file : files)
			if (file != null)
				file.delete();
		super.tearDown();
	}

	private static void putLe(byte[] b, int at, int value, int bytes) {
		for (int i = 0; i < bytes; i++)
			b[at + i] = (byte)(value >> (8 * i));
	}

	/* a silent 16-bit mono PCM WAV file, so the test is not heard */
	private static byte[] silentWav(int rate, int frames) {
		int dataSize = frames * 2;
		byte[] b = new byte[44 + dataSize];
		System.arraycopy("RIFF".getBytes(), 0, b, 0, 4);
		putLe(b, 4, 36 + dataSize, 4);
		System.arraycopy("WAVEfmt ".getBytes(), 0, b, 8, 8);
		putLe(b, 16, 16, 4);
		putLe(b, 20, 1, 2);
		putLe(b, 22, 1, 2);
		putLe(b, 24, rate, 4);
		putLe(b, 28, rate * 2, 4);
		putLe(b, 32, 2, 2);
		putLe(b, 34, 16, 2);
		System.arraycopy("data".getBytes(), 0, b, 36, 4);
		putLe(b, 40, dataSize, 4);
		return b;
	}

	private File write(int index, byte[] prefix, byte[] data) throws IOException {
		File file = new File(getContext().getCacheDir(), "soundpool-test-" + index);
		try (FileOutputStream out = new FileOutputStream(file)) {
			out.write(prefix);
			out.write(data);
		}
		files[index] = file;
		return file;
	}

	private static class Loaded implements SoundPool.OnLoadCompleteListener {
		final CountDownLatch done = new CountDownLatch(1);
		volatile int sampleId;
		volatile int status;
		volatile Thread thread;

		@Override
		public void onLoadComplete(SoundPool soundPool, int sampleId, int status) {
			this.sampleId = sampleId;
			this.status = status;
			this.thread = Thread.currentThread();
			done.countDown();
		}

		void await() throws InterruptedException {
			assertTrue("onLoadComplete was not called", done.await(10, TimeUnit.SECONDS));
		}
	}

	/* "the listener is called on the looper of the thread that set it" */
	private Loaded listen(final SoundPool pool) throws Exception {
		final Loaded loaded = new Loaded();
		final CountDownLatch set = new CountDownLatch(1);
		new Handler(listenerThread.getLooper()).post(new Runnable() {
			@Override
			public void run() {
				pool.setOnLoadCompleteListener(loaded);
				set.countDown();
			}
		});
		assertTrue(set.await(10, TimeUnit.SECONDS));
		return loaded;
	}

	private static SoundPool newPool(int maxStreams) {
		return new SoundPool.Builder()
		    .setMaxStreams(maxStreams)
		    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
		    .build();
	}

	public void testLoadPlayPriorities() throws Exception {
		File file = write(0, new byte[0], silentWav(22050, 22050 * 3));
		SoundPool pool = newPool(1);
		try {
			Loaded loaded = listen(pool);
			int sampleId = pool.load(file.getPath(), 1);
			assertTrue(sampleId > 0);
			loaded.await();
			assertEquals(sampleId, loaded.sampleId);
			assertEquals(0, loaded.status);
			assertSame(listenerThread, loaded.thread);

			assertEquals(0, pool.play(sampleId + 100, 0f, 0f, 1, 0, 1f));
			int first = pool.play(sampleId, 0f, 0f, 1, 0, 1f);
			assertTrue(first > 0);
			/* one stream, still playing: a lower priority cannot take it, an equal one can */
			assertEquals(0, pool.play(sampleId, 0f, 0f, 0, 0, 1f));
			int second = pool.play(sampleId, 0f, 0f, 1, 0, 1f);
			assertTrue(second > 0);
			assertTrue(second != first);

			/* calls on streams that ended or never existed are ignored */
			pool.pause(second);
			pool.resume(second);
			pool.setVolume(second, 0f, 0f);
			pool.setRate(second, 2f);
			pool.setLoop(second, 0);
			pool.setPriority(second, 2);
			pool.autoPause();
			pool.autoResume();
			pool.stop(second);
			pool.stop(first);
			pool.pause(12345);
			pool.resume(12345);

			assertTrue(pool.unload(sampleId));
			assertFalse(pool.unload(sampleId));
			assertEquals(0, pool.play(sampleId, 0f, 0f, 1, 0, 1f));
		} finally {
			pool.release();
		}
	}

	/* an asset in an APK is a range of a bigger file */
	public void testLoadFileDescriptorRange() throws Exception {
		byte[] prefix = "some bytes before the sound".getBytes();
		byte[] wav = silentWav(8000, 800);
		File file = write(1, prefix, wav);
		SoundPool pool = newPool(2);
		try {
			Loaded loaded = listen(pool);
			int sampleId;
			try (FileInputStream in = new FileInputStream(file)) {
				sampleId = pool.load(in.getFD(), prefix.length, wav.length, 1);
			}
			assertTrue(sampleId > 0);
			loaded.await();
			assertEquals(sampleId, loaded.sampleId);
			assertEquals(0, loaded.status);
		} finally {
			pool.release();
		}
	}

	public void testLoadErrors() throws Exception {
		SoundPool pool = newPool(1);
		try {
			assertEquals(0, pool.load(new File(getContext().getCacheDir(), "no-such-sound.ogg").getPath(), 1));

			byte[] garbage = new byte[4096];
			new java.util.Random(1).nextBytes(garbage);
			File file = write(2, new byte[0], garbage);
			Loaded loaded = listen(pool);
			int sampleId = pool.load(file.getPath(), 1);
			assertTrue(sampleId > 0);
			loaded.await();
			assertEquals(sampleId, loaded.sampleId);
			assertTrue(loaded.status != 0);
			assertEquals(0, pool.play(sampleId, 0f, 0f, 1, 0, 1f));
		} finally {
			pool.release();
		}
	}

	public void testBuilderRejectsNoStreams() {
		try {
			new SoundPool.Builder().setMaxStreams(0);
			fail("setMaxStreams(0) accepted");
		} catch (IllegalArgumentException expected) {
		}
	}
}
