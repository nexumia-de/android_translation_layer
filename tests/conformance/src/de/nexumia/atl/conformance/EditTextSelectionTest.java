package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.widget.EditText;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Cursor and selection of an EditText. Apps that write the typed text back with setText() put the
 * cursor at its end with setSelection() (Bumble's search fields). */
public class EditTextSelectionTest extends AndroidTestCase {
	public void testSelection() throws Exception {
		final AtomicReference<Object[]> result = new AtomicReference<>();
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				Object[] r = new Object[12];
				try {
					EditText edit = new EditText(getContext());
					edit.setText("hello");
					r[0] = edit.getSelectionStart();
					r[1] = edit.getSelectionEnd();
					edit.setSelection(5);
					r[2] = edit.getSelectionStart();
					r[3] = edit.getSelectionEnd();
					edit.setSelection(1, 3);
					r[4] = edit.getSelectionStart();
					r[5] = edit.getSelectionEnd();
					edit.selectAll();
					r[6] = edit.getSelectionStart();
					r[7] = edit.getSelectionEnd();
					/* a character outside the BMP is two chars for Java */
					edit.setText("a😀b");
					edit.setSelection(3);
					r[8] = edit.getSelectionStart();
					edit.setSelection(4);
					r[9] = edit.getSelectionEnd();
					try {
						edit.setSelection(5);
						r[10] = "no exception";
					} catch (IndexOutOfBoundsException e) {
						r[10] = "thrown";
					}
				} catch (Throwable t) {
					r[11] = t;
				}
				result.set(r);
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		Object[] r = result.get();
		assertNull(String.valueOf(r[11]), r[11]);
		/* setText() puts the cursor at the start */
		assertEquals(0, r[0]);
		assertEquals(0, r[1]);
		assertEquals(5, r[2]);
		assertEquals(5, r[3]);
		assertEquals(1, r[4]);
		assertEquals(3, r[5]);
		assertEquals(0, r[6]);
		assertEquals(5, r[7]);
		assertEquals(3, r[8]);
		assertEquals(4, r[9]);
		assertEquals("thrown", r[10]);
	}
}
