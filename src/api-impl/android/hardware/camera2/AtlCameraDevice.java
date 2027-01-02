package android.hardware.camera2;

import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.media.ImageReader;
import android.os.Handler;
import android.util.Range;
import android.util.Size;
import android.view.Surface;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/*
 * An open camera. Its thread runs the stream while the session has requests, and fills each
 * request's targets with one frame. App code only runs on the app's executors. The device's
 * monitor guards the session, its requests and "closed".
 */
final class AtlCameraDevice extends CameraDevice implements Runnable {
	private static final long FRAME_WAIT_MS = 200;
	/* the software ISP of a phone can take seconds for the first frame */
	private static final long NO_FRAME_ERROR_NS = 10000000000L;
	/* frames a new stream drops before a still: exposure and white balance settle */
	private static final int SETTLE_FRAMES = 4;

	private final AtlCameras.Camera camera;
	private final Executor executor;
	private final StateCallback callback;

	private AtlCaptureSession session;
	private boolean closed;
	private int nextSequence;

	AtlCameraDevice(AtlCameras.Camera camera, Executor executor, StateCallback callback) {
		this.camera = camera;
		this.executor = executor;
		this.callback = callback;
	}

	void start() {
		new Thread(this, "camera " + camera.id).start();
		executor.execute(new Runnable() {
			@Override
			public void run() {
				callback.onOpened(AtlCameraDevice.this);
			}
		});
	}

	@Override
	public String getId() {
		return camera.id;
	}

	private void checkOpen() throws CameraAccessException {
		if (closed)
			throw new IllegalStateException("CameraDevice was already closed");
	}

