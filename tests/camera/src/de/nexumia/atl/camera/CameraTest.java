package de.nexumia.atl.camera;

import java.util.concurrent.Executor;
import android.hardware.camera2.params.SessionConfiguration;
import android.hardware.camera2.params.OutputConfiguration;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.test.InstrumentationTestCase;
import android.util.Size;
import android.view.Surface;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * camera2 against the virtual PipeWire cameras of tests/camera/run.sh (75 % color bars: light on
 * the left, dark on the right; a back camera with sensor orientation 90 and a front one).
 */
public class CameraTest extends InstrumentationTestCase {
	private HandlerThread thread;
	private Handler handler;
	private CameraManager manager;

	@Override
	protected void setUp() throws Exception {
		super.setUp();
		thread = new HandlerThread("camera test");
		thread.start();
		handler = new Handler(thread.getLooper());
		manager = (CameraManager)getInstrumentation().getTargetContext().getSystemService(Context.CAMERA_SERVICE);
	}

	@Override
	protected void tearDown() throws Exception {
		thread.quit();
		super.tearDown();
	}

	private static void await(CountDownLatch latch, String what) throws InterruptedException {
		assertTrue("timed out: " + what, latch.await(20, TimeUnit.SECONDS));
	}

	public void testCameraList() throws Exception {
		assertEquals(Arrays.asList("0", "1"), Arrays.asList(manager.getCameraIdList()));
		CameraCharacteristics back = manager.getCameraCharacteristics("0");
		CameraCharacteristics front = manager.getCameraCharacteristics("1");
		assertEquals(Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK), back.get(CameraCharacteristics.LENS_FACING));
		assertEquals(Integer.valueOf(CameraCharacteristics.LENS_FACING_FRONT), front.get(CameraCharacteristics.LENS_FACING));
		assertEquals(Integer.valueOf(90), back.get(CameraCharacteristics.SENSOR_ORIENTATION));
		assertEquals(Integer.valueOf(270), front.get(CameraCharacteristics.SENSOR_ORIENTATION));
		assertEquals(Integer.valueOf(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED),
		             back.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL));
		StreamConfigurationMap map = back.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
		for (Size[] sizes : Arrays.asList(map.getOutputSizes(ImageFormat.YUV_420_888), map.getOutputSizes(ImageFormat.JPEG),
		                                  map.getOutputSizes(android.graphics.SurfaceTexture.class)))
			assertTrue(Arrays.asList(sizes).contains(new Size(640, 480)));
		PackageManager packages = getInstrumentation().getTargetContext().getPackageManager();
		assertTrue(packages.hasSystemFeature(PackageManager.FEATURE_CAMERA));
		assertTrue(packages.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT));
		assertTrue(packages.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY));
		assertEquals(PackageManager.PERMISSION_GRANTED,
		             getInstrumentation().getTargetContext().checkSelfPermission(android.Manifest.permission.CAMERA));
	}

	public void testAvailability() throws Exception {
		final List<String> available = new ArrayList<>();
		final CountDownLatch both = new CountDownLatch(2);
		CameraManager.AvailabilityCallback callback = new CameraManager.AvailabilityCallback() {
			@Override
			public void onCameraAvailable(String id) {
				available.add(id);
				both.countDown();
			}
		};
		manager.registerAvailabilityCallback(callback, handler);
		await(both, "availability");
		manager.unregisterAvailabilityCallback(callback);
		assertEquals(Arrays.asList("0", "1"), available);
	}

	/* CameraX asks it whether the camera is disabled */
	public void testDevicePolicy() throws Exception {
		android.app.admin.DevicePolicyManager policy = (android.app.admin.DevicePolicyManager)
		        getInstrumentation().getTargetContext().getSystemService(Context.DEVICE_POLICY_SERVICE);
		assertFalse(policy.getCameraDisabled(null));
	}

	public void testUnknownCamera() throws Exception {
		try {
			manager.getCameraCharacteristics("7");
			fail("no exception");
		} catch (IllegalArgumentException expected) {
		}
	}

	private CameraDevice open(String id) throws Exception {
		final AtomicReference<CameraDevice> device = new AtomicReference<>();
		final CountDownLatch opened = new CountDownLatch(1);
		manager.openCamera(id, new CameraDevice.StateCallback() {
			@Override
			public void onOpened(CameraDevice camera) {
				device.set(camera);
				opened.countDown();
			}

			@Override
			public void onDisconnected(CameraDevice camera) {}

			@Override
			public void onError(CameraDevice camera, int error) {}
		}, handler);
		await(opened, "open");
		return device.get();
	}

	private CameraCaptureSession session(CameraDevice device, Surface... surfaces) throws Exception {
		final AtomicReference<CameraCaptureSession> session = new AtomicReference<>();
		final CountDownLatch configured = new CountDownLatch(1);
		device.createCaptureSession(Arrays.asList(surfaces), new CameraCaptureSession.StateCallback() {
			@Override
			public void onConfigured(CameraCaptureSession created) {
				session.set(created);
				configured.countDown();
			}

			@Override
			public void onConfigureFailed(CameraCaptureSession failed) {}
		}, handler);
		await(configured, "configure");
		return session.get();
	}

	private static CaptureRequest preview(CameraDevice device, Surface... targets) throws Exception {
		CaptureRequest.Builder builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
		for (Surface target : targets)
			builder.addTarget(target);
		return builder.build();
	}

	/* average of the luma around a point */
	private static int luma(Image image, float x, float y) {
		Image.Plane plane = image.getPlanes()[0];
		ByteBuffer buffer = plane.getBuffer();
		int cx = (int)(image.getWidth() * x);
		int cy = (int)(image.getHeight() * y);
		return buffer.get(cy * plane.getRowStride() + cx * plane.getPixelStride()) & 0xff;
	}

	public void testFramesToImageReader() throws Exception {
		CameraDevice device = open("0");
		final ImageReader reader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2);
		final CountDownLatch frames = new CountDownLatch(10);
		final List<Long> timestamps = new ArrayList<>();
		final AtomicReference<String> failure = new AtomicReference<>();
		reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
			@Override
			public void onImageAvailable(ImageReader source) {
				Image image = source.acquireLatestImage();
				if (image == null)
					return;
				try {
					assertEquals(ImageFormat.YUV_420_888, image.getFormat());
					assertEquals(640, image.getWidth());
					assertEquals(480, image.getHeight());
					assertEquals(3, image.getPlanes().length);
					assertTrue("left bar " + luma(image, 0.07f, 0.3f) + ", right bar " + luma(image, 0.93f, 0.3f),
					           luma(image, 0.07f, 0.3f) > luma(image, 0.93f, 0.3f) + 80);
					timestamps.add(image.getTimestamp());
				} catch (Throwable t) {
					failure.set(t.toString());
				} finally {
					image.close();
				}
				frames.countDown();
			}
		}, handler);
		CameraCaptureSession session = session(device, reader.getSurface());
		final CountDownLatch completed = new CountDownLatch(10);
		final List<Long> started = new ArrayList<>();
		int sequence = session.setRepeatingRequest(preview(device, reader.getSurface()), new CameraCaptureSession.CaptureCallback() {
			@Override
			public void onCaptureStarted(CameraCaptureSession s, CaptureRequest request, long timestamp, long frame) {
				started.add(timestamp);
			}

			@Override
			public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest request, TotalCaptureResult result) {
				assertNotNull(result.get(CaptureResult.SENSOR_TIMESTAMP));
				completed.countDown();
			}
		}, handler);
		assertTrue(sequence >= 0);
		await(frames, "frames");
		await(completed, "results");
		assertNull(failure.get(), failure.get());
		for (Long timestamp : timestamps)
			assertTrue("the image's timestamp is a capture's", started.contains(timestamp));
		session.stopRepeating();
		session.close();
		device.close();
		reader.close();
	}

	public void testSingleCaptureAndReopen() throws Exception {
		for (String id : new String[] {"1", "0", "1"}) {
			CameraDevice device = open(id);
			ImageReader reader = ImageReader.newInstance(320, 240, ImageFormat.YUV_420_888, 2);
			final CountDownLatch image = new CountDownLatch(1);
			reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
				@Override
				public void onImageAvailable(ImageReader source) {
					image.countDown();
				}
			}, handler);
			CameraCaptureSession session = session(device, reader.getSurface());
			final CountDownLatch sequence = new CountDownLatch(1);
			session.capture(preview(device, reader.getSurface()), new CameraCaptureSession.CaptureCallback() {
				@Override
				public void onCaptureSequenceCompleted(CameraCaptureSession s, int sequenceId, long frameNumber) {
					sequence.countDown();
				}
			}, handler);
			await(image, "image of camera " + id);
			await(sequence, "sequence of camera " + id);
			device.close();
			reader.close();
		}
	}

	/* a still larger than the preview, and the preview goes on afterwards */
	public void testStillCapture() throws Exception {
		CameraDevice device = open("0");
		final ImageReader preview = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2);
		final ImageReader still = ImageReader.newInstance(1280, 960, ImageFormat.JPEG, 1);
		final AtomicReference<CountDownLatch> frames = new AtomicReference<>(new CountDownLatch(3));
		final AtomicReference<String> failure = new AtomicReference<>();
		preview.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
			@Override
			public void onImageAvailable(ImageReader source) {
				Image image = source.acquireLatestImage();
				if (image == null)
					return;
				ByteBuffer buffer = image.getPlanes()[0].getBuffer();
				if (buffer.remaining() != 640 * 480)
					failure.set("a buffer with " + buffer.remaining() + " bytes left");
				buffer.position(buffer.limit()); /* reading it through must not affect the next image */
				image.close();
				frames.get().countDown();
			}
		}, handler);
		final AtomicReference<byte[]> jpeg = new AtomicReference<>();
		final CountDownLatch taken = new CountDownLatch(1);
		still.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
			@Override
			public void onImageAvailable(ImageReader source) {
				Image image = source.acquireNextImage();
				ByteBuffer buffer = image.getPlanes()[0].getBuffer();
				byte[] bytes = new byte[buffer.remaining()];
				buffer.get(bytes);
				image.close();
				jpeg.set(bytes);
				taken.countDown();
			}
		}, handler);
		CameraCaptureSession session = session(device, preview.getSurface(), still.getSurface());
		session.setRepeatingRequest(preview(device, preview.getSurface()), null, handler);
		await(frames.get(), "preview frames");
		for (int shot = 0; shot < 2; shot++) {
			CaptureRequest.Builder builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
			builder.addTarget(still.getSurface());
			builder.set(CaptureRequest.JPEG_ORIENTATION, 90);
			session.capture(builder.build(), null, handler);
			if (shot == 0) {
				await(taken, "still");
				frames.set(new CountDownLatch(3));
				await(frames.get(), "preview frames after the still");
			}
		}
		assertNull(failure.get(), failure.get());
		byte[] bytes = jpeg.get();
		assertEquals((byte)0xff, bytes[0]);
		assertEquals((byte)0xd8, bytes[1]);
		assertEquals("Exif", new String(bytes, 6, 4, "US-ASCII"));
		assertEquals("orientation tag for 90 degrees", 6, bytes[2 + 4 + 6 + 8 + 2 + 9]);
		android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
		assertEquals("stored in the sensor's orientation", "1280x960", bitmap.getWidth() + "x" + bitmap.getHeight());
		assertTrue("left bar brighter than the right one",
		           brightness(bitmap.getPixel(90, 200)) > brightness(bitmap.getPixel(1190, 200)) + 200);
		device.close();
		preview.close();
		still.close();
	}

	private CameraActivity activity() {
		Intent intent = new Intent(getInstrumentation().getTargetContext(), CameraActivity.class);
		intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		return (CameraActivity)getInstrumentation().startActivitySync(intent);
	}

	private static int brightness(int color) {
		return Color.red(color) + Color.green(color) + Color.blue(color);
	}

	/* as CameraX binds preview, analysis and still capture: three outputs, given as a SessionConfiguration */
	public void testThreeStreams() throws Exception {
		final CameraActivity activity = activity();
		await(CameraActivity.surface, "SurfaceView");
		CameraDevice device = open("0");
		final ImageReader analysis = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 4);
		final ImageReader still = ImageReader.newInstance(1280, 960, ImageFormat.JPEG, 2);
		final CountDownLatch frames = new CountDownLatch(5);
		analysis.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
			@Override
			public void onImageAvailable(ImageReader source) {
				Image image = source.acquireLatestImage();
				if (image == null)
					return;
				image.close();
				frames.countDown();
			}
		}, handler);
		List<OutputConfiguration> outputs = new ArrayList<>();
		for (Surface surface : new Surface[] {activity.surfaceView.getHolder().getSurface(), analysis.getSurface(), still.getSurface()})
			outputs.add(new OutputConfiguration(surface));
		final AtomicReference<CameraCaptureSession> session = new AtomicReference<>();
		final CountDownLatch configured = new CountDownLatch(1);
		device.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR, outputs, new Executor() {
			@Override
			public void execute(Runnable command) {
				handler.post(command);
			}
		}, new CameraCaptureSession.StateCallback() {
			@Override
			public void onConfigured(CameraCaptureSession created) {
				session.set(created);
				configured.countDown();
			}

			@Override
			public void onConfigureFailed(CameraCaptureSession failed) {}
		}));
		await(configured, "configure");
		session.get().setRepeatingRequest(preview(device, activity.surfaceView.getHolder().getSurface(), analysis.getSurface()), null, handler);
		await(frames, "analysis frames");
		device.close();
		analysis.close();
		still.close();
	}

	/* a preview surface shows the sensor's frame turned upright: the back camera's left is up */
	public void testPreviewSurfaces() throws Exception {
		final CameraActivity activity = activity();
		await(CameraActivity.texture, "TextureView");
		await(CameraActivity.surface, "SurfaceView");
		assertEquals("SurfaceHolder.setFixedSize", 640, activity.surfaceWidth);
		assertEquals(480, activity.surfaceHeight);
		activity.textureView.getSurfaceTexture().setDefaultBufferSize(640, 480);
		Surface texture = new Surface(activity.textureView.getSurfaceTexture());
		Surface surface = activity.surfaceView.getHolder().getSurface();
		CameraDevice device = open("0");
		CameraCaptureSession session = session(device, texture, surface);
		final CountDownLatch completed = new CountDownLatch(15);
		session.setRepeatingRequest(preview(device, texture, surface), new CameraCaptureSession.CaptureCallback() {
			@Override
			public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest request, TotalCaptureResult result) {
				completed.countDown();
			}
		}, handler);
		await(completed, "preview frames");
		Bitmap bitmap = null;
		for (int i = 0; i < 100; i++) {
			bitmap = activity.textureView.getBitmap(48, 64);
			if (brightness(bitmap.getPixel(24, 3)) > brightness(bitmap.getPixel(24, 60)) + 200)
				break;
			Thread.sleep(100);
		}
		assertTrue("top " + Integer.toHexString(bitmap.getPixel(24, 3)) + ", bottom " + Integer.toHexString(bitmap.getPixel(24, 60)),
		           brightness(bitmap.getPixel(24, 3)) > brightness(bitmap.getPixel(24, 60)) + 200);
		device.close();
	}
}
