package android.view;

import java.util.ArrayList;
import java.util.List;

public class InputDevice {

	public static final int SOURCE_CLASS_BUTTON = 0x00000001;
	public static final int SOURCE_CLASS_POINTER = 0x00000002;
	public static final int SOURCE_CLASS_JOYSTICK = 0x00000010;
	public static final int SOURCE_CLASS_GAMEPAD = 0x00000400 | SOURCE_CLASS_BUTTON;
	public static final int SOURCE_KEYBOARD = 0x00000100 | SOURCE_CLASS_BUTTON;
	public static final int SOURCE_DPAD = 0x00000200 | SOURCE_CLASS_BUTTON;
	public static final int SOURCE_TOUCHSCREEN = 0x00001000 | SOURCE_CLASS_POINTER;

	public static final int KEYBOARD_TYPE_NONE = 0;
	public static final int KEYBOARD_TYPE_NON_ALPHABETIC = 1;
	public static final int KEYBOARD_TYPE_ALPHABETIC = 2;

	/* Two devices: the touchscreen (every id but -1), and Android's built-in virtual keyboard
	 * (KeyCharacterMap.VIRTUAL_KEYBOARD, -1), which the key events from GTK name: GTK does not
	 * say whether a key came from a hardware keyboard or from the on-screen keyboard, and the
	 * on-screen keyboard sends cursor keys. As a non-virtual device with every source, they
	 * looked like a remote's D-pad, for which Compose's text fields move the focus instead of
	 * the cursor (interceptDPadAndMoveFocus); the field lost the focus and the keyboard closed. */
	private final int id;

	private InputDevice(int id) {
		this.id = id;
	}

	public static int[] getDeviceIds() {
		return new int[] {KeyCharacterMap.VIRTUAL_KEYBOARD, 0};
	}

	public static InputDevice getDevice(int id) {
		return new InputDevice(id == KeyCharacterMap.VIRTUAL_KEYBOARD ? id : 0);
	}

	public int getId() {
		return id;
	}

	public int getProductId() {
		return 0x69;
	}

	public int getVendorId() {
		return 0x420;
	}

	public String getName() {
		return isVirtual() ? "Virtual" : "FIXME-name";
	}

	public String getDescriptor() {
		return "FIXME-descriptor";
	}

	/* key events come from GTK, which gets typed text (also from an on-screen keyboard) as keys */
	public int getKeyboardType() {
		return KEYBOARD_TYPE_ALPHABETIC;
	}

	public boolean isVirtual() {
		return id < 0;
	}

	public int getSources() {
		if (isVirtual())
			return SOURCE_KEYBOARD | SOURCE_DPAD;
		return SOURCE_CLASS_POINTER | SOURCE_TOUCHSCREEN;
	}

	/*
	 * FIXME: We pretend we can do literally everything here...
	 */

	public boolean[] hasKeys(int... keys) {
		boolean[] ret = new boolean[keys.length];
		for (int i = 0; i < keys.length; i++) {
			ret[i] = true;
		}
		return ret;
	}

	public List<InputDevice.MotionRange> getMotionRanges() {
		MotionRange[] ranges = new MotionRange[32];

		for (int i = 0; i < ranges.length; i++) {
			ranges[i] = new MotionRange(i);
		}

		return new ArrayList<InputDevice.MotionRange>();
	}

	public boolean supportsSource(int source) {
		return (getSources() & source) == source;
	}

	public MotionRange getMotionRange(int axis) {
		return new MotionRange(axis);
	}

	public MotionRange getMotionRange(int axis, int source) {
		return new MotionRange(axis);
	}

	public class MotionRange {
		int axis;

		public MotionRange(int axis) {
			this.axis = axis;
		}

		public int getAxis() {
			return this.axis;
		}

		/* MotionEvent reports pressure and size as 0 to 1; other axes have no known range */
		public float getMin() {
			return 0;
		}

		public float getMax() {
			return (axis == MotionEvent.AXIS_PRESSURE || axis == MotionEvent.AXIS_SIZE) ? 1 : 0;
		}

		public float getRange() {
			return getMax() - getMin();
		}

		public float getFlat() {
			return 0;
		}

		public float getFuzz() {
			return 0;
		}

		public float getResolution() {
			return 0;
		}
	};
}
