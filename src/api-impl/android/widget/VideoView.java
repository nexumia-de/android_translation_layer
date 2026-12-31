package android.widget;

import android.content.Context;
import android.media.MediaPlayer;
import android.net.Uri;
import android.util.AttributeSet;
import android.view.SurfaceView;
import java.util.Map;

/**
 * ATL-STUB: plays nothing. A video that was given fails when it is started, the way a file that
 * Android cannot decode does: the error listener is told (MEDIA_ERROR_UNKNOWN), and the completion
 * listener unless the error listener returned true. An app that waits for the end of an intro
 * video goes on.
 */
public class VideoView extends SurfaceView implements MediaController.MediaPlayerControl {
	private Uri uri;
	private MediaPlayer.OnCompletionListener onCompletionListener;
	private MediaPlayer.OnErrorListener onErrorListener;
	private MediaPlayer.OnPreparedListener onPreparedListener;
	private boolean failed;

	public VideoView(Context context) {
		super(context);
	}

	public VideoView(Context context, AttributeSet attrs) {
		super(context, attrs);
	}

	public VideoView(Context context, AttributeSet attrs, int defStyleAttr) {
		super(context, attrs, defStyleAttr);
	}

	public VideoView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		super(context, attrs, defStyleAttr, defStyleRes);
	}

	public void setVideoPath(String path) {
		setVideoURI(Uri.parse(path));
	}

	public void setVideoURI(Uri uri) {
		this.uri = uri;
		failed = false;
	}

	public void setVideoURI(Uri uri, Map<String, String> headers) {
		setVideoURI(uri);
	}

	public void setOnCompletionListener(MediaPlayer.OnCompletionListener listener) {
		onCompletionListener = listener;
	}

	public void setOnErrorListener(MediaPlayer.OnErrorListener listener) {
		onErrorListener = listener;
	}

	public void setOnPreparedListener(MediaPlayer.OnPreparedListener listener) {
		onPreparedListener = listener;
	}

	public void setOnInfoListener(MediaPlayer.OnInfoListener listener) {
	}

	public void setMediaController(MediaController controller) {
	}

	public void start() {
		if (uri == null || failed)
			return;
		failed = true;
		post(new Runnable() {
			@Override
			public void run() {
				if (onErrorListener != null && onErrorListener.onError(null, MediaPlayer.MEDIA_ERROR_UNKNOWN, 0))
					return;
				if (onCompletionListener != null)
					onCompletionListener.onCompletion(null);
			}
		});
	}

	public void pause() {
	}

	public void resume() {
	}

	public void suspend() {
	}

	public void stopPlayback() {
		uri = null;
	}

	public void seekTo(int msec) {
	}

	public boolean isPlaying() {
		return false;
	}

	public int getDuration() {
		return -1;
	}

	public int getCurrentPosition() {
		return 0;
	}

	public int getBufferPercentage() {
		return 0;
	}

	public boolean canPause() {
		return false;
	}

	public boolean canSeekBackward() {
		return false;
	}

	public boolean canSeekForward() {
		return false;
	}

	public int getAudioSessionId() {
		return 0;
	}
}
