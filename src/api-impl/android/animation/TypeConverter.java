/* Copyright (C) 2013 The Android Open Source Project, Apache License 2.0 */
package android.animation;

/**
 * Abstract base class used convert type T to another type V. This
 * is necessary when the value types of in animation are different
 * from the property type.
 */
public abstract class TypeConverter<T, V> {
	private Class<T> mFromClass;
	private Class<V> mToClass;

	public TypeConverter(Class<T> fromClass, Class<V> toClass) {
		mFromClass = fromClass;
		mToClass = toClass;
	}

	Class<V> getTargetType() {
		return mToClass;
	}

	Class<T> getSourceType() {
		return mFromClass;
	}

	public abstract V convert(T value);
}
