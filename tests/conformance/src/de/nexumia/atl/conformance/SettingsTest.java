package de.nexumia.atl.conformance;

import android.content.ContentResolver;
import android.provider.Settings;
import android.test.AndroidTestCase;

/** Android keeps the animation scales as strings with a float; React Native's
 * Reanimated reads transition_animation_scale with getString and Float.parseFloat.
 * The value itself differs (the emulator runs with animations off), so only its
 * form is checked. */
public class SettingsTest extends AndroidTestCase {
	private static final String[] ANIMATION_SCALES = {
		Settings.Global.ANIMATOR_DURATION_SCALE,
		Settings.Global.TRANSITION_ANIMATION_SCALE,
		Settings.Global.WINDOW_ANIMATION_SCALE,
	};

	public void testAnimationScalesAreFloatStrings() {
		ContentResolver cr = getContext().getContentResolver();
		for (String key : ANIMATION_SCALES) {
			String value = Settings.Global.getString(cr, key);
			assertNotNull(key, value);
			float scale = Float.parseFloat(value);
			assertTrue(key + " = " + value, scale >= 0);
			assertEquals(key, scale, Settings.Global.getFloat(cr, key, -1f));
		}
	}
}
