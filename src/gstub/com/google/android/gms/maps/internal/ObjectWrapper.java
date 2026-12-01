package com.google.android.gms.maps.internal;

import android.os.Binder;
import android.os.IBinder;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/*
 * IObjectWrapper: an object handed across the Maps interfaces inside this process. The client
 * library unwraps it by reading the one private field of the binder's class, so this class
 * must have exactly one, private.
 */
public final class ObjectWrapper extends Binder {
	private final Object wrapped;

	ObjectWrapper(Object wrapped) {
		this.wrapped = wrapped;
	}

	static IBinder wrap(Object o) {
		return o == null ? null : new ObjectWrapper(o);
	}

	/** Unwraps this class or the client's own ObjectWrapper (one instance field). */
	static Object unwrap(IBinder b) {
		if (b == null)
			return null;
		if (b instanceof ObjectWrapper)
			return ((ObjectWrapper)b).wrapped;
		for (Field f : b.getClass().getDeclaredFields()) {
			if (f.isSynthetic() || Modifier.isStatic(f.getModifiers()))
				continue;
			try {
				f.setAccessible(true);
				return f.get(b);
			} catch (ReflectiveOperationException | RuntimeException e) {
				return null;
			}
		}
		return null;
	}
}
