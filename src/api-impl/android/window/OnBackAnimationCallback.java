package android.window;

/* ATL never calls this; it exists so that app classes extending it load */
public interface OnBackAnimationCallback extends OnBackInvokedCallback {
	default void onBackCancelled() {}
}
