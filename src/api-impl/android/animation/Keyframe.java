package android.animation;

/**
 * A time/value pair for an animation, used with
 * {@link PropertyValuesHolder#ofKeyframe(String, Keyframe...)}.
 *
 * Android has one subclass per value type; here a single class keeps the
 * type in {@link #getType()}.
 */
public class Keyframe implements Cloneable {
	private float fraction;
	private Object value;
	private Class<?> type = Object.class;
	private boolean hasValue;
	private TimeInterpolator interpolator;

	private static Keyframe create(float fraction, Class<?> type) {
		Keyframe kf = new Keyframe();
		kf.fraction = fraction;
		kf.type = type;
		return kf;
	}

	public static Keyframe ofInt(float fraction, int value) {
		Keyframe kf = create(fraction, int.class);
		kf.setValue(value);
		return kf;
	}

	public static Keyframe ofInt(float fraction) {
		return create(fraction, int.class);
	}

	public static Keyframe ofFloat(float fraction, float value) {
		Keyframe kf = create(fraction, float.class);
		kf.setValue(value);
		return kf;
	}

	public static Keyframe ofFloat(float fraction) {
		return create(fraction, float.class);
	}

	public static Keyframe ofObject(float fraction, Object value) {
		Keyframe kf = create(fraction, value != null ? value.getClass() : Object.class);
		kf.setValue(value);
		return kf;
	}

	public static Keyframe ofObject(float fraction) {
		return create(fraction, Object.class);
	}

	public boolean hasValue() {
		return hasValue;
	}

	public Object getValue() {
		return value;
	}

	public void setValue(Object value) {
		if (type == int.class && value instanceof Number)
			value = ((Number)value).intValue();
		else if (type == float.class && value instanceof Number)
			value = ((Number)value).floatValue();
		this.value = value;
		hasValue = value != null;
	}

	public float getFraction() {
		return fraction;
	}

	public void setFraction(float fraction) {
		this.fraction = fraction;
	}

	public TimeInterpolator getInterpolator() {
		return interpolator;
	}

	/** Interpolator for the interval between the previous keyframe and this one. */
	public void setInterpolator(TimeInterpolator interpolator) {
		this.interpolator = interpolator;
	}

	public Class getType() {
		return type;
	}

	@Override
	public Keyframe clone() {
		Keyframe kf = create(fraction, type);
		kf.value = value;
		kf.hasValue = hasValue;
		kf.interpolator = interpolator;
		return kf;
	}
}
