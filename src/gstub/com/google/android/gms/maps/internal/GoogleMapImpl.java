package com.google.android.gms.maps.internal;

import android.content.Context;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.SystemClock;
import android.util.Log;
import com.google.android.gms.maps.internal.MapsParcel.Camera;
import com.google.android.gms.maps.internal.MapsParcel.LatLng;
import java.util.ArrayList;

/* IGoogleMapDelegate on TileMapView */
public class GoogleMapImpl extends MapsBinder {
	static final int REASON_GESTURE = 1, REASON_API_ANIMATION = 2, REASON_DEVELOPER_ANIMATION = 3;

	final TileMapView view;
	final UiSettingsImpl ui = new UiSettingsImpl();
	Camera camera = new Camera(new LatLng(0, 0), 2, 0, 0);
	final ArrayList<MarkerImpl> markers = new ArrayList<>();
	final ArrayList<ShapeImpl> shapes = new ArrayList<>();
	MarkerImpl infoWindowMarker;
	int mapType = 1;
	boolean myLocation, buildings = true, indoor = true, traffic;
	float minZoom = 0, maxZoom = 21;
	LatLng[] targetBounds;
	private int nextId;
	private final Handler handler = new Handler(Looper.getMainLooper());

	/* listeners (client binders) */
	IBinder cameraChange, mapClick, mapLongClick, markerClick, markerDrag, infoWindowClick, infoWindowLongClick,
	    infoWindowClose, infoWindowAdapter, myLocationChange, myLocationButton, myLocationClick, mapLoaded,
	    circleClick, polylineClick, polygonClick, groundOverlayClick, moveStarted, move, moveCanceled, idle, poiClick;

	GoogleMapImpl(Context context) {
		super(P + "IGoogleMapDelegate");
		view = new TileMapView(context, this);
	}

	void readOptions(Parcel p) {
		int end = MapsParcel.begin(p);
		MapsParcel.Field f = new MapsParcel.Field();
		while (MapsParcel.next(p, end, f) != null) {
			switch (f.id) {
				case 4: mapType = p.readInt(); break;
				case 5: camera = MapsParcel.readCamera(p); break;
				case 6: ui.setOpt(UiSettingsImpl.ZOOM_CONTROLS, p.readInt()); break;
				case 7: ui.setOpt(UiSettingsImpl.COMPASS, p.readInt()); break;
				case 8: ui.setOpt(UiSettingsImpl.SCROLL_GESTURES, p.readInt()); break;
				case 9: ui.setOpt(UiSettingsImpl.ZOOM_GESTURES, p.readInt()); break;
				case 10: ui.setOpt(UiSettingsImpl.TILT_GESTURES, p.readInt()); break;
				case 11: ui.setOpt(UiSettingsImpl.ROTATE_GESTURES, p.readInt()); break;
				case 14: ui.setOpt(UiSettingsImpl.MAP_TOOLBAR, p.readInt()); break;
				case 16: if (f.size == 4) minZoom = p.readFloat(); break;
				case 17: if (f.size == 4) maxZoom = p.readFloat(); break;
				case 18: targetBounds = MapsParcel.readBounds(p); break;
			}
			MapsParcel.skip(p, f);
		}
		p.setDataPosition(end);
		if (maxZoom <= 0 || maxZoom < minZoom)
			maxZoom = 21;
		camera.zoom = clampZoom(camera.zoom);
	}

	String newId(String prefix) {
		return prefix + (nextId++);
	}

	float clampZoom(float z) {
		return Math.max(Math.max(0, minZoom), Math.min(Math.min(21, maxZoom), z));
	}

	void changed() {
		view.invalidate();
	}

	void remove(Object o) {
		markers.remove(o);
		shapes.remove(o);
		if (o == infoWindowMarker)
			infoWindowMarker = null;
		changed();
	}

	void showInfoWindow(MarkerImpl m) {
		MarkerImpl old = infoWindowMarker;
		if (old != null && old != m) {
			old.infoWindowShown = false;
			final MarkerImpl closed = old;
			call(infoWindowClose, P + "IOnInfoWindowCloseListener", 1, new Writer() {
				@Override
				public void write(Parcel p) {
					p.writeStrongBinder(closed);
				}
			});
		}
		infoWindowMarker = m;
		if (m != null)
			m.infoWindowShown = true;
		view.infoRect = null;
		changed();
	}

