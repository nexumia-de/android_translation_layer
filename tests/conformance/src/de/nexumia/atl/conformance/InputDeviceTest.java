package de.nexumia.atl.conformance;

import android.test.AndroidTestCase;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;

/** Input devices: the built-in virtual keyboard and what a device says about its sources. */
public class InputDeviceTest extends AndroidTestCase {
	public void testVirtualKeyboardDevice() {
		InputDevice device = InputDevice.getDevice(KeyCharacterMap.VIRTUAL_KEYBOARD);
		assertNotNull(device);
		assertEquals(KeyCharacterMap.VIRTUAL_KEYBOARD, device.getId());
		assertTrue(device.isVirtual());
		assertTrue(device.supportsSource(InputDevice.SOURCE_KEYBOARD));
		assertFalse(device.supportsSource(InputDevice.SOURCE_TOUCHSCREEN));
	}

	/* a key event without a device id comes from the virtual keyboard, so text fields do not take
	 * its cursor keys for a remote's D-pad */
	public void testKeyEventDevice() {
		KeyEvent event = new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 0, 0);
		assertEquals(KeyCharacterMap.VIRTUAL_KEYBOARD, event.getDeviceId());
		assertNotNull(event.getDevice());
		assertTrue(event.getDevice().isVirtual());
	}

	public void testSourcesAreNotEverything() {
		for (int id : InputDevice.getDeviceIds()) {
			InputDevice device = InputDevice.getDevice(id);
			assertEquals(id, device.getId());
			assertFalse(device.supportsSource(InputDevice.SOURCE_CLASS_JOYSTICK));
			if (!device.isVirtual())
				assertFalse(device.supportsSource(InputDevice.SOURCE_DPAD));
		}
	}
}
