package android.media;

import android.media.MediaCodec.BufferInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Queue;

public class MediaCodec {
	private static final boolean DEBUG = System.getenv("ATL_DEBUG_MEDIA") != null;

	public static final int BUFFER_FLAG_END_OF_STREAM = 0x4;

	private String codecName;
	private ByteBuffer[] inputBuffers;
	private ByteBuffer[] outputBuffers;
	private long[] inputBufferTimestamps;
	private long native_codec;
	private boolean outputFormatSet = false;
	private MediaFormat mediaFormat;
	private MediaCrypto crypto;
	private boolean decryptErrorLogged;

	private Queue<Integer> freeOutputBuffers;
	private Queue<Integer> queuedInputBuffers;
	private Queue<Integer> freeInputBuffers;

	/* asynchronous mode (setCallback): a thread asks the synchronous calls for buffers and
	 * reports them to the callback */
	private Callback callback;
	private Handler callbackHandler;
	private Thread callbackThread;
	private boolean callbacksRunning;

	private MediaCodec(String codecName) throws IOException {
		this.codecName = codecName;
		native_codec = native_constructor(codecName);
		if (native_codec == 0) {
			throw new IOException("Unable to create MediaCodec: " + codecName);
		}
	}

	public static MediaCodec createByCodecName(String codecName) throws IOException {
		return new MediaCodec(codecName);
	}

	public void configure(MediaFormat format, Surface surface, MediaCrypto crypto, int flags) {
		if (DEBUG) System.out.println("MediaCodec.configure(" + format + ", " + surface + ", " + crypto + ", " + flags + "): codecName=" + codecName);
		this.mediaFormat = format;
		this.crypto = crypto;

		int maxInputSize = 262144;
		if (format.containsKey("max-input-size")) {
			maxInputSize = format.getInteger("max-input-size");
		}
		inputBuffers = new ByteBuffer[1];
		inputBufferTimestamps = new long[inputBuffers.length];
		freeInputBuffers = new ArrayDeque<>(inputBuffers.length);
		queuedInputBuffers = new ArrayDeque<>(inputBuffers.length);
		for (int i = 0; i < inputBuffers.length; i++) {
			inputBuffers[i] = ByteBuffer.allocate(maxInputSize).order(ByteOrder.LITTLE_ENDIAN);
			freeInputBuffers.add(i);
		}
		outputBuffers = new ByteBuffer[4];
		freeOutputBuffers = new ArrayDeque<>(outputBuffers.length);
		for (int i = 0; i < outputBuffers.length; i++) {
			outputBuffers[i] = ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN);
			freeOutputBuffers.add(i);
		}

