package android.animation;

import android.util.Log;
import android.util.Property;
import java.lang.reflect.Method;

public class PropertyValuesHolder {

	private float values_float[];
	private int values_int[];
	private Object values_object[];
	private Object value;
	private Keyframe values_keyframe[];

	private String property_name;
	private Method setter;
	Property property;
	private TypeEvaluator<Object> evaluator;

	public static PropertyValuesHolder ofFloat(String propertyName, float... values) {
		PropertyValuesHolder propertyValuesHolder = new PropertyValuesHolder();
		propertyValuesHolder.values_float = values;
		propertyValuesHolder.property_name = propertyName;
		propertyValuesHolder.value = values[0];
		return propertyValuesHolder;
	}

	public static PropertyValuesHolder ofObject(String propertyName, TypeEvaluator evaluator, Object... values) {
		PropertyValuesHolder propertyValuesHolder = new PropertyValuesHolder();
		propertyValuesHolder.values_object = values;
		propertyValuesHolder.property_name = propertyName;
		propertyValuesHolder.value = values[0];
		propertyValuesHolder.evaluator = evaluator;
		return propertyValuesHolder;
	}

	public static PropertyValuesHolder ofInt(String propertyName, int... values) {
		PropertyValuesHolder propertyValuesHolder = new PropertyValuesHolder();
		propertyValuesHolder.values_int = values;
		propertyValuesHolder.property_name = propertyName;
		propertyValuesHolder.value = values[0];
		return propertyValuesHolder;
	}

	public static PropertyValuesHolder ofKeyframe(String propertyName, Keyframe... values) {
		PropertyValuesHolder propertyValuesHolder = new PropertyValuesHolder();
		propertyValuesHolder.values_keyframe = values;
		propertyValuesHolder.property_name = propertyName;
		propertyValuesHolder.value = values[0].getValue();
		return propertyValuesHolder;
	}

	public static PropertyValuesHolder ofFloat(Property property, float... values) {
		PropertyValuesHolder propertyValuesHolder = new PropertyValuesHolder();
		propertyValuesHolder.values_float = values;
		propertyValuesHolder.property_name = property.getName();
		propertyValuesHolder.property = property;
		propertyValuesHolder.value = values[0];
		return propertyValuesHolder;
	}

	public static PropertyValuesHolder ofObject(Property property, TypeEvaluator evaluator, Object... values) {
		PropertyValuesHolder propertyValuesHolder = new PropertyValuesHolder();
		propertyValuesHolder.values_object = values;
		propertyValuesHolder.property_name = property.getName();
		propertyValuesHolder.property = property;
		propertyValuesHolder.value = values[0];
		propertyValuesHolder.evaluator = evaluator;
		return propertyValuesHolder;
	}

	public static PropertyValuesHolder ofInt(Property property, int... values) {
		PropertyValuesHolder propertyValuesHolder = new PropertyValuesHolder();
		propertyValuesHolder.values_int = values;
		propertyValuesHolder.property_name = property.getName();
		propertyValuesHolder.property = property;
		propertyValuesHolder.value = values[0];
		return propertyValuesHolder;
	}

	public static PropertyValuesHolder ofKeyframe(Property property, Keyframe... values) {
		PropertyValuesHolder propertyValuesHolder = new PropertyValuesHolder();
		propertyValuesHolder.values_keyframe = values;
		propertyValuesHolder.property_name = property.getName();
		propertyValuesHolder.property = property;
		propertyValuesHolder.value = values[0].getValue();
		return propertyValuesHolder;
	}

	public void setIntValues(int... values) {
		values_int = values;
		values_keyframe = null;
	}

	public void setFloatValues(float... values) {
		values_float = values;
		values_keyframe = null;
	}

	public void setObjectValues(Object... values) {
		values_object = values;
		values_keyframe = null;
	}

	public void setKeyframes(Keyframe... values) {
		values_keyframe = values;
		values_float = null;
		values_int = null;
		values_object = null;
	}

	public String getProperty_name() {
		return property_name;
	}

	public void setProperty_name(String propertyName) {
		this.property_name = propertyName;
		property = null;
	}

	public void setProperty(Property property) {
		property_name = property.getName();
		this.property = property;
	}

	public void init() {}

	public Object getAnimatedValue() {
		return value;
	}

	public void setEvaluator(TypeEvaluator<Object> evaluator) {
		this.evaluator = evaluator;
	}

	public void calculateValue(float fraction) {
		if (values_keyframe != null && values_keyframe.length > 0) {
			value = keyframeValue(fraction);
			return;
		}
		if (fraction < 0f)
			fraction = 0f;
		if (fraction > 1f)
			fraction = 1f;
		if (values_object != null && evaluator != null) {
			int i = (int)(fraction * (values_object.length - 1));
			float f = fraction * (values_object.length - 1) - i;
			value = evaluator.evaluate(f, values_object[i], values_object[i >= values_object.length - 1 ? i : i + 1]);
		} else if (values_object != null) {
			value = values_object[(int)(fraction * (values_object.length - 1) + 0.5f)];
		} else if (values_float != null) {
			int i = (int)(fraction * (values_float.length - 1));
			float f = fraction * (values_float.length - 1) - i;
			value = values_float[i] * (1 - f) + ((f != 0.f) ? values_float[i + 1] * f : 0.f);
		} else if (values_int != null) {
			int i = (int)(fraction * (values_int.length - 1));
			float f = fraction * (values_int.length - 1) - i;
			value = (int)(values_int[i] * (1 - f) + ((f != 0.f) ? values_int[i + 1] * f : 0.f) + 0.5f);
		} else {
			Log.e("PropertyValuesHolder", "No values set");
		}
	}

