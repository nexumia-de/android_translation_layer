package com.google.android.gms.maps.internal;

import android.os.IBinder;
import android.os.Parcel;
import com.google.android.gms.maps.internal.MapsParcel.Field;
import com.google.android.gms.maps.internal.MapsParcel.LatLng;

/* IMarkerDelegate */
public class MarkerImpl extends MapsBinder {
	final GoogleMapImpl map;
	final String id;
	LatLng position = new LatLng(0, 0);
	String title, snippet;
	BitmapDescriptorFactoryImpl.Descriptor icon;
	float anchorU = 0.5f, anchorV = 1f, infoU = 0.5f, infoV = 0f;
	boolean draggable, visible = true, flat;
	float rotation, alpha = 1f, zIndex;
	IBinder tag;
	boolean infoWindowShown;

	MarkerImpl(GoogleMapImpl map, String id) {
		super(M + "IMarkerDelegate");
		this.map = map;
		this.id = id;
	}

	/** MarkerOptions (SafeParcel) */
	void readOptions(Parcel p) {
		int end = MapsParcel.begin(p);
		Field f = new Field();
		while (MapsParcel.next(p, end, f) != null) {
			switch (f.id) {
				case 2: position = MapsParcel.readLatLng(p); break;
				case 3: title = p.readString(); break;
				case 4: snippet = p.readString(); break;
				case 5: icon = descriptor(p.readStrongBinder()); break;
				case 6: anchorU = p.readFloat(); break;
				case 7: anchorV = p.readFloat(); break;
				case 8: draggable = MapsParcel.readBoolean(p); break;
				case 9: visible = MapsParcel.readBoolean(p); break;
				case 10: flat = MapsParcel.readBoolean(p); break;
				case 11: rotation = p.readFloat(); break;
				case 12: infoU = p.readFloat(); break;
				case 13: infoV = p.readFloat(); break;
				case 14: alpha = p.readFloat(); break;
				case 15: zIndex = p.readFloat(); break;
			}
			MapsParcel.skip(p, f);
		}
		p.setDataPosition(end);
	}

	static BitmapDescriptorFactoryImpl.Descriptor descriptor(IBinder b) {
		Object o = ObjectWrapper.unwrap(b);
		return o instanceof BitmapDescriptorFactoryImpl.Descriptor ? (BitmapDescriptorFactoryImpl.Descriptor)o : null;
	}

	@Override
	boolean handle(int code, Parcel data, Parcel reply) {
		switch (code) {
			case 1: map.remove(this); ok(reply); break;
			case 2: okString(reply, id); break;
			case 3: position = MapsParcel.readLatLngArg(data); map.changed(); ok(reply); break;
			case 4: reply.writeNoException(); MapsParcel.writeLatLngResult(reply, position); break;
			case 5: title = data.readString(); map.changed(); ok(reply); break;
			case 6: okString(reply, title); break;
			case 7: snippet = data.readString(); map.changed(); ok(reply); break;
			case 8: okString(reply, snippet); break;
			case 9: draggable = data.readInt() != 0; ok(reply); break;
			case 10: okBool(reply, draggable); break;
			case 11: map.showInfoWindow(this); ok(reply); break;
			case 12: if (infoWindowShown) map.showInfoWindow(null); ok(reply); break;
			case 13: okBool(reply, infoWindowShown); break;
			case 14: visible = data.readInt() != 0; map.changed(); ok(reply); break;
			case 15: okBool(reply, visible); break;
			case 16: okBool(reply, data.readStrongBinder() == this); break;
			case 17: okInt(reply, id.hashCode()); break;
			case 18: icon = descriptor(data.readStrongBinder()); map.changed(); ok(reply); break;
			case 19: anchorU = data.readFloat(); anchorV = data.readFloat(); map.changed(); ok(reply); break;
			case 20: flat = data.readInt() != 0; ok(reply); break;
			case 21: okBool(reply, flat); break;
			case 22: rotation = data.readFloat(); map.changed(); ok(reply); break;
			case 23: okFloat(reply, rotation); break;
			case 24: infoU = data.readFloat(); infoV = data.readFloat(); ok(reply); break;
			case 25: alpha = data.readFloat(); map.changed(); ok(reply); break;
			case 26: okFloat(reply, alpha); break;
			case 27: zIndex = data.readFloat(); map.changed(); ok(reply); break;
			case 28: okFloat(reply, zIndex); break;
			case 29: tag = data.readStrongBinder(); ok(reply); break;
			case 30: okBinder(reply, tag); break;
			default: return false;
		}
		return true;
	}
}
