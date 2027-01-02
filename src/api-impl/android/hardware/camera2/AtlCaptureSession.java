package android.hardware.camera2;

import android.graphics.ImageFormat;
import android.media.ImageReader;
import android.util.Size;
import android.view.Surface;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/* guarded by the device's monitor */
final class AtlCaptureSession extends CameraCaptureSession {
	private static final Size DEFAULT_SIZE = new Size(1280, 720);

	/* one call of capture() or setRepeatingRequest() */
	private static final class Sequence {
		List<CaptureRequest> requests;
		CaptureCallback callback;
		Executor executor;
		int id;
		int next;
		long lastFrame = -1;
	}

	private final AtlCameraDevice device;
	private final List<Surface> outputs;
	private final StateCallback stateCallback;
	private final Executor executor;

	private final ArrayDeque<Sequence> pending = new ArrayDeque<>();
	private Sequence repeating;
	private boolean closed;
	private boolean active;

	AtlCaptureSession(AtlCameraDevice device, List<Surface> outputs, StateCallback stateCallback, Executor executor) {
		this.device = device;
		this.outputs = outputs;
		this.stateCallback = stateCallback;
		this.executor = executor;
	}

	void configured() {
		executor.execute(new Runnable() {
			@Override
			public void run() {
				System.err.println("ATLTRACE onConfigured " + stateCallback);
				stateCallback.onConfigured(AtlCaptureSession.this);
				System.err.println("ATLTRACE onConfigured returned, executor " + executor);
				stateCallback.onReady(AtlCaptureSession.this);
			}
		});
	}

	@Override
	public CameraDevice getDevice() {
		return device;
	}

	boolean hasRequests() {
		return !closed && (repeating != null || !pending.isEmpty());
	}

	/* the camera's mode: the largest target the preview and the analysis need */
	Size streamSize(Size largest) {
		Size preview = null;
		Size still = null;
		for (Surface surface : outputs) {
			ImageReader reader = surface.atlImageReader();
			Size size = reader != null ? new Size(reader.getWidth(), reader.getHeight()) : surface.atlBufferSize();
			if (size == null)
				continue;
			if (reader != null && reader.getImageFormat() == ImageFormat.JPEG)
				still = larger(still, size);
			else
				preview = larger(preview, size);
		}
		Size size = preview != null ? preview : still != null ? still : DEFAULT_SIZE;
		return new Size(Math.min(size.getWidth(), largest.getWidth()), Math.min(size.getHeight(), largest.getHeight()));
	}

	/* the size the still capture that is next in line needs, null when none is */
	Size stillSize(Size largest) {
		Sequence next = pending.peek();
		if (closed || next == null)
			return null;
		Size still = null;
		for (Surface surface : next.requests.get(next.next % next.requests.size()).atlTargets()) {
			ImageReader reader = surface.atlImageReader();
			if (reader != null && reader.getImageFormat() == ImageFormat.JPEG)
				still = larger(still, new Size(reader.getWidth(), reader.getHeight()));
		}
		if (still == null)
			return null;
		return new Size(Math.min(still.getWidth(), largest.getWidth()), Math.min(still.getHeight(), largest.getHeight()));
	}

	static Size larger(Size a, Size b) {
		return a != null && (long)a.getWidth() * a.getHeight() >= (long)b.getWidth() * b.getHeight() ? a : b;
	}

	private Sequence sequence(List<CaptureRequest> requests, CaptureCallback callback, Executor callbackExecutor) {
		if (closed)
			throw new IllegalStateException("Session has been closed");
		if (requests.isEmpty())
			throw new IllegalArgumentException("no request");
		for (CaptureRequest request : requests) {
			if (request.atlTargets().isEmpty())
				throw new IllegalArgumentException("request has no target");
			if (!outputs.containsAll(request.atlTargets()))
				throw new IllegalArgumentException("request targets a surface that is not an output of the session");
		}
		Sequence sequence = new Sequence();
		sequence.requests = new ArrayList<>(requests);
		sequence.callback = callback;
		sequence.executor = callbackExecutor;
		sequence.id = device.nextSequence();
		return sequence;
	}

