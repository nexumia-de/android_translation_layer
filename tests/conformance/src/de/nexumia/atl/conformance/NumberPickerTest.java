package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.ContextThemeWrapper;
import android.widget.NumberPicker;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** NumberPicker's range, value and wrapping (DB Navigator's time picker). */
public class NumberPickerTest extends AndroidTestCase {
	private int calls;

	public void testRangeAndValue() throws Exception {
		final Throwable[] failure = new Throwable[1];
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					check();
				} catch (Throwable t) {
					failure[0] = t;
				}
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		if (failure[0] instanceof Error)
			throw (Error)failure[0];
		if (failure[0] instanceof Exception)
			throw (Exception)failure[0];
	}

	private void check() {
		// android.R.style.Theme_Material (ATL's android.R does not name it)
		NumberPicker picker = new NumberPicker(new ContextThemeWrapper(getContext(), 0x01030224));
		picker.setOnValueChangedListener(new NumberPicker.OnValueChangeListener() {
			@Override
			public void onValueChange(NumberPicker view, int oldValue, int newValue) {
				calls++;
			}
		});
		picker.setMinValue(0);
		picker.setMaxValue(59);
		picker.setValue(30);
		assertEquals(0, picker.getMinValue());
		assertEquals(59, picker.getMaxValue());
		assertEquals(30, picker.getValue());
		assertTrue(picker.getWrapSelectorWheel());
		picker.setValue(60);
		assertEquals(0, picker.getValue());
		picker.setWrapSelectorWheel(false);
		assertFalse(picker.getWrapSelectorWheel());
		picker.setValue(75);
		assertEquals(59, picker.getValue());
		picker.setMaxValue(2);
		assertEquals(2, picker.getValue());
		picker.setMinValue(1);
		String[] names = {"one", "two"};
		picker.setDisplayedValues(names);
		assertEquals("two", picker.getDisplayedValues()[1]);
		assertEquals("only the user's changes are reported", 0, calls);
	}
}
