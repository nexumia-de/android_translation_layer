package de.nexumia.atl.camera;

import android.app.Activity;
import android.graphics.SurfaceTexture;
import android.os.Bundle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.widget.LinearLayout;
import java.util.concurrent.CountDownLatch;

/** A TextureView and a SurfaceView with a fixed size, as preview targets. */
public class CameraActivity extends Activity {
	static final CountDownLatch texture = new CountDownLatch(1);
	static final CountDownLatch surface = new CountDownLatch(1);

	/* the answer to requestPermissions */
	static final CountDownLatch answered = new CountDownLatch(1);
	static volatile int answer;

	@Override
	public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
		answer = grantResults[0];
		answered.countDown();
	}

	TextureView textureView;
	SurfaceView surfaceView;
	volatile int surfaceWidth;
	volatile int surfaceHeight;

	@Override
	protected void onCreate(Bundle state) {
		super.onCreate(state);
		LinearLayout layout = new LinearLayout(this);
		layout.setOrientation(LinearLayout.VERTICAL);
		textureView = new TextureView(this);
		textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
			@Override
			public void onSurfaceTextureAvailable(SurfaceTexture available, int width, int height) {
				texture.countDown();
			}

			@Override
			public void onSurfaceTextureSizeChanged(SurfaceTexture changed, int width, int height) {}

			@Override
			public boolean onSurfaceTextureDestroyed(SurfaceTexture destroyed) {
				return true;
			}

			@Override
			public void onSurfaceTextureUpdated(SurfaceTexture updated) {}
		});
		surfaceView = new SurfaceView(this);
		surfaceView.getHolder().setFixedSize(640, 480);
		surfaceView.getHolder().addCallback(new SurfaceHolder.Callback() {
			@Override
			public void surfaceCreated(SurfaceHolder holder) {}

			@Override
			public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
				surfaceWidth = width;
				surfaceHeight = height;
				surface.countDown();
			}

			@Override
			public void surfaceDestroyed(SurfaceHolder holder) {}
		});
		layout.addView(textureView, new LinearLayout.LayoutParams(240, 320));
		layout.addView(surfaceView, new LinearLayout.LayoutParams(240, 320));
		setContentView(layout);
	}
}
