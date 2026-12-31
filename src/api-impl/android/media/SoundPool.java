package android.media;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.AndroidRuntimeException;
import android.util.Log;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/*
 * As Android's SoundPool (frameworks/base/media/jni/soundpool): load() decodes
 * the sound to PCM in memory on a loader thread and reports it to the
 * OnLoadCompleteListener; play() mixes it into the process' audio stream
 * (atl_mixer: one thread and one ALSA stream while anything plays, the path
 * AudioTrack uses). No GStreamer pipeline, no GL context, no thread per sound.
 */
public class SoundPool {
	private static final String TAG = "SoundPool";

	/* QUIRK: Android decodes a sound into a heap of 1 MB and truncates what
	 * does not fit (kDefaultHeapSize in Sound.cpp of AOSP's soundpool), about
	 * 5.4 s of 48 kHz stereo. */
	private static final long MAX_SOUND_BYTES = 1024 * 1024;
	/* status of a failed load: UNKNOWN_ERROR of AOSP's decode() */
	private static final int LOAD_FAILED = Integer.MIN_VALUE;
	private static final int SAMPLE_LOADED = 1;

	/* one loader thread for all pools, ended when there is nothing to load */
	private static ThreadPoolExecutor loader;
	private static boolean nativeLoaded;

	public interface OnLoadCompleteListener {
		/**
		 * Called when a sound has completed loading.
		 *
		 * @param soundPool SoundPool object from the load() method
		 * @param sampleId the sample ID of the sound loaded.
		 * @param status the status of the load operation (0 = success)
		 */
		public void onLoadComplete(SoundPool soundPool, int sampleId, int status);
	}

	private static class Stream {
		final int id;
		final long nativeStream;
		int priority;
		boolean autoPaused;

		Stream(int id, long nativeStream, int priority) {
			this.id = id;
			this.nativeStream = nativeStream;
			this.priority = priority;
		}
	}

	private final class EventHandler extends Handler {
		private final OnLoadCompleteListener listener;

		EventHandler(Looper looper, OnLoadCompleteListener listener) {
			super(looper);
			this.listener = listener;
		}

		@Override
		public void handleMessage(Message msg) {
			if (msg.what == SAMPLE_LOADED)
				listener.onLoadComplete(SoundPool.this, msg.arg1, msg.arg2);
		}
	}

	private final Object lock = new Object();
	private final int maxStreams;
	private final AudioAttributes attributes;
	/* sample id -> native sound; 0 while loading or when loading failed */
	private final HashMap<Integer, Long> sounds = new HashMap<Integer, Long>();
	private final ArrayList<Stream> streams = new ArrayList<Stream>(); // oldest first
	private int lastSampleId;
	private int lastStreamId;
	private boolean released;
	private volatile EventHandler eventHandler;

	/**
	 * @deprecated use {@link SoundPool.Builder}
	 */
	@Deprecated
	public SoundPool(int maxStreams, int streamType, int srcQuality) {
		this(maxStreams, new AudioAttributes.Builder().setLegacyStreamType(streamType).build());
	}

	private SoundPool(int maxStreams, AudioAttributes attributes) {
		synchronized (SoundPool.class) {
			if (!nativeLoaded) {
				System.loadLibrary("translation_layer_media");
				nativeLoaded = true;
			}
		}
		this.maxStreams = Math.max(maxStreams, 1);
		this.attributes = attributes;
	}

	private static synchronized ThreadPoolExecutor loader() {
		if (loader == null) {
			loader = new ThreadPoolExecutor(0, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>(), new ThreadFactory() {
				@Override
				public Thread newThread(Runnable r) {
					Thread thread = new Thread(r, "SoundPoolLoader");
					thread.setDaemon(true);
					return thread;
				}
			});
		}
		return loader;
	}

	/* dup()s the descriptor now, as Android does, and decodes on the loader thread */
	private int loadFd(FileDescriptor fd, long offset, long length) {
		final int ownFd = nativeDup(fd.getInt$());
		if (ownFd < 0)
			return 0;
		final long off = offset;
		final long len = length;
		final int sampleId;
		synchronized (lock) {
			if (released) {
				nativeClose(ownFd);
				return 0;
			}
			sampleId = ++lastSampleId;
			sounds.put(sampleId, 0L);
		}
		loader().execute(new Runnable() {
			@Override
			public void run() {
				long sound = nativeDecode(ownFd, off, len, MAX_SOUND_BYTES);
				synchronized (lock) {
					if (released) {
						if (sound != 0)
							nativeSoundRelease(sound);
						return;
					}
					if (sounds.containsKey(sampleId)) {
						sounds.put(sampleId, sound);
					} else if (sound != 0) { // unloaded meanwhile
						nativeSoundRelease(sound);
					}
				}
				if (sound == 0)
					Log.w(TAG, "cannot decode sample " + sampleId);
				EventHandler handler = eventHandler;
				if (handler != null)
					handler.sendMessage(handler.obtainMessage(SAMPLE_LOADED, sampleId, sound != 0 ? 0 : LOAD_FAILED));
			}
		});
		return sampleId;
	}

