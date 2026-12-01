package com.google.android.gms.maps.internal;

import android.os.Parcel;
import com.google.android.gms.maps.internal.MapsParcel.Camera;
import com.google.android.gms.maps.internal.MapsParcel.LatLng;

/* ICameraUpdateFactoryDelegate: each method returns a wrapped Update the map applies. */
public class CameraUpdateFactoryImpl extends MapsBinder {
	CameraUpdateFactoryImpl() {
		super(P + "ICameraUpdateFactoryDelegate");
	}

	/** A camera change, applied to the current camera of a map of the given size. */
	static final class Update {
		static final int ZOOM_BY = 1, SCROLL_BY = 2, ZOOM_TO = 3, POSITION = 4, BOUNDS = 5;
		int kind;
		float zoom;
		float x, y;
		boolean focus;
		Camera camera;
		LatLng target;
		LatLng[] bounds;
		int padding, width, height;

		/* the map's projection: px per world unit is 256 * density * 2^zoom */
		Camera apply(Camera cur, TileMapView view) {
			Camera c = new Camera(cur.target, cur.zoom, cur.tilt, cur.bearing);
			switch (kind) {
				case ZOOM_BY:
					if (focus) {
						/* keep the focus point at the same place on the screen */
						LatLng at = view.fromScreen(x, y, cur);
						c.zoom = cur.zoom + zoom;
						c.target = view.targetKeeping(at, x, y, c);
					} else {
						c.zoom = cur.zoom + zoom;
					}
					break;
				case SCROLL_BY:
					c.target = view.fromScreen(view.centerX() + x, view.centerY() + y, cur);
					break;
				case ZOOM_TO:
					c.zoom = zoom;
					break;
				case POSITION:
					c = new Camera(camera.target, camera.zoom, camera.tilt, camera.bearing);
					break;
				case BOUNDS: {
					int w = width > 0 ? width : view.contentWidth();
					int h = height > 0 ? height : view.contentHeight();
					c = TileMapView.fit(bounds[0], bounds[1], w, h, padding, view.density(), cur);
					break;
				}
				default:
					if (target != null)
						c.target = target;
					if (!Float.isNaN(zoom))
						c.zoom = zoom;
			}
			return c;
		}
	}

	private static Update update(int kind) {
		Update u = new Update();
		u.kind = kind;
		return u;
	}

	@Override
	boolean handle(int code, Parcel data, Parcel reply) {
		Update u;
		switch (code) {
			case 1: /* zoomIn */
				u = update(Update.ZOOM_BY);
				u.zoom = 1;
				break;
			case 2: /* zoomOut */
				u = update(Update.ZOOM_BY);
				u.zoom = -1;
				break;
			case 3: /* scrollBy */
				u = update(Update.SCROLL_BY);
				u.x = data.readFloat();
				u.y = data.readFloat();
				break;
			case 4: /* zoomTo */
				u = update(Update.ZOOM_TO);
				u.zoom = data.readFloat();
				break;
			case 5: /* zoomBy */
				u = update(Update.ZOOM_BY);
				u.zoom = data.readFloat();
				break;
			case 6: /* zoomByWithFocus */
				u = update(Update.ZOOM_BY);
				u.zoom = data.readFloat();
				u.x = data.readInt();
				u.y = data.readInt();
				u.focus = true;
				break;
			case 7: /* newCameraPosition */
				u = update(Update.POSITION);
				u.camera = MapsParcel.readCameraArg(data);
				if (u.camera == null)
					return false;
				break;
			case 8: /* newLatLng */
				u = update(0);
				u.target = MapsParcel.readLatLngArg(data);
				u.zoom = Float.NaN;
				break;
			case 9: /* newLatLngZoom */
				u = update(0);
				u.target = MapsParcel.readLatLngArg(data);
				u.zoom = data.readFloat();
				break;
			case 10: /* newLatLngBounds */
				u = update(Update.BOUNDS);
				u.bounds = MapsParcel.readBoundsArg(data);
				u.padding = data.readInt();
				break;
			case 11: /* newLatLngBoundsWithSize */
				u = update(Update.BOUNDS);
				u.bounds = MapsParcel.readBoundsArg(data);
				u.width = data.readInt();
				u.height = data.readInt();
				u.padding = data.readInt();
				break;
			default:
				return false;
		}
		okBinder(reply, ObjectWrapper.wrap(u));
		return true;
	}
}
