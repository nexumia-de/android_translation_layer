package android.window;

public interface OnBackInvokedDispatcher {
	public static final int PRIORITY_DEFAULT = 0;
	public static final int PRIORITY_OVERLAY = 1000000;
	public static final int PRIORITY_SYSTEM = -1;

	void registerOnBackInvokedCallback(int priority, OnBackInvokedCallback callback);

	void unregisterOnBackInvokedCallback(OnBackInvokedCallback callback);

	default void registerSystemOnBackInvokedCallback(OnBackInvokedCallback callback) {
		registerOnBackInvokedCallback(PRIORITY_SYSTEM, callback);
	}
}
