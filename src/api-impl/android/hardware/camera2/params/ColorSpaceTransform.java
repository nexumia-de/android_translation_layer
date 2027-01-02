package android.hardware.camera2.params;

import android.util.Rational;

public final class ColorSpaceTransform {
	private final Rational[] elements;

	public ColorSpaceTransform(Rational[] elements) {
		this.elements = elements.clone();
	}

	public Rational getElement(int column, int row) {
		return elements[row * 3 + column];
	}
}
