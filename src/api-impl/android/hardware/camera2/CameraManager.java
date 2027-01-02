package android.hardware.camera2;

import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;

/* cameras on PipeWire (docs/camera.md) */
public class CameraManager {
	/* every Context has its own manager: callbacks and open cameras are the process's */
	private static final Map<AvailabilityCallback, Executor> availability = new LinkedHashMap<>();
	private static final Map<String, AtlCameraDevice> open = new LinkedHashMap<>();

	public String[] getCameraIdList() throws CameraAccessException {
		List<AtlCameras.Camera> cameras = AtlCameras.list();
		String[] ids = new String[cameras.size()];
		for (int i = 0; i < ids.length; i++)
			ids[i] = cameras.get(i).id;
		return ids;
	}

	public CameraCharacteristics getCameraCharacteristics(String cameraId) throws CameraAccessException {
		return AtlCameras.find(cameraId).characteristics;
	}

	public Set<Set<String>> getConcurrentCameraIds() throws CameraAccessException {
		return Collections.emptySet();
	}

	public void openCamera(String cameraId, CameraDevice.StateCallback callback, Handler handler) throws CameraAccessException {
		openCamera(cameraId, atlExecutor(handler), callback);
	}

	public void openCamera(String cameraId, Executor executor, CameraDevice.StateCallback callback) throws CameraAccessException {
		if (executor == null || callback == null)
			throw new IllegalArgumentException("executor and callback must not be null");
		if (!AtlCameras.permitted())
			throw new SecurityException("openCamera needs android.permission.CAMERA");
		AtlCameras.Camera camera = AtlCameras.find(cameraId);
		AtlCameraDevice previous;
		AtlCameraDevice device = new AtlCameraDevice(camera, executor, callback);
		synchronized (open) {
			previous = open.put(cameraId, device);
		}
		if (previous != null)
			previous.disconnect();
		else
			notifyAvailability(cameraId, false);
		device.start();
	}

	static void closed(AtlCameraDevice device) {
		String id = device.getId();
		synchronized (open) {
			if (open.get(id) != device)
				return;
			open.remove(id);
		}
		notifyAvailability(id, true);
	}

	/* the Executor for a Handler argument: null is the calling thread's Looper */
	static Executor atlExecutor(Handler handler) {
		if (handler == null) {
			if (Looper.myLooper() == null)
				throw new IllegalArgumentException("no handler given and the thread has no Looper");
			handler = new Handler(Looper.myLooper());
		}
		final Handler target = handler;
		return new Executor() {
			@Override
			public void execute(Runnable command) {
				target.post(command);
			}
		};
	}

	private static void notifyAvailability(final String id, final boolean available) {
		List<Map.Entry<AvailabilityCallback, Executor>> callbacks;
		synchronized (availability) {
			callbacks = new ArrayList<>(availability.entrySet());
		}
		for (Map.Entry<AvailabilityCallback, Executor> entry : callbacks)
			report(entry.getKey(), entry.getValue(), id, available);
	}

	private static void report(final AvailabilityCallback callback, Executor executor, final String id, final boolean available) {
		executor.execute(new Runnable() {
			@Override
			public void run() {
				if (available)
					callback.onCameraAvailable(id);
				else
					callback.onCameraUnavailable(id);
			}
		});
	}

	/* reports the cameras there are now; hotplugged ones are not reported */
	public void registerAvailabilityCallback(AvailabilityCallback callback, Handler handler) {
		registerAvailabilityCallback(atlExecutor(handler), callback);
	}

	public void registerAvailabilityCallback(Executor executor, AvailabilityCallback callback) {
		synchronized (availability) {
			availability.put(callback, executor);
		}
		for (AtlCameras.Camera camera : AtlCameras.list()) {
			boolean busy;
			synchronized (open) {
				busy = open.containsKey(camera.id);
			}
			report(callback, executor, camera.id, !busy);
		}
	}

	public void unregisterAvailabilityCallback(AvailabilityCallback callback) {
		synchronized (availability) {
			availability.remove(callback);
		}
	}

	/* no camera has a torch */
	public void registerTorchCallback(TorchCallback callback, Handler handler) {}

	public void registerTorchCallback(Executor executor, TorchCallback callback) {}

	public void unregisterTorchCallback(TorchCallback callback) {}

	public void setTorchMode(String cameraId, boolean enabled) throws CameraAccessException {
		AtlCameras.find(cameraId);
		throw new IllegalArgumentException("camera " + cameraId + " has no flash unit");
	}

	public static abstract class AvailabilityCallback {
		public void onCameraAvailable(String cameraId) {}

		public void onCameraUnavailable(String cameraId) {}

		public void onCameraAccessPrioritiesChanged() {}
	}

	public static abstract class TorchCallback {
		public void onTorchModeUnavailable(String cameraId) {}

		public void onTorchModeChanged(String cameraId, boolean enabled) {}
	}
}
