package de.nexumia.atl.camera;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.test.InstrumentationTestCase;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The camera through the portal of tests/camera/mock-portal.c. "atl.portal" says what the mock
 * answers. The app cannot reach PipeWire itself, only through the portal's connection.
 */
public class CameraPortalTest extends InstrumentationTestCase {
	private Context context() {
		return getInstrumentation().getTargetContext();
	}

	private int permission() {
		return context().checkSelfPermission(android.Manifest.permission.CAMERA);
	}

	private static void await(CountDownLatch latch, String what) throws InterruptedException {
		assertTrue("timed out: " + what, latch.await(20, TimeUnit.SECONDS));
	}

	public void testAskedThroughThePortal() throws Exception {
		boolean allow = "allow".equals(System.getenv("ATL_TEST_PORTAL_ANSWER"));
		CameraManager manager = (CameraManager)context().getSystemService(Context.CAMERA_SERVICE);
		HandlerThread thread = new HandlerThread("camera portal test");
		thread.start();
		Handler handler = new Handler(thread.getLooper());

		/* before the grant: a camera is there, but not to be opened */
		assertEquals(PackageManager.PERMISSION_DENIED, permission());
		assertEquals(Arrays.asList("0", "1"), Arrays.asList(manager.getCameraIdList()));
		assertTrue(context().getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY));
		final AtomicReference<CameraDevice> device = new AtomicReference<>();
		final CountDownLatch opened = new CountDownLatch(1);
		CameraDevice.StateCallback callback = new CameraDevice.StateCallback() {
			@Override
			public void onOpened(CameraDevice camera) {
				device.set(camera);
				opened.countDown();
			}

			@Override
			public void onDisconnected(CameraDevice camera) {}

			@Override
			public void onError(CameraDevice camera, int error) {}
		};
		try {
			manager.openCamera("0", callback, handler);
			fail("opened without the permission");
		} catch (SecurityException expected) {
		}

		Intent intent = new Intent(context(), CameraActivity.class);
		intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		final CameraActivity activity = (CameraActivity)getInstrumentation().startActivitySync(intent);
		activity.runOnUiThread(new Runnable() {
			@Override
			public void run() {
				activity.requestPermissions(new String[] {android.Manifest.permission.CAMERA}, 1);
			}
		});
		await(CameraActivity.answered, "the portal's answer");
		int wanted = allow ? PackageManager.PERMISSION_GRANTED : PackageManager.PERMISSION_DENIED;
		assertEquals(wanted, CameraActivity.answer);
		assertEquals(wanted, permission());
		if (!allow) {
			thread.quit();
			return;
		}

		/* the real cameras, and their frames */
		manager.openCamera("0", callback, handler);
		await(opened, "open");
		final ImageReader reader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2);
		final CountDownLatch frames = new CountDownLatch(5);
		reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
			@Override
			public void onImageAvailable(ImageReader source) {
				android.media.Image image = source.acquireLatestImage();
				if (image == null)
					return;
				image.close();
				frames.countDown();
			}
		}, handler);
		device.get().createCaptureSession(Arrays.asList(reader.getSurface()), new CameraCaptureSession.StateCallback() {
			@Override
			public void onConfigured(CameraCaptureSession session) {
				try {
					CaptureRequest.Builder builder = device.get().createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
					builder.addTarget(reader.getSurface());
					session.setRepeatingRequest(builder.build(), null, null);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			}

			@Override
			public void onConfigureFailed(CameraCaptureSession session) {}
		}, handler);
		await(frames, "frames");
		device.get().close();
		reader.close();
		thread.quit();
	}
}