	private static List<CaptureRequest> one(CaptureRequest request) {
		List<CaptureRequest> requests = new ArrayList<>();
		requests.add(request);
		return requests;
	}

	private int submit(List<CaptureRequest> requests, CaptureCallback callback, Executor callbackExecutor, boolean repeat) {
		System.err.println("ATLTRACE submit repeat=" + repeat + " " + requests.size());
		synchronized (device) {
			Sequence sequence = sequence(requests, callback, callbackExecutor);
			if (repeat) {
				finish(repeating);
				repeating = sequence;
			} else {
				pending.add(sequence);
			}
			if (!active) {
				active = true;
				executor.execute(new Runnable() {
					@Override
					public void run() {
						stateCallback.onActive(AtlCaptureSession.this);
					}
				});
			}
			device.notifyAll();
			return sequence.id;
		}
	}

	private static Executor executorFor(CaptureCallback callback, android.os.Handler handler) {
		return callback == null ? null : CameraManager.atlExecutor(handler);
	}

	@Override
	public int capture(CaptureRequest request, CaptureCallback listener, android.os.Handler handler) throws CameraAccessException {
		return submit(one(request), listener, executorFor(listener, handler), false);
	}

	@Override
	public int captureBurst(List<CaptureRequest> requests, CaptureCallback listener, android.os.Handler handler) throws CameraAccessException {
		return submit(requests, listener, executorFor(listener, handler), false);
	}

	@Override
	public int setRepeatingRequest(CaptureRequest request, CaptureCallback listener, android.os.Handler handler) throws CameraAccessException {
		return submit(one(request), listener, executorFor(listener, handler), true);
	}

	@Override
	public int setRepeatingBurst(List<CaptureRequest> requests, CaptureCallback listener, android.os.Handler handler) throws CameraAccessException {
		return submit(requests, listener, executorFor(listener, handler), true);
	}

	@Override
	public int captureSingleRequest(CaptureRequest request, Executor callbackExecutor, CaptureCallback listener) throws CameraAccessException {
		return submit(one(request), listener, callbackExecutor, false);
	}

	@Override
	public int captureBurstRequests(List<CaptureRequest> requests, Executor callbackExecutor, CaptureCallback listener) throws CameraAccessException {
		return submit(requests, listener, callbackExecutor, false);
	}

	@Override
	public int setSingleRepeatingRequest(CaptureRequest request, Executor callbackExecutor, CaptureCallback listener) throws CameraAccessException {
		return submit(one(request), listener, callbackExecutor, true);
	}

	@Override
	public int setRepeatingBurstRequests(List<CaptureRequest> requests, Executor callbackExecutor, CaptureCallback listener) throws CameraAccessException {
		return submit(requests, listener, callbackExecutor, true);
	}

	/* a repeating sequence that ends: completed if it produced a frame, else aborted */
	private void finish(final Sequence sequence) {
		if (sequence == null || sequence.callback == null)
			return;
		sequence.executor.execute(new Runnable() {
			@Override
			public void run() {
				if (sequence.lastFrame >= 0)
					sequence.callback.onCaptureSequenceCompleted(AtlCaptureSession.this, sequence.id, sequence.lastFrame);
				else
					sequence.callback.onCaptureSequenceAborted(AtlCaptureSession.this, sequence.id);
			}
		});
	}

	private void idle() {
		if (!active || repeating != null || !pending.isEmpty())
			return;
		active = false;
		executor.execute(new Runnable() {
			@Override
			public void run() {
				stateCallback.onReady(AtlCaptureSession.this);
			}
		});
	}

	@Override
	public void stopRepeating() throws CameraAccessException {
		synchronized (device) {
			if (closed)
				throw new IllegalStateException("Session has been closed");
			finish(repeating);
			repeating = null;
			idle();
		}
	}

	@Override
	public void abortCaptures() throws CameraAccessException {
		synchronized (device) {
			if (closed)
				throw new IllegalStateException("Session has been closed");
			abortLocked();
			idle();
		}
	}

