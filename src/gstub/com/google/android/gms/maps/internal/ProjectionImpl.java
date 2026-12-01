package com.google.android.gms.maps.internal;

import android.graphics.Point;
import android.os.Parcel;
import com.google.android.gms.maps.internal.MapsParcel.Camera;
import com.google.android.gms.maps.internal.MapsParcel.LatLng;

/* IProjectionDelegate, for the camera at the time getProjection was called (as in Google's) */
public class ProjectionImpl extends MapsBinder {
	private final TileMapView view;
	private final Camera camera;

	ProjectionImpl(TileMapView view, Camera camera) {
		super(P + "IProjectionDelegate");
		this.view = view;
		this.camera = new Camera(camera.target, camera.zoom, camera.tilt, camera.bearing);
	}

	@Override
	boolean handle(int code, Parcel data, Parcel reply) {
		switch (code) {
			case 1: {
				Object o = ObjectWrapper.unwrap(data.readStrongBinder());
				LatLng l = null;
				if (o instanceof Point)
					l = view.fromScreen(((Point)o).x, ((Point)o).y, camera);
				reply.writeNoException();
				MapsParcel.writeLatLngResult(reply, l);
				return true;
			}
			case 2: {
				LatLng l = MapsParcel.readLatLngArg(data);
				Point p = null;
				if (l != null) {
					float[] s = view.toScreen(l, camera);
					p = new Point(Math.round(s[0]), Math.round(s[1]));
				}
				okBinder(reply, ObjectWrapper.wrap(p));
				return true;
			}
			case 3: {
				int w = view.getWidth(), h = view.getHeight();
				reply.writeNoException();
				reply.writeInt(1);
				MapsParcel.writeVisibleRegion(reply, view.fromScreen(0, h, camera), view.fromScreen(w, h, camera),
							      view.fromScreen(0, 0, camera), view.fromScreen(w, 0, camera));
				return true;
			}
		}
		return false;
	}
}
