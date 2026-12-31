package android.view.accessibility;

import android.accessibilityservice.AccessibilityServiceInfo;
import java.util.ArrayList;
import java.util.List;

public class AccessibilityManager {

	public interface AccessibilityStateChangeListener {
		void onAccessibilityStateChanged(boolean enabled);
	}

	public interface TouchExplorationStateChangeListener {
		void onTouchExplorationStateChanged(boolean enabled);
	}

	public boolean isTouchExplorationEnabled() { return false; }

	public boolean isEnabled() { return false; }

	public void sendAccessibilityEvent(AccessibilityEvent event) {}

	/* no accessibility services: the host's screen reader is not one */
	public List<AccessibilityServiceInfo> getEnabledAccessibilityServiceList(int feedbackTypeFlags) {
		return new ArrayList<>();
	}

	public List<AccessibilityServiceInfo> getInstalledAccessibilityServiceList() {
		return new ArrayList<>();
	}

	public boolean addAccessibilityStateChangeListener(AccessibilityStateChangeListener listener) {
		return false;
	}

	public boolean addTouchExplorationStateChangeListener(TouchExplorationStateChangeListener listener) {
		return false;
	}

	public boolean removeAccessibilityStateChangeListener(AccessibilityStateChangeListener listener) {
		return false;
	}

	public boolean removeTouchExplorationStateChangeListener(TouchExplorationStateChangeListener listener) {
		return false;
	}

	/* no services, so their state never changes */
	public void addAccessibilityServicesStateChangeListener(AccessibilityServicesStateChangeListener listener) {}

	public void addAccessibilityServicesStateChangeListener(java.util.concurrent.Executor executor, AccessibilityServicesStateChangeListener listener) {}

	public boolean removeAccessibilityServicesStateChangeListener(AccessibilityServicesStateChangeListener listener) { return false; }

	public void interrupt() {}

	public boolean isRequestFromAccessibilityTool() { return false; }

	/* the app's own timeout: there is no user setting to raise it */
	public int getRecommendedTimeoutMillis(int originalTimeout, int uiContentFlags) { return originalTimeout; }

	public interface AccessibilityServicesStateChangeListener {
		void onAccessibilityServicesStateChanged(AccessibilityManager manager);
	}
}
