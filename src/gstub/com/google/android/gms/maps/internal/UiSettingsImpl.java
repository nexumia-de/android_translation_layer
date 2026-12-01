package com.google.android.gms.maps.internal;

import android.os.Parcel;

/* IUiSettingsDelegate: the flags; the map reads the gesture ones. */
public class UiSettingsImpl extends MapsBinder {
	static final int ZOOM_CONTROLS = 0, COMPASS = 1, MY_LOCATION_BUTTON = 2, SCROLL_GESTURES = 3, ZOOM_GESTURES = 4,
			 TILT_GESTURES = 5, ROTATE_GESTURES = 6, INDOOR_PICKER = 7, MAP_TOOLBAR = 8, SCROLL_DURING_ZOOM = 9;
	private final boolean[] flags = {false, true, true, true, true, true, true, true, true, true};

	UiSettingsImpl() {
		super(P + "IUiSettingsDelegate");
	}

	boolean get(int flag) {
		return flags[flag];
	}

	/** A GoogleMapOptions byte: -1 unset, 0 false, 1 true. */
	void setOpt(int flag, int v) {
		if (v == 0 || v == 1)
			flags[flag] = v == 1;
	}

	@Override
	boolean handle(int code, Parcel data, Parcel reply) {
		switch (code) {
			case 1: case 2: case 3: case 4: case 5: case 6: case 7:
				flags[code - 1] = data.readInt() != 0;
				break;
			case 8: {
				boolean v = data.readInt() != 0;
				flags[SCROLL_GESTURES] = flags[ZOOM_GESTURES] = flags[TILT_GESTURES] = flags[ROTATE_GESTURES] = v;
				break;
			}
			case 9: case 10: case 11: case 12: case 13: case 14: case 15:
				okBool(reply, flags[code - 9]);
				return true;
			case 16: flags[INDOOR_PICKER] = data.readInt() != 0; break;
			case 17: okBool(reply, flags[INDOOR_PICKER]); return true;
			case 18: flags[MAP_TOOLBAR] = data.readInt() != 0; break;
			case 19: okBool(reply, flags[MAP_TOOLBAR]); return true;
			case 20: flags[SCROLL_DURING_ZOOM] = data.readInt() != 0; break;
			case 21: okBool(reply, flags[SCROLL_DURING_ZOOM]); return true;
			default: return false;
		}
		ok(reply);
		return true;
	}
}
