package com.google.android.gms.maps.internal;

import android.os.IBinder;
import android.os.Parcel;
import java.util.ArrayList;
import java.util.List;

/*
 * SafeParcel reading and writing for the Google Maps client's model classes (LatLng,
 * CameraPosition, MarkerOptions, ...). The client library inside the app is obfuscated, so its
 * classes cannot be used here; the wire format is stable. Field ids as in microG's
 * play-services-maps (Apache-2.0).
 */
final class MapsParcel {
	static final int MAGIC = 0x4f45;

	private MapsParcel() {}

	/** A latitude and longitude. */
	static final class LatLng {
		final double lat;
		final double lng;

		LatLng(double lat, double lng) {
			this.lat = Math.max(-90, Math.min(90, lat));
			this.lng = wrapLng(lng);
		}

		static double wrapLng(double lng) {
			if (lng >= -180 && lng < 180)
				return lng;
			lng = ((lng + 180) % 360 + 360) % 360 - 180;
			return lng;
		}

		@Override
		public String toString() {
			return lat + "," + lng;
		}
	}

	/** A camera position: target, zoom, tilt, bearing. */
	static final class Camera {
		LatLng target;
		float zoom;
		float tilt;
		float bearing;

		Camera(LatLng target, float zoom, float tilt, float bearing) {
			this.target = target;
			this.zoom = zoom;
			this.tilt = tilt;
			this.bearing = bearing;
		}
	}

	/** Field header: id and size. */
	static final class Field {
		int id;
		int start;
		int size;

		int end() {
			return start + size;
		}
	}

	/** Reads the object header and returns the end position. */
	static int begin(Parcel p) {
		int header = p.readInt();
		if ((header & 0xffff) != MAGIC)
			throw new IllegalArgumentException("not a SafeParcel: " + Integer.toHexString(header));
		int size = size(p, header);
		return p.dataPosition() + size;
	}

	static int size(Parcel p, int header) {
		return (header & 0xffff0000) != 0xffff0000 ? (header >>> 16) & 0xffff : p.readInt();
	}

	/** Next field, or null at the end; the caller reads it and then calls skip. */
	static Field next(Parcel p, int end, Field f) {
		if (p.dataPosition() >= end)
			return null;
		int header = p.readInt();
		f.id = header & 0xffff;
		f.size = size(p, header);
		f.start = p.dataPosition();
		return f;
	}

	static void skip(Parcel p, Field f) {
		p.setDataPosition(f.end());
	}

	static boolean readBoolean(Parcel p) {
		return p.readInt() != 0;
	}

	static LatLng readLatLng(Parcel p) {
		int end = begin(p);
		double lat = 0, lng = 0;
		Field f = new Field();
		while (next(p, end, f) != null) {
			if (f.id == 2)
				lat = p.readDouble();
			else if (f.id == 3)
				lng = p.readDouble();
			skip(p, f);
		}
		p.setDataPosition(end);
		return new LatLng(lat, lng);
	}

	/** An AIDL "in" parcelable argument: presence flag, then the object. */
	static LatLng readLatLngArg(Parcel p) {
		return p.readInt() != 0 ? readLatLng(p) : null;
	}

	static Camera readCamera(Parcel p) {
		int end = begin(p);
		Camera c = new Camera(new LatLng(0, 0), 0, 0, 0);
		Field f = new Field();
		while (next(p, end, f) != null) {
			switch (f.id) {
				case 2:
					c.target = readLatLng(p);
					break;
				case 3:
					c.zoom = p.readFloat();
					break;
				case 4:
					c.tilt = p.readFloat();
					break;
				case 5:
					c.bearing = p.readFloat();
					break;
			}
			skip(p, f);
		}
		p.setDataPosition(end);
		return c;
	}

	static Camera readCameraArg(Parcel p) {
		return p.readInt() != 0 ? readCamera(p) : null;
	}

