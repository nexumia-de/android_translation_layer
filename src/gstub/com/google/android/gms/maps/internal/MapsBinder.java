package com.google.android.gms.maps.internal;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

/*
 * Base of the Maps interfaces gstub implements by hand (no AIDL compiler in the build).
 * Transaction codes are the AIDL ids + 1. Unknown calls are logged and answered without a
 * value, which the client reads as 0 / null / false.
 */
abstract class MapsBinder extends Binder {
	static final String TAG = "GmsMaps";
	private final String descriptor;

	MapsBinder(String descriptor) {
		this.descriptor = descriptor;
	}

	@Override
	public String getInterfaceDescriptor() {
		return descriptor;
	}

	@Override
	protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
		if (reply == null)
			reply = Parcel.obtain();
		try {
			if (data != null)
				data.enforceInterface(descriptor);
			if (!handle(code, data, reply)) {
				Log.w(TAG, descriptor.substring(descriptor.lastIndexOf('.') + 1) + ": not implemented: transaction " + code);
				reply.writeNoException();
			}
		} catch (RuntimeException e) {
			Log.w(TAG, descriptor.substring(descriptor.lastIndexOf('.') + 1) + ": transaction " + code + " failed", e);
			reply.setDataPosition(0);
			reply.writeNoException();
		}
		return true;
	}

	/** Handles a call and writes the reply (including writeNoException); false if unknown. */
	abstract boolean handle(int code, Parcel data, Parcel reply);

	/* helpers for replies */

	static void ok(Parcel reply) {
		reply.writeNoException();
	}

	static void okInt(Parcel reply, int v) {
		reply.writeNoException();
		reply.writeInt(v);
	}

	static void okBool(Parcel reply, boolean v) {
		okInt(reply, v ? 1 : 0);
	}

	static void okFloat(Parcel reply, float v) {
		reply.writeNoException();
		reply.writeFloat(v);
	}

	static void okBinder(Parcel reply, IBinder b) {
		reply.writeNoException();
		reply.writeStrongBinder(b);
	}

	static void okString(Parcel reply, String s) {
		reply.writeNoException();
		reply.writeString(s);
	}

	/** Calls method code of a client callback; returns the reply (exception already read) or null. */
	static Parcel call(IBinder target, String descriptor, int code, Writer args) {
		if (target == null)
			return null;
		Parcel data = Parcel.obtain();
		Parcel reply = Parcel.obtain();
		try {
			data.writeInterfaceToken(descriptor);
			if (args != null)
				args.write(data);
			target.transact(code, data, reply, 0);
			reply.readException();
			return reply;
		} catch (RemoteException | RuntimeException e) {
			Log.w(TAG, "callback " + descriptor + " failed", e);
			return null;
		}
	}

	interface Writer {
		void write(Parcel p);
	}

	static final String P = "com.google.android.gms.maps.internal.";
	static final String M = "com.google.android.gms.maps.model.internal.";
}
