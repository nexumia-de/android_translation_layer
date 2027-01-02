package de.nexumia.atl.camerax;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Log;
import android.util.Size;
import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import com.google.common.util.concurrent.ListenableFuture;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Binds the three use cases a scanning and photo screen has and says on stdout what arrived:
 * "camerax: analysis ...", "camerax: preview streaming", "camerax: capture ..." and at the end
 * "camerax: done" or "camerax: failed ...". "-e mode=texture" previews in a TextureView.
 */
public class MainActivity extends ComponentActivity {
	private static final int ANALYSED = 10;

	private PreviewView preview;
	private ImageCapture capture;
	private int frames;
	private boolean analysed;
	private boolean streaming;
	private boolean captured;
	private boolean taking;

	private static void say(String what) {
		System.out.println("camerax: " + what);
	}

	private static void failed(String what, Throwable error) {
		say("failed " + what + ": " + error);
		Log.e("camerax", what, error);
	}

	@Override
	protected void onCreate(Bundle state) {
		super.onCreate(state);
		watch();
		preview = new PreviewView(this);
		if ("texture".equals(getIntent().getStringExtra("mode")))
			preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
		setContentView(preview);
		preview.getPreviewStreamState().observe(this, stream -> {
			if (stream == PreviewView.StreamState.STREAMING && !streaming) {
				streaming = true;
				say("preview streaming");
				finished();
			}
		});
		if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
			start();
		else
			requestPermissions(new String[] {Manifest.permission.CAMERA}, 1);
	}

	/* a run that hangs says where: every thread's stack, well before the test gives up */
	private void watch() {
		Thread watchdog = new Thread(() -> {
			try {
				Thread.sleep(45000);
			} catch (InterruptedException e) {
				return;
			}
			if (analysed && captured && streaming)
				return;
			say("not done after 45 s: analysed " + analysed + ", captured " + captured + ", streaming " + streaming);
			runOnUiThread(() -> say("the main thread answers"));
			for (Map.Entry<Thread, StackTraceElement[]> thread : Thread.getAllStackTraces().entrySet()) {
				StringBuilder stack = new StringBuilder("thread \"" + thread.getKey().getName() + "\" " + thread.getKey().getState());
				for (StackTraceElement frame : thread.getValue())
					stack.append("\ncamerax:   at ").append(frame);
				say(stack.toString());
			}
		}, "watchdog");
		watchdog.setDaemon(true);
		watchdog.start();
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED)
			start();
		else
			say("failed: no permission");
	}

	private void start() {
		say("starting");
		ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
		future.addListener(() -> {
			try {
				bind(future.get());
			} catch (Exception e) {
				failed("start", e);
			}
		}, getMainExecutorCompat());
	}

	private Executor getMainExecutorCompat() {
		return command -> runOnUiThread(command);
	}

	private void bind(ProcessCameraProvider provider) {
		say("provider with " + provider.getAvailableCameraInfos().size() + " cameras");
		Preview view = new Preview.Builder().build();
		view.setSurfaceProvider(preview.getSurfaceProvider());
		ImageAnalysis analysis = new ImageAnalysis.Builder().build();
		analysis.setAnalyzer(Executors.newSingleThreadExecutor(), this::analyse);
		capture = new ImageCapture.Builder().build();
		provider.unbindAll();
		provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, view, analysis, capture);
		say("bound");
	}

	/* the virtual camera shows color bars: light on the left, dark on the right */
	private void analyse(ImageProxy image) {
		if (++frames == ANALYSED) {
			ImageProxy.PlaneProxy luma = image.getPlanes()[0];
			ByteBuffer buffer = luma.getBuffer();
			int row = image.getHeight() / 3 * luma.getRowStride();
			int left = buffer.get(row + image.getWidth() / 16 * luma.getPixelStride()) & 0xff;
			int right = buffer.get(row + image.getWidth() * 15 / 16 * luma.getPixelStride()) & 0xff;
			String text = image.getWidth() + "x" + image.getHeight() + " format " + image.getFormat()
			              + " rotation " + image.getImageInfo().getRotationDegrees() + " luma " + left + " " + right;
			runOnUiThread(() -> {
				analysed = true;
				say("analysis " + text);
				takePicture();
			});
		}
		image.close();
	}

	private void takePicture() {
		if (taking)
			return;
		taking = true;
		capture.takePicture(getMainExecutorCompat(), new ImageCapture.OnImageCapturedCallback() {
			@Override
			public void onCaptureSuccess(ImageProxy image) {
				ByteBuffer buffer = image.getPlanes()[0].getBuffer();
				byte[] jpeg = new byte[buffer.remaining()];
				buffer.get(jpeg);
				BitmapFactory.Options options = new BitmapFactory.Options();
				options.inJustDecodeBounds = true;
				BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, options);
				say("capture " + new Size(options.outWidth, options.outHeight) + " format " + image.getFormat()
				    + " rotation " + image.getImageInfo().getRotationDegrees() + " bytes " + jpeg.length);
				image.close();
				captured = true;
				finished();
			}

			@Override
			public void onError(ImageCaptureException error) {
				failed("capture", error);
			}
		});
	}

	private void finished() {
		if (analysed && captured && streaming)
			say("done");
	}
}