	/* --- camera --- */

	private boolean moving;
	private Runnable animation;
	private IBinder animationCallback;

	void setCamera(Camera c) {
		c.zoom = clampZoom(c.zoom);
		if (targetBounds != null && targetBounds[0] != null && targetBounds[1] != null) {
			double lat = Math.max(targetBounds[0].lat, Math.min(targetBounds[1].lat, c.target.lat));
			double lng = c.target.lng;
			if (targetBounds[0].lng <= targetBounds[1].lng)
				lng = Math.max(targetBounds[0].lng, Math.min(targetBounds[1].lng, lng));
			c.target = new LatLng(lat, lng);
		}
		camera = c;
		view.invalidate();
		call(move, P + "IOnCameraMoveListener", 1, null);
	}

	void startMove(final int reason) {
		if (moving)
			return;
		moving = true;
		call(moveStarted, P + "IOnCameraMoveStartedListener", 1, new Writer() {
			@Override
			public void write(Parcel p) {
				p.writeInt(reason);
			}
		});
	}

	void endMove() {
		if (!moving)
			return;
		moving = false;
		call(idle, P + "IOnCameraIdleListener", 1, null);
		final Camera c = camera;
		call(cameraChange, P + "IOnCameraChangeListener", 1, new Writer() {
			@Override
			public void write(Parcel p) {
				p.writeInt(1);
				MapsParcel.writeCamera(p, c);
			}
		});
	}

	void stopAnimation(boolean byGesture) {
		if (animation == null)
			return;
		handler.removeCallbacks(animation);
		animation = null;
		IBinder cb = animationCallback;
		animationCallback = null;
		call(moveCanceled, P + "IOnCameraMoveCanceledListener", 1, null);
		call(cb, P + "ICancelableCallback", 2, null);
		if (!byGesture)
			endMove();
		else
			moving = false;
	}

	void move(CameraUpdateFactoryImpl.Update u) {
		stopAnimation(false);
		startMove(REASON_DEVELOPER_ANIMATION);
		setCamera(u.apply(camera, view));
		endMove();
	}

	void animate(CameraUpdateFactoryImpl.Update u, int duration, IBinder callback, int reason) {
		stopAnimation(false);
		final Camera from = camera;
		final Camera to = u.apply(camera, view);
		to.zoom = clampZoom(to.zoom);
		startMove(reason);
		animationCallback = callback;
		final long start = SystemClock.uptimeMillis();
		final long length = duration > 0 ? duration : 300;
		final double fx = TileMapView.worldX(from.target.lng), fy = TileMapView.worldY(from.target.lat);
		double tx0 = TileMapView.worldX(to.target.lng);
		if (tx0 - fx > 0.5)
			tx0 -= 1;
		else if (fx - tx0 > 0.5)
			tx0 += 1;
		final double tx = tx0, ty = TileMapView.worldY(to.target.lat);
		animation = new Runnable() {
			@Override
			public void run() {
				float t = Math.min(1, (SystemClock.uptimeMillis() - start) / (float)length);
				float e = (float)(1 - Math.pow(1 - t, 3));
				if (t >= 1) {
					animation = null;
					setCamera(new Camera(to.target, to.zoom, to.tilt, to.bearing));
					IBinder cb = animationCallback;
					animationCallback = null;
					endMove();
					call(cb, P + "ICancelableCallback", 1, null);
					return;
				}
				double x = fx + (tx - fx) * e, y = fy + (ty - fy) * e;
				setCamera(new Camera(new LatLng(TileMapView.lat(y), TileMapView.lng(x)), from.zoom + (to.zoom - from.zoom) * e, 0, 0));
				handler.postDelayed(this, 16);
			}
		};
		handler.post(animation);
	}

	void sizeChanged() {
		changed();
	}

	private boolean loadedReported;

	void tilesComplete() {
		if (!loadedReported && mapLoaded != null) {
			loadedReported = true;
			final IBinder cb = mapLoaded;
			handler.post(new Runnable() {
				@Override
				public void run() {
					call(cb, P + "IOnMapLoadedCallback", 1, null);
				}
			});
		}
	}