		if ("aac".equals(codecName) || "mp3".equals(codecName) || "opus".equals(codecName)) {
			native_configure_audio(native_codec, format.getByteBuffer("csd-0"), format.getInteger("sample-rate"), format.getInteger("channel-count"));
		} else if ("h264".equals(codecName) || "vp8".equals(codecName) || "vp9".equals(codecName)) {
			native_configure_video(native_codec, format.getByteBuffer("csd-0"), format.getByteBuffer("csd-1"), surface);
		} else {
			System.out.println("configure: format " + format + " not implemented");
			Thread.dumpStack();
			System.exit(1);
		}
	}

	public synchronized void start() {
		if (DEBUG) System.out.println("MediaCodec.start(): codecName=" + codecName);
		native_start(native_codec);
		if (callback != null) {
			callbacksRunning = true;
			if (callbackThread == null) {
				callbackThread = new Thread(new Runnable() {
					@Override
					public void run() {
						reportBuffers();
					}
				}, "MediaCodec callbacks " + codecName);
				callbackThread.setDaemon(true);
				callbackThread.start();
			}
		}
	}

	public void setCallback(Callback cb) {
		setCallback(cb, null);
	}

	/* before configure(); null puts the codec back into synchronous mode */
	public synchronized void setCallback(Callback cb, Handler handler) {
		callback = cb;
		if (cb == null) {
			callbacksRunning = false;
			callbackHandler = null;
		} else {
			callbackHandler = handler != null ? handler : new Handler(Looper.myLooper() != null ? Looper.myLooper() : Looper.getMainLooper());
		}
	}

	private void reportBuffers() {
		while (true) {
			boolean idle = true;
			synchronized (this) {
				if (native_codec == 0 || callback == null)
					break;
				if (callbacksRunning) {
					final Callback cb = callback;
					int in = dequeueInputBuffer(0);
					if (in >= 0) {
						final int index = in;
						idle = false;
						callbackHandler.post(new Runnable() {
							@Override
							public void run() {
								cb.onInputBufferAvailable(MediaCodec.this, index);
							}
						});
					}
					final BufferInfo info = new BufferInfo();
					int out = dequeueOutputBuffer(info, 0);
					if (out == /*INFO_OUTPUT_FORMAT_CHANGED*/ -2) {
						final MediaFormat format = mediaFormat;
						idle = false;
						callbackHandler.post(new Runnable() {
							@Override
							public void run() {
								cb.onOutputFormatChanged(MediaCodec.this, format);
							}
						});
					} else if (out >= 0) {
						final int index = out;
						idle = false;
						callbackHandler.post(new Runnable() {
							@Override
							public void run() {
								cb.onOutputBufferAvailable(MediaCodec.this, index, info);
							}
						});
					}
				}
			}
			if (idle) {
				try {
					Thread.sleep(5);
				} catch (InterruptedException e) {
					break;
				}
			}
		}
		synchronized (this) {
			if (callbackThread == Thread.currentThread())
				callbackThread = null;
		}
	}

	public ByteBuffer[] getInputBuffers() {
		return inputBuffers;
	}

	public ByteBuffer getInputBuffer(int index) {
		return inputBuffers[index];
	}

	public ByteBuffer[] getOutputBuffers() {
		return outputBuffers;
	}

	public ByteBuffer getOutputBuffer(int index) {
		return outputBuffers[index];
	}

	public synchronized int dequeueOutputBuffer(BufferInfo info, long timeoutUs) {
		if (!outputFormatSet) {
			outputFormatSet = true;
			return /*INFO_OUTPUT_FORMAT_CHANGED*/ -2;
		}
		Integer index = freeOutputBuffers.poll();
		if (index == null) {
			return /*INFO_TRY_AGAIN_LATER*/ -1;
		}
		outputBuffers[index].clear();
		int ret = native_dequeueOutputBuffer(native_codec, outputBuffers[index], info);
		if (ret == 0) {
			ret = index;
		} else {
			freeOutputBuffers.add(index);
			ret = /*INFO_TRY_AGAIN_LATER*/ -1;
		}
		return ret;
	}

	public synchronized void releaseOutputBuffer(int index, boolean render) {
		native_releaseOutputBuffer(native_codec, outputBuffers[index], render, 0);
		freeOutputBuffers.add(index);
	}

	// AOSP calls the parameter `presentationTimeUs`, but actually it is nanoseconds
	public synchronized void releaseOutputBuffer(int index, long releaseTimeNs) {
		native_releaseOutputBuffer(native_codec, outputBuffers[index], true, releaseTimeNs);
		freeOutputBuffers.add(index);
	}

	public MediaFormat getOutputFormat() {
		return mediaFormat;
	}

	public synchronized void flush() {
		callbacksRunning = false; // asynchronous mode: Android reports buffers again after start()
		native_flush(native_codec);
		freeInputBuffers.clear();
		for (int i = 0; i < inputBuffers.length; i++)
			freeInputBuffers.add(i);
		queuedInputBuffers.clear();
		freeOutputBuffers.clear();
		for (int i = 0; i < outputBuffers.length; i++)
			freeOutputBuffers.add(i);
		outputFormatSet = false;
	}

	private void tryProcessInputBuffer() {
		Integer index = queuedInputBuffers.peek();
		if (index != null) {
			int ret;
			if (index == -1) { // end of stream
				ret = native_queueInputBuffer(native_codec, null, 0);
			} else {
				ret = native_queueInputBuffer(native_codec, inputBuffers[index], inputBufferTimestamps[index]);
			}
			if (ret == 0) {
				queuedInputBuffers.remove(index);
				if (index != -1)
					freeInputBuffers.add(index);
			}
		}
	}

	public synchronized int dequeueInputBuffer(long timeoutUs) {
		tryProcessInputBuffer();
		Integer index = freeInputBuffers.poll();
		if (index == null) {
			return /*INFO_TRY_AGAIN_LATER*/ -1;
		} else {
			return index;
		}
	}

	public synchronized void queueInputBuffer(int index, int offset, int size, long presentationTimeUs, int flags) {
		/* clear samples of a protected video stream go to the CDM's decoder too, so one decoder sees the whole stream */
		if (crypto != null && isVideo() && (flags & BUFFER_FLAG_END_OF_STREAM) == 0 && inputBuffers[index] != null) {
			queueSecureInputBuffer(index, offset, new CryptoInfo(), presentationTimeUs, flags);
			return;
		}
		if ((flags & BUFFER_FLAG_END_OF_STREAM) != 0) {
			queuedInputBuffers.add(-1);
			tryProcessInputBuffer();
			return;
		}
		inputBufferTimestamps[index] = presentationTimeUs;
		queuedInputBuffers.add(index);
		tryProcessInputBuffer();
	}

	/* decrypts the sample in place with the keys of the MediaCrypto's session, then queues it */
	public synchronized void queueSecureInputBuffer(int index, int offset, CryptoInfo info, long presentationTimeUs, int flags) {
		boolean cdmVideo = crypto != null && isVideo();
		if ((flags & BUFFER_FLAG_END_OF_STREAM) == 0 && info != null && (info.mode != CRYPTO_MODE_UNENCRYPTED || cdmVideo)) {
			if (crypto == null)
				throw new CryptoException(CryptoException.ERROR_INSUFFICIENT_SECURITY, "no MediaCrypto configured");
			ByteBuffer buffer = inputBuffers[index];
			if (cdmVideo) {
				/* video keys usually may only be used inside the CDM: it decrypts and decodes the sample */
				int position = buffer.position();
				buffer.position(offset);
				int status = native_queueSecureVideo(native_codec, buffer, buffer.limit() - offset, info.key, info.iv, info.mode,
				                                     info.numBytesOfClearData, info.numBytesOfEncryptedData, info.numSubSamples,
				                                     info.pattern.getEncryptBlocks(), info.pattern.getSkipBlocks(), presentationTimeUs,
				                                     mediaFormat.containsKey("width") ? mediaFormat.getInteger("width") : 0,
				                                     mediaFormat.containsKey("height") ? mediaFormat.getInteger("height") : 0);
				buffer.position(position);
				if (status != 0 && !decryptErrorLogged) {
					decryptErrorLogged = true;
					System.out.println("MediaCodec.queueSecureInputBuffer: " + codecName + ": CDM decoding failed with status " + status);
				}
				if (status == 2)
					throw new CryptoException(CryptoException.ERROR_NO_KEY, "the key is not loaded");
				if (status != 0)
					throw new CryptoException(CryptoException.ERROR_INSUFFICIENT_SECURITY, "CDM decoding failed with status " + status);
				freeInputBuffers.add(index);
				return;
			}
			int size = 0;
			for (int i = 0; i < info.numSubSamples; i++)
				size += (info.numBytesOfClearData != null ? info.numBytesOfClearData[i] : 0) + (info.numBytesOfEncryptedData != null ? info.numBytesOfEncryptedData[i] : 0);
			if (info.numSubSamples == 0)
				size = buffer.limit() - offset;
			int position = buffer.position();
			buffer.position(0);
			int status = MediaDrm.native_decrypt(buffer, offset, size, info.key, info.iv, info.mode, info.numBytesOfClearData,
			                                     info.numBytesOfEncryptedData, info.numSubSamples, info.pattern.getEncryptBlocks(),
			                                     info.pattern.getSkipBlocks(), presentationTimeUs);
			buffer.position(position);
			if (status != 0 && !decryptErrorLogged) {
				decryptErrorLogged = true;
				System.out.println("MediaCodec.queueSecureInputBuffer: " + codecName + ": decryption failed with status " + status + " (mode " + info.mode + ", " + info.numSubSamples + " subsamples)");
			}
			if (status == 2)
				throw new CryptoException(CryptoException.ERROR_NO_KEY, "the key is not loaded");
			if (status != 0)
				throw new CryptoException(CryptoException.ERROR_INSUFFICIENT_SECURITY, "decryption failed with status " + status);
		}
		queueInputBuffer(index, offset, 0, presentationTimeUs, flags);
	}

	private boolean isVideo() {
		return "h264".equals(codecName) || "vp8".equals(codecName) || "vp9".equals(codecName);
	}

	public void setVideoScalingMode(int mode) {
		if (DEBUG) System.out.println("MediaCodec.setVideoScalingMode(" + mode + "): codecName=" + codecName);
	}

	public synchronized void stop() {
		callbacksRunning = false;
	}

	public synchronized void release() {
		if (DEBUG) System.out.println("MediaCodec.release(): codecName=" + codecName);
		if (native_codec != 0) {
			if (outputBuffers != null) {
				for (int i = 0; i < outputBuffers.length; i++) {
					if (!freeOutputBuffers.contains(i))
						releaseOutputBuffer(i, false);
				}
			}
			native_release(native_codec);
		}
		native_codec = 0;
	}

	/* ExoPlayer configures a decoder with its PlaceholderSurface (a Surface of its own
	 * SurfaceTexture, which has no widget here) while the view's surface does not exist yet, and
	 * moves the decoder to the real surface with this call */
	public void setOutputSurface(Surface surface) {
		if (surface == null)
			throw new IllegalArgumentException("Surface must not be null");
		if (native_codec != 0)
			native_setOutputSurface(native_codec, surface);
	}

	public void setParameters(Bundle parameters) {}

	public static MediaCodec createDecoderByType(String type) throws IOException {
		for (int i = 0; i < MediaCodecList.getCodecCount(); i++) {
			MediaCodecInfo info = MediaCodecList.getCodecInfoAt(i);
			for (String t : info.getSupportedTypes())
				if (t.equalsIgnoreCase(type))
					return createByCodecName(info.getName());
		}
		throw new IOException("no decoder for " + type);
	}

	public MediaCodecInfo getCodecInfo() {
		for (int i = 0; i < MediaCodecList.getCodecCount(); i++) {
			MediaCodecInfo info = MediaCodecList.getCodecInfoAt(i);
			if (info.getName().equals(codecName))
				return info;
		}
		return null;
	}

	public static MediaCodec createEncoderByType(String type) throws IOException {
		if (DEBUG) System.out.println("MediaCodec.createEncoderByType(" + type + ")");
		throw new IOException("encoder not yet implemented");
	}

	@Override
	@SuppressWarnings("deprecation")
	protected void finalize() throws Throwable {
		try {
			super.finalize();
		} finally {
			release();
		}
	}

	private native long native_constructor(String codecName);
	private native void native_configure_audio(long codec, ByteBuffer extradata, int sampleRate, int channelCount);
	private native void native_configure_video(long codec, ByteBuffer csd0, ByteBuffer csd1, Surface surface);
	private native void native_setOutputSurface(long codec, Surface surface);
	private native void native_start(long codec);
	private native int native_queueInputBuffer(long codec, ByteBuffer buffer, long presentationTimeUs);
	private native int native_dequeueOutputBuffer(long codec, ByteBuffer buffer, BufferInfo info);
	private native void native_releaseOutputBuffer(long codec, ByteBuffer buffer, boolean render, long releaseTimeNs);
	private native void native_flush(long codec);
	private native void native_release(long codec);
	private native int native_queueSecureVideo(long codec, ByteBuffer buffer, int size, byte[] keyId, byte[] iv, int mode, int[] clearBytes,
	                                           int[] cipherBytes, int numSubsamples, int cryptBlocks, int skipBlocks, long presentationTimeUs,
	                                           int width, int height);

	public static final int CRYPTO_MODE_UNENCRYPTED = 0;
	public static final int CRYPTO_MODE_AES_CTR = 1;
	public static final int CRYPTO_MODE_AES_CBC = 2;

	public static final class CryptoException extends RuntimeException {
		public static final int ERROR_NO_KEY = 1;
		public static final int ERROR_KEY_EXPIRED = 2;
		public static final int ERROR_RESOURCE_BUSY = 3;
		public static final int ERROR_INSUFFICIENT_OUTPUT_PROTECTION = 4;
		public static final int ERROR_SESSION_NOT_OPENED = 5;
		public static final int ERROR_UNSUPPORTED_OPERATION = 6;
		public static final int ERROR_INSUFFICIENT_SECURITY = 7;

		private final int errorCode;

		public CryptoException(int errorCode, String detailMessage) {
			super(detailMessage);
			this.errorCode = errorCode;
		}

		public int getErrorCode() {
			return errorCode;
		}
	}

	public static final class CryptoInfo {
		public int numSubSamples;
		public int[] numBytesOfClearData;
		public int[] numBytesOfEncryptedData;
		public byte[] key;
		public byte[] iv;
		public int mode;
		private Pattern pattern = new Pattern(0, 0);

		public void set(int numSubSamples, int[] numBytesOfClearData, int[] numBytesOfEncryptedData, byte[] key, byte[] iv, int mode) {
			this.numSubSamples = numSubSamples;
			this.numBytesOfClearData = numBytesOfClearData;
			this.numBytesOfEncryptedData = numBytesOfEncryptedData;
			this.key = key;
			this.iv = iv;
			this.mode = mode;
			this.pattern = new Pattern(0, 0);
		}

		public void setPattern(Pattern newPattern) {
			pattern = newPattern != null ? newPattern : new Pattern(0, 0);
		}

		public Pattern getPattern() {
			return pattern;
		}

		public static final class Pattern {
			private int blocksToEncrypt;
			private int blocksToSkip;

			public Pattern(int blocksToEncrypt, int blocksToSkip) {
				this.blocksToEncrypt = blocksToEncrypt;
				this.blocksToSkip = blocksToSkip;
			}

			public void set(int blocksToEncrypt, int blocksToSkip) {
				this.blocksToEncrypt = blocksToEncrypt;
				this.blocksToSkip = blocksToSkip;
			}

			public int getEncryptBlocks() {
				return blocksToEncrypt;
			}

			public int getSkipBlocks() {
				return blocksToSkip;
			}
		}
	}

	public static final class BufferInfo {
		public int size;
		public int flags;
		public int offset;
		public long presentationTimeUs;

		public void set(int newOffset, int newSize, long newTimeUs, int newFlags) {
			offset = newOffset;
			size = newSize;
			presentationTimeUs = newTimeUs;
			flags = newFlags;
		}
	}

	public static interface OnFrameRenderedListener {}

	public static final class CodecException extends IllegalStateException {
		private final int errorCode;

		public CodecException(int errorCode, String message) {
			super(message);
			this.errorCode = errorCode;
		}

		public int getErrorCode() {
			return errorCode;
		}

		public boolean isRecoverable() {
			return false;
		}

		public boolean isTransient() {
			return false;
		}

		public String getDiagnosticInfo() {
			return getMessage();
		}
	}

	public static abstract class Callback {
		public abstract void onInputBufferAvailable(MediaCodec codec, int index);
		public abstract void onOutputBufferAvailable(MediaCodec codec, int index, BufferInfo info);
		public abstract void onError(MediaCodec codec, CodecException e);
		public abstract void onOutputFormatChanged(MediaCodec codec, MediaFormat format);
	}
}
