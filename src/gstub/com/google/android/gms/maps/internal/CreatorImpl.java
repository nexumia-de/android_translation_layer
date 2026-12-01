package com.google.android.gms.maps.internal;

import android.content.Context;
import android.os.Parcel;
import android.util.Log;

/*
 * ICreator, loaded by the Google Maps client library from the GMS package's class loader. Maps
 * are drawn by gstub itself (TileMapView: OpenStreetMap tiles, markers and shapes) instead of
 * Google's renderer; Street View is not available.
 */
public class CreatorImpl extends MapsBinder {
	public CreatorImpl() {
		super(P + "ICreator");
	}

	private static Context context(Object o) {
		return o instanceof Context ? (Context)o : null;
	}

	@Override
	boolean handle(int code, Parcel data, Parcel reply) {
		switch (code) {
			case 1: /* init(resources) */
			case 6: /* initV2(resources, version) */
			case 10: /* logInitialization(context, renderer) */
				ok(reply);
				return true;
			case 2: { /* newMapFragmentDelegate(activity) */
				Context c = context(ObjectWrapper.unwrap(data.readStrongBinder()));
				okBinder(reply, c == null ? null : new MapViewDelegateImpl(c, true));
				return true;
			}
			case 3: { /* newMapViewDelegate(context, options) */
				Context c = context(ObjectWrapper.unwrap(data.readStrongBinder()));
				if (c == null) {
					Log.w(TAG, "newMapViewDelegate without a context");
					okBinder(reply, null);
					return true;
				}
				MapViewDelegateImpl d = new MapViewDelegateImpl(c, false);
				if (data.readInt() != 0) {
					try {
						d.map().readOptions(data);
					} catch (RuntimeException e) {
						Log.w(TAG, "GoogleMapOptions not read", e);
					}
				}
				okBinder(reply, d);
				return true;
			}
			case 4:
				okBinder(reply, new CameraUpdateFactoryImpl());
				return true;
			case 5:
				okBinder(reply, new BitmapDescriptorFactoryImpl());
				return true;
			case 7: /* Street View */
			case 8:
				okBinder(reply, null);
				return true;
			case 9: /* getRendererType: LEGACY */
				okInt(reply, 1);
				return true;
			case 12:
				ok(reply);
				return true;
		}
		return false;
	}
}