	/** LatLngBounds: { southwest, northeast }. */
	static LatLng[] readBounds(Parcel p) {
		int end = begin(p);
		LatLng[] b = new LatLng[2];
		Field f = new Field();
		while (next(p, end, f) != null) {
			if (f.id == 2)
				b[0] = readLatLng(p);
			else if (f.id == 3)
				b[1] = readLatLng(p);
			skip(p, f);
		}
		p.setDataPosition(end);
		return b;
	}

	static LatLng[] readBoundsArg(Parcel p) {
		return p.readInt() != 0 ? readBounds(p) : null;
	}

	/** A typed list of LatLng (count, then per item a presence/size int and the object). */
	static List<LatLng> readLatLngList(Parcel p) {
		ArrayList<LatLng> list = new ArrayList<>();
		int n = p.readInt();
		for (int i = 0; i < n; i++) {
			if (p.readInt() != 0)
				list.add(readLatLng(p));
		}
		return list;
	}

	/* --- writing --- */

	static int beginField(Parcel p, int id) {
		p.writeInt(0xffff0000 | id);
		p.writeInt(0);
		return p.dataPosition();
	}

	static void endField(Parcel p, int start) {
		int end = p.dataPosition();
		p.setDataPosition(start - 4);
		p.writeInt(end - start);
		p.setDataPosition(end);
	}

	static void writeDouble(Parcel p, int id, double v) {
		p.writeInt((8 << 16) | id);
		p.writeDouble(v);
	}

	static void writeFloat(Parcel p, int id, float v) {
		p.writeInt((4 << 16) | id);
		p.writeFloat(v);
	}

	static void writeLatLng(Parcel p, LatLng l) {
		int s = beginField(p, MAGIC);
		writeDouble(p, 2, l.lat);
		writeDouble(p, 3, l.lng);
		endField(p, s);
	}

	static void writeLatLngField(Parcel p, int id, LatLng l) {
		if (l == null)
			return;
		int s = beginField(p, id);
		writeLatLng(p, l);
		endField(p, s);
	}

	/** An AIDL return value or "in" argument: presence flag, then the object. */
	static void writeLatLngResult(Parcel p, LatLng l) {
		if (l == null) {
			p.writeInt(0);
		} else {
			p.writeInt(1);
			writeLatLng(p, l);
		}
	}

	static void writeCamera(Parcel p, Camera c) {
		int s = beginField(p, MAGIC);
		writeLatLngField(p, 2, c.target);
		writeFloat(p, 3, c.zoom);
		writeFloat(p, 4, c.tilt);
		writeFloat(p, 5, c.bearing);
		endField(p, s);
	}

	static void writeBounds(Parcel p, LatLng sw, LatLng ne) {
		int s = beginField(p, MAGIC);
		writeLatLngField(p, 2, sw);
		writeLatLngField(p, 3, ne);
		endField(p, s);
	}

	/** VisibleRegion: nearLeft, nearRight, farLeft, farRight, bounds. */
	static void writeVisibleRegion(Parcel p, LatLng nearLeft, LatLng nearRight, LatLng farLeft, LatLng farRight) {
		int s = beginField(p, MAGIC);
		writeLatLngField(p, 2, nearLeft);
		writeLatLngField(p, 3, nearRight);
		writeLatLngField(p, 4, farLeft);
		writeLatLngField(p, 5, farRight);
		double south = Math.min(nearLeft.lat, nearRight.lat), north = Math.max(farLeft.lat, farRight.lat);
		int b = beginField(p, 6);
		writeBounds(p, new LatLng(south, nearLeft.lng), new LatLng(north, farRight.lng));
		endField(p, b);
		endField(p, s);
	}

	static void writeLatLngList(Parcel p, List<LatLng> list) {
		p.writeInt(list.size());
		for (LatLng l : list) {
			p.writeInt(1);
			writeLatLng(p, l);
		}
	}

	static void writeBinder(Parcel p, IBinder b) {
		p.writeStrongBinder(b);
	}
}