	/* --- clicks --- */

	void markerClicked(final MarkerImpl m) {
		Parcel r = call(markerClick, P + "IOnMarkerClickListener", 1, new Writer() {
			@Override
			public void write(Parcel p) {
				p.writeStrongBinder(m);
			}
		});
		if (r != null && r.readInt() != 0)
			return;
		/* default: centre the marker and show its info window */
		if (m.title != null)
			showInfoWindow(m);
		CameraUpdateFactoryImpl.Update u = new CameraUpdateFactoryImpl.Update();
		u.target = m.position;
		u.zoom = Float.NaN;
		animate(u, 300, null, REASON_API_ANIMATION);
	}

	void infoWindowClicked(final MarkerImpl m) {
		call(infoWindowClick, P + "IOnInfoWindowClickListener", 1, new Writer() {
			@Override
			public void write(Parcel p) {
				p.writeStrongBinder(m);
			}
		});
	}

	void circleClicked(final ShapeImpl c) {
		call(circleClick, P + "IOnCircleClickListener", 1, new Writer() {
			@Override
			public void write(Parcel p) {
				p.writeStrongBinder(c);
			}
		});
	}

	void mapClicked(final LatLng l) {
		call(mapClick, P + "IOnMapClickListener", 1, new Writer() {
			@Override
			public void write(Parcel p) {
				MapsParcel.writeLatLngResult(p, l);
			}
		});
	}

	private CameraUpdateFactoryImpl.Update update(Parcel data) {
		Object o = ObjectWrapper.unwrap(data.readStrongBinder());
		if (!(o instanceof CameraUpdateFactoryImpl.Update)) {
			Log.w(TAG, "not a camera update: " + o);
			return null;
		}
		return (CameraUpdateFactoryImpl.Update)o;
	}