	public int load(String path, int priority) {
		try {
			File file = new File(path);
			FileInputStream in = new FileInputStream(file);
			try {
				return loadFd(in.getFD(), 0, file.length());
			} finally {
				in.close();
			}
		} catch (IOException e) {
			Log.e(TAG, "error loading " + path);
			return 0;
		}
	}

	public int load(Context context, int resId, int priority) {
		AssetFileDescriptor afd;
		try {
			afd = context.getResources().openRawResourceFd(resId);
		} catch (Resources.NotFoundException e) {
			/* a compressed entry has no descriptor: decode a copy */
			return loadCopy(context, context.getResources().openRawResource(resId));
		}
		int id = 0;
		if (afd != null) {
			id = loadFd(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
			try {
				afd.close();
			} catch (IOException e) {
			}
		}
		return id;
	}

	private int loadCopy(Context context, InputStream in) {
		try {
			File file = File.createTempFile("soundpool", null, context.getCacheDir());
			try {
				try (FileOutputStream out = new FileOutputStream(file)) {
					byte[] buffer = new byte[65536];
					int count;
					while ((count = in.read(buffer)) > 0)
						out.write(buffer, 0, count);
				}
				return load(file.getPath(), 0); // the descriptor is dup()ed, the file can go
			} finally {
				file.delete();
				in.close();
			}
		} catch (IOException e) {
			Log.e(TAG, "error loading a resource: " + e);
			return 0;
		}
	}

	public int load(AssetFileDescriptor afd, int priority) {
		if (afd == null)
			return 0;
		long length = afd.getLength();
		if (length < 0)
			throw new AndroidRuntimeException("no length for fd");
		return loadFd(afd.getFileDescriptor(), afd.getStartOffset(), length);
	}

	public int load(FileDescriptor fd, long offset, long length, int priority) {
		return loadFd(fd, offset, length);
	}

	public final boolean unload(int soundID) {
		synchronized (lock) {
			if (!sounds.containsKey(soundID))
				return false;
			long sound = sounds.remove(soundID);
			if (sound != 0)
				nativeSoundRelease(sound); // streams that play it keep their own reference
			return true;
		}
	}

	/**
	 * Sets the callback hook for the OnLoadCompleteListener; it is called on
	 * the looper of the calling thread, or the main looper.
	 */
	public void setOnLoadCompleteListener(OnLoadCompleteListener listener) {
		if (listener == null) {
			eventHandler = null;
			return;
		}
		Looper looper = Looper.myLooper();
		if (looper == null)
			looper = Looper.getMainLooper();
		eventHandler = new EventHandler(looper, listener);
	}

	/* drops the streams that played to their end */
	private void pruneLocked() {
		for (int i = streams.size() - 1; i >= 0; i--) {
			Stream stream = streams.get(i);
			if (!nativeIsActive(stream.nativeStream)) {
				nativeStreamRelease(stream.nativeStream);
				streams.remove(i);
			}
		}
	}

	private Stream findLocked(int streamID) {
		pruneLocked();
		for (Stream stream : streams)
			if (stream.id == streamID)
				return stream;
		return null;
	}

	private void stopLocked(Stream stream) {
		nativeStop(stream.nativeStream);
		nativeStreamRelease(stream.nativeStream);
		streams.remove(stream);
	}

	private static float checkRate(float rate) {
		if (!(rate >= 0.125f)) // also NaN
			return 0.125f;
		return Math.min(rate, 8f);
	}

	private static boolean volumeInRange(float leftVolume, float rightVolume) {
		return leftVolume >= 0f && leftVolume <= 1f && rightVolume >= 0f && rightVolume <= 1f;
	}

	public final int play(int soundID, float leftVolume, float rightVolume, int priority, int loop, float rate) {
		/* out of range values as in AOSP's SoundPool::play: volumes become 1, rate and loop are clamped */
		if (!volumeInRange(leftVolume, rightVolume))
			leftVolume = rightVolume = 1f;
		if (loop < -1)
			loop = -1;
		rate = checkRate(rate);
		synchronized (lock) {
			if (released)
				return 0;
			Long sound = sounds.get(soundID);
			if (sound == null || sound == 0)
				return 0; // not loaded (yet)
			pruneLocked();
			if (streams.size() >= maxStreams) {
				/* steal the stream of the lowest priority not above this one's, the oldest of equals */
				Stream victim = null;
				for (Stream stream : streams)
					if (stream.priority <= priority && (victim == null || victim.priority > stream.priority))
						victim = stream;
				if (victim == null)
					return 0;
				stopLocked(victim);
			}
			long nativeStream = nativePlay(sound, leftVolume, rightVolume, loop, rate);
			if (nativeStream == 0)
				return 0;
			int streamID = ++lastStreamId;
			if (streamID <= 0)
				streamID = lastStreamId = 1;
			streams.add(new Stream(streamID, nativeStream, priority));
			return streamID;
		}
	}

	public final void stop(int streamID) {
		synchronized (lock) {
			Stream stream = findLocked(streamID);
			if (stream != null)
				stopLocked(stream);
		}
	}

	public final void pause(int streamID) {
		synchronized (lock) {
			Stream stream = findLocked(streamID);
			if (stream != null)
				nativePause(stream.nativeStream);
		}
	}

	public final void resume(int streamID) {
		synchronized (lock) {
			Stream stream = findLocked(streamID);
			if (stream != null) {
				nativeResume(stream.nativeStream);
				stream.autoPaused = false;
			}
		}
	}

	public final void autoPause() {
		synchronized (lock) {
			pruneLocked();
			for (Stream stream : streams) {
				if (nativeIsPlaying(stream.nativeStream)) {
					nativePause(stream.nativeStream);
					stream.autoPaused = true;
				}
			}
		}
	}

	public final void autoResume() {
		synchronized (lock) {
			pruneLocked();
			for (Stream stream : streams) {
				if (stream.autoPaused) {
					nativeResume(stream.nativeStream);
					stream.autoPaused = false;
				}
			}
		}
	}

	public final void setVolume(int streamID, float leftVolume, float rightVolume) {
		if (!volumeInRange(leftVolume, rightVolume))
			leftVolume = rightVolume = 1f;
		synchronized (lock) {
			Stream stream = findLocked(streamID);
			if (stream != null)
				nativeSetVolume(stream.nativeStream, leftVolume, rightVolume);
		}
	}

	public void setVolume(int streamID, float volume) {
		setVolume(streamID, volume, volume);
	}

	public final void setLoop(int streamID, int loop) {
		if (loop < -1)
			loop = -1;
		synchronized (lock) {
			Stream stream = findLocked(streamID);
			if (stream != null)
				nativeSetLoop(stream.nativeStream, loop);
		}
	}

	public final void setRate(int streamID, float rate) {
		rate = checkRate(rate);
		synchronized (lock) {
			Stream stream = findLocked(streamID);
			if (stream != null)
				nativeSetRate(stream.nativeStream, rate);
		}
	}

	public final void setPriority(int streamID, int priority) {
		synchronized (lock) {
			Stream stream = findLocked(streamID);
			if (stream != null)
				stream.priority = priority;
		}
	}

	public static class Builder {
		private int maxStreams = 1;
		private AudioAttributes attributes;

		public Builder() {}

		public Builder setAudioAttributes(AudioAttributes attributes) {
			if (attributes == null)
				throw new IllegalArgumentException("Invalid null AudioAttributes");
			this.attributes = attributes;
			return this;
		}

		public Builder setMaxStreams(int maxStreams) {
			if (maxStreams <= 0)
				throw new IllegalArgumentException("Strictly positive value required for the maximum number of streams");
			this.maxStreams = maxStreams;
			return this;
		}

		public Builder setAudioSessionId(int sessionId) {
			return this;
		}

		public Builder setContext(Context context) {
			return this;
		}

		public SoundPool build() {
			if (attributes == null)
				attributes = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build();
			return new SoundPool(maxStreams, attributes);
		}
	}

	public final void release() {
		synchronized (lock) {
			if (released)
				return;
			released = true;
			for (Stream stream : streams) {
				nativeStop(stream.nativeStream);
				nativeStreamRelease(stream.nativeStream);
			}
			streams.clear();
			for (long sound : sounds.values())
				if (sound != 0)
					nativeSoundRelease(sound);
			sounds.clear();
		}
	}

	@Override
	protected void finalize() {
		release();
	}

	private static native int nativeDup(int fd);
	private static native void nativeClose(int fd);
	/* decodes and closes fd; returns the native sound or 0 */
	private static native long nativeDecode(int fd, long offset, long length, long maxBytes);
	private static native void nativeSoundRelease(long sound);
	private static native long nativePlay(long sound, float leftVolume, float rightVolume, int loop, float rate);
	private static native void nativeStop(long stream);
	private static native void nativePause(long stream);
	private static native void nativeResume(long stream);
	private static native void nativeSetVolume(long stream, float leftVolume, float rightVolume);
	private static native void nativeSetLoop(long stream, int loop);
	private static native void nativeSetRate(long stream, float rate);
	private static native boolean nativeIsActive(long stream);
	private static native boolean nativeIsPlaying(long stream);
	private static native void nativeStreamRelease(long stream);
}
