package de.nexumia.atl.conformance;

import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraManager;
import android.test.AndroidTestCase;

/** What holds with any number of cameras, and without the camera permission. */
public class CameraTest extends AndroidTestCase {
	private CameraManager manager() {
		return (CameraManager)getContext().getSystemService(Context.CAMERA_SERVICE);
	}

	/* a listed camera has characteristics, and the feature is reported */
	public void testListedCameras() throws Exception {
		String[] ids = manager().getCameraIdList();
		for (String id : ids)
			assertNotNull(manager().getCameraCharacteristics(id));
		if (ids.length > 0)
			assertTrue(getContext().getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY));
	}

	public void testUnknownCamera() throws Exception {
		try {
			manager().getCameraCharacteristics("no such camera");
			fail("no exception");
		} catch (IllegalArgumentException expected) {
		}
	}
}
