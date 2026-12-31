package android.window;

/* called by android.window.WindowOnBackInvokedDispatcher for apps with android:enableOnBackInvokedCallback */
public interface OnBackInvokedCallback {
	void onBackInvoked();
}
