package de.nexumia.atl.conformance;

import android.app.Activity;
import android.content.Intent;
import android.test.InstrumentationTestCase;

/** The manifest's appComponentFactory creates the app's components. */
public class ComponentFactoryTest extends InstrumentationTestCase {
	public void testActivityFromFactory() {
		Intent intent = new Intent(getInstrumentation().getTargetContext(), FactoryActivity.class);
		intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		final Activity activity = getInstrumentation().startActivitySync(intent);
		assertNotNull(activity);
		assertEquals("from the factory", ((FactoryActivity)activity).argument);
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				activity.finish();
			}
		});
	}
}
