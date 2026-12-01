package com.google.android.gms.maps.internal;

import android.graphics.Color;
import android.os.IBinder;
import android.os.Parcel;
import com.google.android.gms.maps.internal.MapsParcel.Field;
import com.google.android.gms.maps.internal.MapsParcel.LatLng;
import java.util.ArrayList;
import java.util.List;

/* ICircleDelegate, IPolylineDelegate and IPolygonDelegate */
public class ShapeImpl extends MapsBinder {
	static final int CIRCLE = 0, POLYLINE = 1, POLYGON = 2;
	final int kind;
	final GoogleMapImpl map;
	final String id;
	LatLng center = new LatLng(0, 0);
	double radius;
	List<LatLng> points = new ArrayList<>();
	float width = 10;
	int strokeColor = Color.BLACK, fillColor = Color.TRANSPARENT;
	float zIndex;
	boolean visible = true, geodesic, clickable;
	IBinder tag;

	ShapeImpl(GoogleMapImpl map, String id, int kind) {
		super(kind == CIRCLE ? M + "ICircleDelegate" : kind == POLYLINE ? M + "IPolylineDelegate" : M + "IPolygonDelegate");
		this.map = map;
		this.id = id;
		this.kind = kind;
		if (kind == POLYGON)
			fillColor = Color.BLACK;
	}

	void readOptions(Parcel p) {
		int end = MapsParcel.begin(p);
		Field f = new Field();
		while (MapsParcel.next(p, end, f) != null) {
			if (kind == CIRCLE) {
				switch (f.id) {
					case 2: center = MapsParcel.readLatLng(p); break;
					case 3: radius = p.readDouble(); break;
					case 4: width = p.readFloat(); break;
					case 5: strokeColor = p.readInt(); break;
					case 6: fillColor = p.readInt(); break;
					case 7: zIndex = p.readFloat(); break;
					case 8: visible = MapsParcel.readBoolean(p); break;
					case 9: clickable = MapsParcel.readBoolean(p); break;
				}
			} else if (kind == POLYLINE) {
				switch (f.id) {
					case 2: points = MapsParcel.readLatLngList(p); break;
					case 3: width = p.readFloat(); break;
					case 4: strokeColor = p.readInt(); break;
					case 5: zIndex = p.readFloat(); break;
					case 6: visible = MapsParcel.readBoolean(p); break;
					case 7: geodesic = MapsParcel.readBoolean(p); break;
					case 8: clickable = MapsParcel.readBoolean(p); break;
				}
			} else {
				switch (f.id) {
					case 2: points = MapsParcel.readLatLngList(p); break;
					case 4: width = p.readFloat(); break;
					case 5: strokeColor = p.readInt(); break;
					case 6: fillColor = p.readInt(); break;
					case 7: zIndex = p.readFloat(); break;
					case 8: visible = MapsParcel.readBoolean(p); break;
					case 9: geodesic = MapsParcel.readBoolean(p); break;
					case 10: clickable = MapsParcel.readBoolean(p); break;
				}
			}
			MapsParcel.skip(p, f);
		}
		p.setDataPosition(end);
	}

	@Override
	boolean handle(int code, Parcel data, Parcel reply) {
		switch (code) {
			case 1: map.remove(this); ok(reply); return true;
			case 2: okString(reply, id); return true;
		}
		if (kind == CIRCLE) {
			switch (code) {
				case 3: center = MapsParcel.readLatLngArg(data); break;
				case 4: reply.writeNoException(); MapsParcel.writeLatLngResult(reply, center); return true;
				case 5: radius = data.readDouble(); break;
				case 6: reply.writeNoException(); reply.writeDouble(radius); return true;
				case 7: width = data.readFloat(); break;
				case 8: okFloat(reply, width); return true;
				case 9: strokeColor = data.readInt(); break;
				case 10: okInt(reply, strokeColor); return true;
				case 11: fillColor = data.readInt(); break;
				case 12: okInt(reply, fillColor); return true;
				case 13: zIndex = data.readFloat(); break;
				case 14: okFloat(reply, zIndex); return true;
				case 15: visible = data.readInt() != 0; break;
				case 16: okBool(reply, visible); return true;
				case 17: okBool(reply, data.readStrongBinder() == this); return true;
				case 18: okInt(reply, id.hashCode()); return true;
				case 19: clickable = data.readInt() != 0; break;
				case 20: okBool(reply, clickable); return true;
				case 21: break; /* setStrokePattern */
				case 22: reply.writeNoException(); reply.writeInt(0); return true;
				case 23: tag = data.readStrongBinder(); break;
				case 24: okBinder(reply, tag); return true;
				default: return false;
			}
		} else {
			/* polygon ids are the polyline ones shifted by the holes and fill methods */
			int c = code;
			if (kind == POLYGON) {
				switch (code) {
					case 5: ok(reply); return true; /* setHoles */
					case 6: reply.writeNoException(); reply.writeInt(0); return true;
					case 7: width = data.readFloat(); map.changed(); ok(reply); return true;
					case 8: okFloat(reply, width); return true;
					case 9: strokeColor = data.readInt(); map.changed(); ok(reply); return true;
					case 10: okInt(reply, strokeColor); return true;
					case 11: fillColor = data.readInt(); map.changed(); ok(reply); return true;
					case 12: okInt(reply, fillColor); return true;
				}
				if (code >= 13 && code <= 24)
					c = code - 4;
			}
			switch (c) {
				case 3: points = MapsParcel.readLatLngList(data); break;
				case 4: reply.writeNoException(); MapsParcel.writeLatLngList(reply, points); return true;
				case 5: width = data.readFloat(); break;
				case 6: okFloat(reply, width); return true;
				case 7: strokeColor = data.readInt(); break;
				case 8: okInt(reply, strokeColor); return true;
				case 9: zIndex = data.readFloat(); break;
				case 10: okFloat(reply, zIndex); return true;
				case 11: visible = data.readInt() != 0; break;
				case 12: okBool(reply, visible); return true;
				case 13: geodesic = data.readInt() != 0; break;
				case 14: okBool(reply, geodesic); return true;
				case 15: okBool(reply, data.readStrongBinder() == this); return true;
				case 16: okInt(reply, id.hashCode()); return true;
				case 17: clickable = data.readInt() != 0; break;
				case 18: okBool(reply, clickable); return true;
				case 27: tag = data.readStrongBinder(); break;
				case 28: okBinder(reply, tag); return true;
				default:
					if (code >= 19 && code <= 26) { /* caps, joints, patterns: not drawn */
						reply.writeNoException();
						if (code % 2 == 0)
							reply.writeInt(0); /* no cap, default joint, empty pattern */
						return true;
					}
					return false;
			}
		}
		map.changed();
		ok(reply);
		return true;
	}
}
