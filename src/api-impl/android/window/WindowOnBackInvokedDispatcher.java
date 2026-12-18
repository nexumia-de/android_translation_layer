package android.window;

import java.util.ArrayList;

/* The dispatcher of an Activity (API 33). For an app that sets android:enableOnBackInvokedCallback,
 * a back press goes to the callback with the highest priority, the last registered of equal priority;
 * without the opt-in, or with no callback (or only the system callback), it goes to onBackPressed(),
 * as on Android 13+ */
public class WindowOnBackInvokedDispatcher implements OnBackInvokedDispatcher {

	private static class Entry {
		final int priority;
		final OnBackInvokedCallback callback;
		Entry(int priority, OnBackInvokedCallback callback) {
			this.priority = priority;
			this.callback = callback;
		}
	}

	private final ArrayList<Entry> callbacks = new ArrayList<>();

	@Override
	public void registerOnBackInvokedCallback(int priority, OnBackInvokedCallback callback) {
		if (priority < PRIORITY_SYSTEM)
			throw new IllegalArgumentException("Application registered OnBackInvokedCallback cannot have negative priority. Priority: " + priority);
		unregisterOnBackInvokedCallback(callback);
		callbacks.add(new Entry(priority, callback));
	}

	@Override
	public void unregisterOnBackInvokedCallback(OnBackInvokedCallback callback) {
		for (int i = callbacks.size() - 1; i >= 0; i--) {
			if (callbacks.get(i).callback == callback)
				callbacks.remove(i);
		}
	}

	/* the callback a back press goes to, or null when the app's own callbacks are not in use */
	public OnBackInvokedCallback getTopCallback() {
		Entry top = null;
		for (Entry e : callbacks) {
			if (e.priority >= PRIORITY_DEFAULT && (top == null || e.priority >= top.priority))
				top = e;
		}
		return top != null ? top.callback : null;
	}
}
