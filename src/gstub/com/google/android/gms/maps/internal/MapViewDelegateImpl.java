package com.google.android.gms.maps.internal;

import android.content.Context;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;

/* IMapViewDelegate (MapView) and IMapFragmentDelegate (MapFragment): one GoogleMapImpl each. */
public class MapViewDelegateImpl extends MapsBinder {
	private final GoogleMapImpl map;
	private final boolean fragment;

	MapViewDelegateImpl(Context context, boolean fragment) {
		super(fragment ? P + "IMapFragmentDelegate" : P + "IMapViewDelegate");
		this.fragment = fragment;
		map = new GoogleMapImpl(context);
	}

	GoogleMapImpl map() {
		return map;
	}

	private void mapAsync(final IBinder callback) {
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				call(callback, P + "IOnMapReadyCallback", 1, new Writer() {
					@Override
					public void write(Parcel p) {
						p.writeStrongBinder(map);
					}
				});
			}
		});
	}

	@Override
	boolean handle(int code, Parcel data, Parcel reply) {
		if (fragment) {
			/* getMap, onInflate, onCreate, onCreateView, onResume, onPause, onDestroyView,
			 * onDestroy, onLowMemory, onSaveInstanceState, isReady, getMapAsync, ... */
			switch (code) {
				case 1: okBinder(reply, map); return true;
				case 4: /* onCreateView(layoutInflater, container, savedInstanceState) */
					okBinder(reply, ObjectWrapper.wrap(map.view));
					return true;
				case 10: reply.writeNoException(); reply.writeInt(0); return true;
				case 11: okBool(reply, true); return true;
				case 12: mapAsync(data.readStrongBinder()); ok(reply); return true;
				case 2: case 3: case 5: case 6: case 7: case 8: case 9: case 13: case 14: case 15: case 16:
					ok(reply);
					return true;
			}
			return false;
		}
		switch (code) {
			case 1: okBinder(reply, map); return true;
			case 7: reply.writeNoException(); reply.writeInt(0); return true; /* onSaveInstanceState */
			case 8: okBinder(reply, ObjectWrapper.wrap(map.view)); return true;
			case 9: mapAsync(data.readStrongBinder()); ok(reply); return true;
			case 2: case 3: case 4: case 5: case 6: case 10: case 11: case 12: case 13:
				ok(reply);
				return true;
		}
		return false;
	}
}
