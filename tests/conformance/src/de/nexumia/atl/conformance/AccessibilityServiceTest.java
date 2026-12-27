package de.nexumia.atl.conformance;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.test.AndroidTestCase;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import java.util.List;

/** An app may ship its own accessibility service and ask which ones are enabled. */
public class AccessibilityServiceTest extends AndroidTestCase {
	static class OwnService extends AccessibilityService {
		@Override
		public void onAccessibilityEvent(AccessibilityEvent event) {}

		@Override
		public void onInterrupt() {}
	}

	public void testOwnServiceLoads() {
		assertNotNull(new OwnService());
		assertEquals("android.accessibilityservice.AccessibilityService", AccessibilityService.SERVICE_INTERFACE);
	}

	public void testServiceInfo() {
		AccessibilityServiceInfo info = new AccessibilityServiceInfo();
		info.feedbackType = AccessibilityServiceInfo.FEEDBACK_SPOKEN;
		assertNull(info.getResolveInfo());
		assertNull(info.getSettingsActivityName());
		assertEquals("[FEEDBACK_SPOKEN]", AccessibilityServiceInfo.feedbackTypeToString(info.feedbackType));
	}

	public void testEnabledServices() {
		AccessibilityManager manager = (AccessibilityManager)getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
		List<AccessibilityServiceInfo> enabled = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
		assertNotNull(enabled);
		for (AccessibilityServiceInfo info : enabled)
			assertNotNull(info.getResolveInfo());
	}

	public void testComponentNameCreateRelative() {
		assertEquals("a.b/a.b.C", android.content.ComponentName.createRelative("a.b", ".C").flattenToString());
		assertEquals("a.b/x.y.C", android.content.ComponentName.createRelative("a.b", "x.y.C").flattenToString());
	}
}
