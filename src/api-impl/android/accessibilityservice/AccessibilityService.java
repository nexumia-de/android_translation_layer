package android.accessibilityservice;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Base class of an app's own accessibility service. On Android the user
 * enables such a service in the system settings and the system then binds
 * it; ATL has no such setting, so a service is never bound, never connected
 * and receives no events. The class exists so that apps which ship one load.
 */
public abstract class AccessibilityService extends Service {

	public static final String SERVICE_INTERFACE = "android.accessibilityservice.AccessibilityService";
	public static final String SERVICE_META_DATA = "android.accessibilityservice";

	public static final int GLOBAL_ACTION_BACK = 1;
	public static final int GLOBAL_ACTION_HOME = 2;
	public static final int GLOBAL_ACTION_RECENTS = 3;
	public static final int GLOBAL_ACTION_NOTIFICATIONS = 4;
	public static final int GLOBAL_ACTION_QUICK_SETTINGS = 5;
	public static final int GLOBAL_ACTION_POWER_DIALOG = 6;
	public static final int GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN = 7;
	public static final int GLOBAL_ACTION_LOCK_SCREEN = 8;
	public static final int GLOBAL_ACTION_TAKE_SCREENSHOT = 9;

	public static final int SHOW_MODE_AUTO = 0;
	public static final int SHOW_MODE_HIDDEN = 1;
	public static final int SHOW_MODE_IGNORE_HARD_KEYBOARD = 2;

	private AccessibilityServiceInfo info;

	public abstract void onAccessibilityEvent(AccessibilityEvent event);

	public abstract void onInterrupt();

	protected void onServiceConnected() {}

	protected boolean onGesture(int gestureId) { return false; }

	protected boolean onKeyEvent(KeyEvent event) { return false; }

	/* the service is not connected: no window to look into */
	public AccessibilityNodeInfo getRootInActiveWindow() { return null; }

	public AccessibilityNodeInfo findFocus(int focus) { return null; }

	/* false: the action was not performed */
	public final boolean performGlobalAction(int action) { return false; }

	public final void disableSelf() {}

	public final AccessibilityServiceInfo getServiceInfo() { return info; }

	public final void setServiceInfo(AccessibilityServiceInfo info) { this.info = info; }

	@Override
	public final IBinder onBind(Intent intent) { return null; }
}
