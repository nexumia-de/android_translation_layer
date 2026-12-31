package android.accessibilityservice;

import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Parcelable;

/**
 * Describes an accessibility service. ATL lists no installed or enabled
 * services (AccessibilityManager), so apps only meet the objects they make
 * themselves.
 */
public class AccessibilityServiceInfo implements Parcelable {

	public static final int CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT = 0x1;
	public static final int CAPABILITY_CAN_REQUEST_TOUCH_EXPLORATION = 0x2;
	public static final int CAPABILITY_CAN_REQUEST_ENHANCED_WEB_ACCESSIBILITY = 0x4;
	public static final int CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS = 0x8;
	public static final int CAPABILITY_CAN_CONTROL_MAGNIFICATION = 0x10;
	public static final int CAPABILITY_CAN_PERFORM_GESTURES = 0x20;
	public static final int CAPABILITY_CAN_REQUEST_FINGERPRINT_GESTURES = 0x40;

	public static final int FEEDBACK_SPOKEN = 0x1;
	public static final int FEEDBACK_HAPTIC = 0x2;
	public static final int FEEDBACK_AUDIBLE = 0x4;
	public static final int FEEDBACK_VISUAL = 0x8;
	public static final int FEEDBACK_GENERIC = 0x10;
	public static final int FEEDBACK_BRAILLE = 0x20;
	public static final int FEEDBACK_ALL_MASK = 0xFFFFFFFF;

	public static final int DEFAULT = 0x1;
	public static final int FLAG_INCLUDE_NOT_IMPORTANT_VIEWS = 0x2;
	public static final int FLAG_REQUEST_TOUCH_EXPLORATION_MODE = 0x4;
	public static final int FLAG_REQUEST_ENHANCED_WEB_ACCESSIBILITY = 0x8;
	public static final int FLAG_REPORT_VIEW_IDS = 0x10;
	public static final int FLAG_REQUEST_FILTER_KEY_EVENTS = 0x20;
	public static final int FLAG_RETRIEVE_INTERACTIVE_WINDOWS = 0x40;
	public static final int FLAG_ENABLE_ACCESSIBILITY_VOLUME = 0x80;
	public static final int FLAG_REQUEST_ACCESSIBILITY_BUTTON = 0x100;
	public static final int FLAG_REQUEST_FINGERPRINT_GESTURES = 0x200;
	public static final int FLAG_REQUEST_SHORTCUT_WARNING_DIALOG_SPOKEN_FEEDBACK = 0x400;

	public int eventTypes;
	public String[] packageNames;
	public int feedbackType;
	public long notificationTimeout;
	public int flags;

	private ResolveInfo resolveInfo;
	private String settingsActivityName;
	private int capabilities;

	public AccessibilityServiceInfo() {}

	/** null for an info that does not come from an installed service */
	public String getId() {
		if (resolveInfo == null || resolveInfo.serviceInfo == null || resolveInfo.serviceInfo.packageName == null)
			return null;
		return new ComponentName(resolveInfo.serviceInfo.packageName, resolveInfo.serviceInfo.name).flattenToShortString();
	}

	public ResolveInfo getResolveInfo() { return resolveInfo; }

	public String getSettingsActivityName() { return settingsActivityName; }

	public boolean getCanRetrieveWindowContent() {
		return (capabilities & CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT) != 0;
	}

	public int getCapabilities() { return capabilities; }

	public String getDescription() { return null; }

	public String loadDescription(PackageManager packageManager) { return null; }

	public CharSequence loadSummary(PackageManager packageManager) { return null; }

	public static String feedbackTypeToString(int feedbackType) {
		StringBuilder builder = new StringBuilder("[");
		String[] names = {"FEEDBACK_SPOKEN", "FEEDBACK_HAPTIC", "FEEDBACK_AUDIBLE", "FEEDBACK_VISUAL", "FEEDBACK_GENERIC", "FEEDBACK_BRAILLE"};
		for (int i = 0; i < names.length; i++) {
			if ((feedbackType & (1 << i)) == 0)
				continue;
			if (builder.length() > 1)
				builder.append(", ");
			builder.append(names[i]);
		}
		return builder.append("]").toString();
	}
}
