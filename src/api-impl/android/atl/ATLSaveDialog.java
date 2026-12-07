package android.atl;

import android.atl.annotation.Export;
import android.os.Handler;
import android.os.Looper;

/**
 * Asks the user where to save a file: GTK's save dialog, in a Flatpak the file chooser portal, which
 * also gives the sandbox write access to the chosen file. Used where Android writes into shared
 * storage without asking (MediaStore) and by the share dialog.
 */
public final class ATLSaveDialog {

	private boolean done;
	private String path;

	private ATLSaveDialog() {}

	/**
	 * @param name   suggested file name
	 * @param folder a folder of shared storage as Android names it ("Pictures", "DCIM", "Movies",
	 *               "Music", "Download", "Documents", ...), its sub folders are ignored; may be null
	 * @return the chosen path, or null if the user cancelled. Blocks until the dialog is closed;
	 *         on the main thread the main loop runs meanwhile.
	 */
	public static String choosePath(final String name, final String mimeType, final String folder) {
		final ATLSaveDialog dialog = new ATLSaveDialog();
		if (Looper.myLooper() == Looper.getMainLooper()) {
			dialog.nativeShow(name, mimeType, folder, true);
			return dialog.path;
		}
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				dialog.nativeShow(name, mimeType, folder, false);
			}
		});
		synchronized (dialog) {
			while (!dialog.done) {
				try {
					dialog.wait();
				} catch (InterruptedException e) {
					return null;
				}
			}
		}
		return dialog.path;
	}

	// callback from native code
	@Export
	void finished(String path) {
		synchronized (this) {
			this.path = path;
			done = true;
			notifyAll();
		}
	}

	private native void nativeShow(String name, String mimeType, String folder, boolean wait);
}