	/* Like Android's KeyframeSet.getValue(): the interval around the fraction
	 * (the first or last one outside 0..1), the next keyframe's interpolator
	 * on the fraction within the interval, then the evaluator or a linear
	 * mix of int and float values. */
	private Object keyframeValue(float fraction) {
		Keyframe[] kfs = values_keyframe;
		int n = kfs.length;
		if (n == 1)
			return kfs[0].getValue();
		int next = n - 1;
		if (fraction <= 0f) {
			next = 1;
		} else if (fraction < 1f) {
			for (int i = 1; i < n; i++) {
				if (fraction < kfs[i].getFraction()) {
					next = i;
					break;
				}
			}
		}
		Keyframe prevKf = kfs[next - 1];
		Keyframe nextKf = kfs[next];
		float span = nextKf.getFraction() - prevKf.getFraction();
		float t = span != 0f ? (fraction - prevKf.getFraction()) / span : 1f;
		TimeInterpolator interpolator = nextKf.getInterpolator();
		if (interpolator != null)
			t = interpolator.getInterpolation(t);
		Object a = prevKf.getValue();
		Object b = nextKf.getValue();
		if (a == null || b == null)
			return b != null ? b : a;
		if (evaluator != null)
			return evaluator.evaluate(t, a, b);
		if (a instanceof Integer && b instanceof Integer) {
			int ia = (Integer)a;
			return (int)(ia + t * ((Integer)b - ia));
		}
		if (a instanceof Number && b instanceof Number) {
			float fa = ((Number)a).floatValue();
			return fa + t * (((Number)b).floatValue() - fa);
		}
		return t < 1f ? a : b;
	}

	/* Keyframes created without a value take the target's current value. */
	private void fillKeyframes(Object current) {
		for (Keyframe kf : values_keyframe) {
			if (!kf.hasValue())
				kf.setValue(current);
		}
	}

	private boolean keyframesNeedValue() {
		for (Keyframe kf : values_keyframe) {
			if (!kf.hasValue())
				return true;
		}
		return false;
	}

	private Class<?> keyframeClass() {
		for (Keyframe kf : values_keyframe) {
			Class<?> type = kf.getType();
			if (type != Object.class)
				return type;
			if (kf.hasValue())
				return kf.getValue().getClass();
		}
		return Object.class;
	}

	public PropertyValuesHolder clone() {
		PropertyValuesHolder propertyValuesHolder = new PropertyValuesHolder();
		propertyValuesHolder.property = property;
		propertyValuesHolder.property_name = property_name;
		propertyValuesHolder.setter = setter;
		propertyValuesHolder.value = value;
		propertyValuesHolder.values_float = values_float;
		propertyValuesHolder.values_int = values_int;
		propertyValuesHolder.values_object = values_object;
		if (values_keyframe != null) {
			propertyValuesHolder.values_keyframe = new Keyframe[values_keyframe.length];
			for (int i = 0; i < values_keyframe.length; i++)
				propertyValuesHolder.values_keyframe[i] = values_keyframe[i].clone();
		}
		propertyValuesHolder.evaluator = evaluator;
		return propertyValuesHolder;
	}

	public void setupSetterAndGetter(Object target) {
		if (property != null) {
			setter = null;
			if (values_int != null && values_int.length == 1) {
				values_int = new int[] {(Integer)property.get(target), values_int[0]};
			} else if (values_float != null && values_float.length == 1) {
				values_float = new float[] {(Float)property.get(target), values_float[0]};
			} else if (values_object != null && values_object.length == 1) {
				values_object = new Object[] {property.get(target), values_object[0]};
			} else if (values_keyframe != null && keyframesNeedValue()) {
				fillKeyframes(property.get(target));
			}
			return;
		}
		/* an animator without a property name (e.g. one that only has propertyXName/propertyYName
		 * and a path in XML) has nothing to set */
		if (property_name == null || property_name.isEmpty()) {
			setter = null;
			return;
		}
		try {
			Class<?> clazz;
			if (values_keyframe != null) {
				clazz = keyframeClass();
			} else if (values_float != null) {
				clazz = float.class;
			} else if (values_int != null) {
				clazz = int.class;
			} else {
				clazz = values_object[0].getClass();
			}
			setter = target.getClass().getMethod("set" + property_name.substring(0, 1).toUpperCase() + property_name.substring(1), clazz);
			Method getter = target.getClass().getMethod("get" + property_name.substring(0, 1).toUpperCase() + property_name.substring(1));
			if (values_int != null && values_int.length == 1) {
				values_int = new int[] {(Integer)getter.invoke(target), values_int[0]};
			} else if (values_float != null && values_float.length == 1) {
				values_float = new float[] {(Float)getter.invoke(target), values_float[0]};
			} else if (values_object != null && values_object.length == 1) {
				values_object = new Object[] {getter.invoke(target), values_object[0]};
			} else if (values_keyframe != null && keyframesNeedValue()) {
				fillKeyframes(getter.invoke(target));
			}
		} catch (ReflectiveOperationException e) {
			Log.e("PropertyValuesHolder", "failed to setup setter and getter", e);
		}
	}

	public void setupStartValue(Object target) {
	}

	public void setupEndValue(Object target) {
	}

	private boolean warnedNoSetter;

	public void setAnimatedValue(Object target) {
		if (property != null) {
			property.set(target, value);
			return;
		} else if (setter != null && value != null) {
			try {
				setter.invoke(target, value);
			} catch (ReflectiveOperationException e) {
				Log.e("PropertyValuesHolder", "failed to invoke setter", e);
			}
		} else if (!warnedNoSetter) {
			/* once: an animator runs this in every frame */
			warnedNoSetter = true;
			Log.e("PropertyValuesHolder", "no setter or value set for " + property_name);
		}
	}
}