	private void abortLocked() {
		for (final Sequence sequence : pending) {
			if (sequence.callback == null)
				continue;
			for (int i = sequence.next; i < sequence.requests.size(); i++) {
				final CaptureFailure failure = new CaptureFailure(sequence.requests.get(i), CaptureFailure.REASON_FLUSHED, sequence.id, -1);
				sequence.executor.execute(new Runnable() {
					@Override
					public void run() {
						sequence.callback.onCaptureFailed(AtlCaptureSession.this, failure.getRequest(), failure);
					}
				});
			}
			finish(sequence);
		}
		pending.clear();
		finish(repeating);
		repeating = null;
	}

	@Override
	public void close() {
		synchronized (device) {
			closeLocked();
			device.notifyAll();
		}
	}

	void closeLocked() {
		if (closed)
			return;
		abortLocked();
		closed = true;
		executor.execute(new Runnable() {
			@Override
			public void run() {
				stateCallback.onClosed(AtlCaptureSession.this);
			}
		});
	}

	/* on the camera's thread: the next request gets this frame */
	void deliver(long frame, final long timestamp, final long frameNumber, AtlCameraDevice camera) {
		final Sequence sequence;
		final CaptureRequest request;
		boolean last = false;
		synchronized (device) {
			/* a still that came in meanwhile waits for the stream to suit it */
			if (closed || !camera.ready(this))
				return;
			sequence = pending.isEmpty() ? repeating : pending.peek();
			if (sequence == null)
				return;
			request = sequence.requests.get(sequence.next % sequence.requests.size());
			sequence.next++;
			sequence.lastFrame = frameNumber;
			if (sequence != repeating && sequence.next == sequence.requests.size()) {
				pending.poll();
				last = true;
			}
		}
		final CaptureCallback callback = sequence.callback;
		if (callback != null) {
			sequence.executor.execute(new Runnable() {
				@Override
				public void run() {
					callback.onCaptureStarted(AtlCaptureSession.this, request, timestamp, frameNumber);
				}
			});
		}
		for (final Surface target : request.atlTargets()) {
			if (!camera.fill(target, frame, timestamp, request) && callback != null) {
				sequence.executor.execute(new Runnable() {
					@Override
					public void run() {
						callback.onCaptureBufferLost(AtlCaptureSession.this, request, target, frameNumber);
					}
				});
			}
		}
		if (callback != null) {
			final TotalCaptureResult result = result(request, sequence.id, timestamp, frameNumber);
			sequence.executor.execute(new Runnable() {
				@Override
				public void run() {
					callback.onCaptureCompleted(AtlCaptureSession.this, request, result);
				}
			});
		}
		if (last) {
			finish(sequence);
			synchronized (device) {
				idle();
			}
		}
	}

	/* the settings as requested, with exposure and white balance settled and no autofocus */
	private TotalCaptureResult result(CaptureRequest request, int sequenceId, long timestamp, long frameNumber) {
		TotalCaptureResult result = new TotalCaptureResult(request, device.getId(), sequenceId, frameNumber);
		for (CaptureRequest.Key<?> key : request.getKeys())
			copy(request, result, key);
		result.atlSet(CaptureResult.SENSOR_TIMESTAMP, timestamp);
		result.atlSet(CaptureResult.CONTROL_AE_STATE, CameraMetadata.CONTROL_AE_STATE_CONVERGED);
		result.atlSet(CaptureResult.CONTROL_AF_STATE, CameraMetadata.CONTROL_AF_STATE_INACTIVE);
		result.atlSet(CaptureResult.CONTROL_AWB_STATE, CameraMetadata.CONTROL_AWB_STATE_CONVERGED);
		result.atlSet(CaptureResult.FLASH_STATE, CameraMetadata.FLASH_STATE_UNAVAILABLE);
		return result;
	}

	/* a result's key of the same name has the same type */
	private static <T> void copy(CaptureRequest request, CaptureResult result, CaptureRequest.Key<T> key) {
		result.atlSet(new CaptureResult.Key<T>(key.getName()), request.get(key));
	}
}
