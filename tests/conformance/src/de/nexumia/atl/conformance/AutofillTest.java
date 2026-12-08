package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** View's autofill importance; React Native's text inputs ask for it when attached. */
public class AutofillTest extends AndroidTestCase {
	public void testImportantForAutofill() throws Exception {
		final AtomicReference<boolean[]> result = new AtomicReference<>();
		final AtomicReference<Integer> mode = new AtomicReference<>();
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				FrameLayout parent = new FrameLayout(getContext());
				EditText edit = new EditText(getContext());
				parent.addView(edit);
				mode.set(edit.getImportantForAutofill());
				boolean auto = edit.isImportantForAutofill();
				edit.setId(42); // generated-style id, not a resource of the app
				boolean generatedId = edit.isImportantForAutofill();
				edit.setAutofillHints("username"); // View.AUTOFILL_HINT_USERNAME
				boolean hints = edit.isImportantForAutofill();
				edit.setAutofillHints((String[])null);
				edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);
				boolean yes = edit.isImportantForAutofill();
				parent.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
				boolean excluded = edit.isImportantForAutofill();
				parent.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_AUTO);
				edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
				boolean no = edit.isImportantForAutofill();
				result.set(new boolean[] {auto, generatedId, hints, yes, excluded, no});
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		boolean[] r = result.get();
		assertEquals(View.IMPORTANT_FOR_AUTOFILL_AUTO, (int)mode.get());
		assertFalse("auto without id", r[0]);
		assertFalse("generated id", r[1]);
		assertTrue("hints", r[2]);
		assertTrue("yes", r[3]);
		assertFalse("parent excludes descendants", r[4]);
		assertFalse("no", r[5]);
	}
}