	@Override
	public CaptureRequest.Builder createCaptureRequest(int templateType) throws CameraAccessException {
		System.err.println("ATLTRACE createCaptureRequest " + templateType);
		if (templateType < TEMPLATE_PREVIEW || templateType > TEMPLATE_MANUAL)
			throw new IllegalArgumentException("unknown template " + templateType);
		synchronized (this) {
			checkOpen();
		}
		CaptureRequest.Builder builder = new CaptureRequest.Builder();
		/* the templates' numbers are the capture intents' */
		builder.set(CaptureRequest.CONTROL_CAPTURE_INTENT, templateType);
		builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO);
		builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON);
		builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF);
		builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO);
		builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, new Range<>(15, 30));
		builder.set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF);
		builder.set(CaptureRequest.JPEG_ORIENTATION, 0);
		builder.set(CaptureRequest.JPEG_QUALITY, (byte)95);
		return builder;
	}

	@Override
	public void createCaptureSession(List<Surface> outputs, CameraCaptureSession.StateCallback stateCallback, Handler handler) throws CameraAccessException {
		configure(new ArrayList<>(outputs), stateCallback, CameraManager.atlExecutor(handler));
	}

	@Override
	public void createCaptureSessionByOutputConfigurations(List<OutputConfiguration> configurations, CameraCaptureSession.StateCallback stateCallback, Handler handler) throws CameraAccessException {
		configure(surfaces(configurations), stateCallback, CameraManager.atlExecutor(handler));
	}

	@Override
	public void createCaptureSession(SessionConfiguration config) throws CameraAccessException {
		if (config.getSessionType() != SessionConfiguration.SESSION_REGULAR)
			throw new IllegalArgumentException("no high speed capture");
		configure(surfaces(config.getOutputConfigurations()), config.getStateCallback(), config.getExecutor());
	}

	private static List<Surface> surfaces(List<OutputConfiguration> configurations) {
		List<Surface> surfaces = new ArrayList<>();
		for (OutputConfiguration configuration : configurations)
			surfaces.addAll(configuration.getSurfaces());
		return surfaces;
	}

	private void configure(List<Surface> outputs, CameraCaptureSession.StateCallback stateCallback, Executor sessionExecutor) throws CameraAccessException {
		System.err.println("ATLTRACE configure " + outputs + " " + sessionExecutor);
		for (Surface surface : outputs) {
			if (surface == null || !surface.isValid())
				throw new IllegalArgumentException("invalid output surface " + surface);
		}
		AtlCaptureSession created = new AtlCaptureSession(this, outputs, stateCallback, sessionExecutor);
		synchronized (this) {
			checkOpen();
			if (session != null)
				session.closeLocked();
			session = created;
			notifyAll();
		}
		created.configured();
	}

	int nextSequence() {
		return nextSequence++;
	}

	@Override
	public void close() {
		synchronized (this) {
			if (closed)
				return;
			closed = true;
			if (session != null)
				session.closeLocked();
			notifyAll();
		}
		CameraManager.closed(this);
		executor.execute(new Runnable() {
			@Override
			public void run() {
				callback.onClosed(AtlCameraDevice.this);
			}
		});
	}

	/* the app opened this camera again */
	void disconnect() {
		executor.execute(new Runnable() {
			@Override
			public void run() {
				callback.onDisconnected(AtlCameraDevice.this);
			}
		});
		close();
	}

	private void fail() {
		executor.execute(new Runnable() {
			@Override
			public void run() {
				callback.onError(AtlCameraDevice.this, StateCallback.ERROR_CAMERA_DEVICE);
			}
		});
		close();
	}

	/* the camera's thread */

	private long stream;
	private AtlCaptureSession streaming;
	private Size streamingSize;
	private int streamFrames;
	private final Map<Surface, Long> widgets = new HashMap<>();

	@Override
	public void run() {
		long frameNumber = 0;
		long lastFrame = 0;
		try {
			while (true) {
				AtlCaptureSession current;
				Size size;
				synchronized (this) {
					while (!closed && (session == null || !session.hasRequests())) {
						stopStream();
						wait();
					}
					if (closed)
						return;
					current = session;
					size = wantedSize(current);
				}
				if (current != streaming || !size.equals(streamingSize))
					stopStream();
				if (stream == 0) {
					stream = AtlCameraNative.nativeOpen(camera.serial, camera.name, size.getWidth(), size.getHeight(), AtlCameras.PORTAL);
					streaming = current;
					streamingSize = size;
					streamFrames = 0;
					lastFrame = System.nanoTime();
					if (stream == 0) {
						fail();
						return;
					}
				}
				long frame = AtlCameraNative.nativeFrame(stream, FRAME_WAIT_MS);
				if (frame == 0) {
					if (AtlCameraNative.nativeFailed(stream) || System.nanoTime() - lastFrame > NO_FRAME_ERROR_NS) {
						System.err.println("ATL: camera " + camera.id + " gives no frames");
						fail();
						return;
					}
					continue;
				}
				lastFrame = System.nanoTime();
				streamFrames++;
				try {
					current.deliver(frame, lastFrame, frameNumber++, this);
				} finally {
					AtlCameraNative.nativeReleaseFrame(frame);
				}
			}
		} catch (InterruptedException e) {
			close();
		} finally {
			stopStream();
		}
	}

	/* the size for the preview and analysis, or larger while a still capture is next */
	private Size wantedSize(AtlCaptureSession current) {
		Size size = current.streamSize(camera.largest);
		Size still = current.stillSize(camera.largest);
		return still == null ? size : AtlCaptureSession.larger(size, still);
	}

	/* whether a frame of the running stream may serve the next request; under the monitor */
	boolean ready(AtlCaptureSession current) {
		if (current != streaming)
			return false;
		if (current.stillSize(camera.largest) == null)
			return true;
		return wantedSize(current).equals(streamingSize) && streamFrames > SETTLE_FRAMES;
	}

	private void stopStream() {
		if (stream != 0)
			AtlCameraNative.nativeClose(stream);
		stream = 0;
		streaming = null;
		streamingSize = null;
		for (long ref : widgets.values())
			AtlCameraNative.nativeUnrefWidget(ref);
		widgets.clear();
	}

	/* one frame into one target; false when the target got nothing */
	boolean fill(Surface target, long frame, long timestamp, CaptureRequest request) {
		if (!target.isValid())
			return false;
		ImageReader reader = target.atlImageReader();
		if (reader != null)
			return ImageFiller.fill(reader, frame, timestamp, request);
		if (target.widget == 0)
			return true; /* a SurfaceTexture of the app's own: nothing reads it here */
		Long ref = widgets.get(target);
		if (ref == null) {
			ref = AtlCameraNative.nativeRefWidget(target.widget);
			widgets.put(target, ref);
		}
		Size size = target.atlBufferSize();
		/* Android turns and mirrors what goes to a preview surface */
		return AtlCameraNative.nativeRender(frame, ref, size == null ? 0 : size.getWidth(), size == null ? 0 : size.getHeight(),
		                                    camera.orientation, camera.facing == CameraMetadata.LENS_FACING_FRONT);
	}
}