	@Override
	boolean handle(int code, Parcel data, Parcel reply) {
		switch (code) {
			case 1: reply.writeNoException(); reply.writeInt(1); MapsParcel.writeCamera(reply, camera); return true;
			case 2: okFloat(reply, Math.min(21, maxZoom)); return true;
			case 3: okFloat(reply, Math.max(0, minZoom)); return true;
			case 4: { CameraUpdateFactoryImpl.Update u = update(data); if (u != null) move(u); ok(reply); return true; }
			case 5: { CameraUpdateFactoryImpl.Update u = update(data); if (u != null) animate(u, 0, null, REASON_DEVELOPER_ANIMATION); ok(reply); return true; }
			case 6: { CameraUpdateFactoryImpl.Update u = update(data); IBinder cb = data.readStrongBinder(); if (u != null) animate(u, 0, cb, REASON_DEVELOPER_ANIMATION); ok(reply); return true; }
			case 7: { CameraUpdateFactoryImpl.Update u = update(data); int d = data.readInt(); IBinder cb = data.readStrongBinder(); if (u != null) animate(u, d, cb, REASON_DEVELOPER_ANIMATION); ok(reply); return true; }
			case 8: stopAnimation(false); ok(reply); return true;
			case 9: return addShape(data, reply, ShapeImpl.POLYLINE, "pl");
			case 10: return addShape(data, reply, ShapeImpl.POLYGON, "pg");
			case 11: {
				MarkerImpl m = new MarkerImpl(this, newId("m"));
				if (data.readInt() != 0)
					m.readOptions(data);
				markers.add(m);
				changed();
				okBinder(reply, m);
				return true;
			}
			case 12: case 13: /* ground and tile overlays: not drawn */
				Log.w(TAG, "ground/tile overlays are not supported");
				okBinder(reply, null);
				return true;
			case 14: markers.clear(); shapes.clear(); infoWindowMarker = null; changed(); ok(reply); return true;
			case 15: okInt(reply, mapType); return true;
			case 16: mapType = data.readInt(); ok(reply); return true;
			case 17: okBool(reply, traffic); return true;
			case 18: traffic = data.readInt() != 0; ok(reply); return true;
			case 19: okBool(reply, indoor); return true;
			case 20: indoor = data.readInt() != 0; okBool(reply, true); return true;
			case 21: okBool(reply, myLocation); return true;
			case 22: myLocation = data.readInt() != 0; ok(reply); return true;
			case 23: reply.writeNoException(); reply.writeInt(0); return true; /* getMyLocation */
			case 24: ok(reply); return true; /* setLocationSource */
			case 25: okBinder(reply, ui); return true;
			case 26: okBinder(reply, new ProjectionImpl(view, camera)); return true;
			case 27: cameraChange = data.readStrongBinder(); ok(reply); return true;
			case 28: mapClick = data.readStrongBinder(); ok(reply); return true;
			case 29: mapLongClick = data.readStrongBinder(); ok(reply); return true;
			case 30: markerClick = data.readStrongBinder(); ok(reply); return true;
			case 31: markerDrag = data.readStrongBinder(); ok(reply); return true;
			case 32: infoWindowClick = data.readStrongBinder(); ok(reply); return true;
			case 33: infoWindowAdapter = data.readStrongBinder(); ok(reply); return true;
			case 34: okBinder(reply, null); return true;
			case 35: return addShape(data, reply, ShapeImpl.CIRCLE, "c");
			case 36: myLocationChange = data.readStrongBinder(); ok(reply); return true;
			case 37: myLocationButton = data.readStrongBinder(); ok(reply); return true;
			case 38: ok(reply); return true; /* snapshot */
			case 39:
				view.padLeft = data.readInt();
				view.padTop = data.readInt();
				view.padRight = data.readInt();
				view.padBottom = data.readInt();
				changed();
				ok(reply);
				return true;
			case 40: okBool(reply, buildings); return true;
			case 41: buildings = data.readInt() != 0; ok(reply); return true;
			case 42:
				mapLoaded = data.readStrongBinder();
				loadedReported = false;
				changed();
				ok(reply);
				return true;
			case 51: ok(reply); return true; /* setWatermarkEnabled */
			case 54: case 55: case 56: case 57: case 58: ok(reply); return true; /* lifecycle */
			case 59: okBool(reply, false); return true;
			case 60: reply.writeNoException(); reply.writeInt(0); return true; /* onSaveInstanceState */
			case 61: ok(reply); return true; /* setContentDescription */
			case 80: poiClick = data.readStrongBinder(); ok(reply); return true;
			case 81: case 82: ok(reply); return true;
			case 83: groundOverlayClick = data.readStrongBinder(); ok(reply); return true;
			case 84: infoWindowLongClick = data.readStrongBinder(); ok(reply); return true;
			case 85: polygonClick = data.readStrongBinder(); ok(reply); return true;
			case 86: infoWindowClose = data.readStrongBinder(); ok(reply); return true;
			case 87: polylineClick = data.readStrongBinder(); ok(reply); return true;
			case 89: circleClick = data.readStrongBinder(); ok(reply); return true;
			case 91: okBool(reply, true); return true; /* setMapStyle: accepted, not applied */
			case 92: minZoom = data.readFloat(); setCamera(camera); ok(reply); return true;
			case 93: maxZoom = data.readFloat(); setCamera(camera); ok(reply); return true;
			case 94: minZoom = 0; maxZoom = 21; ok(reply); return true;
			case 95: targetBounds = MapsParcel.readBoundsArg(data); ok(reply); return true;
			case 96: moveStarted = data.readStrongBinder(); ok(reply); return true;
			case 97: move = data.readStrongBinder(); ok(reply); return true;
			case 98: moveCanceled = data.readStrongBinder(); ok(reply); return true;
			case 99: idle = data.readStrongBinder(); ok(reply); return true;
			case 101: case 102: ok(reply); return true; /* onStart, onStop */
			case 107: myLocationClick = data.readStrongBinder(); ok(reply); return true;
		}
		return false;
	}

	private boolean addShape(Parcel data, Parcel reply, int kind, String prefix) {
		ShapeImpl s = new ShapeImpl(this, newId(prefix), kind);
		if (data.readInt() != 0)
			s.readOptions(data);
		shapes.add(s);
		changed();
		okBinder(reply, s);
		return true;
	}
}
