package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** What an EditText tells its TextWatchers when the text is set. */
public class TextWatcherTest extends AndroidTestCase {
	/* React Native keeps the text from beforeTextChanged and fails in
	 * onTextChanged without it */
	public void testSetTextReportsReplacement() throws Exception {
		final List<String> events = new ArrayList<>();
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				EditText edit = new EditText(getContext());
				edit.addTextChangedListener(new TextWatcher() {
					@Override
					public void beforeTextChanged(CharSequence s, int start, int count, int after) {
						events.add("before " + s + " " + start + " " + count + " " + after);
					}

					@Override
					public void onTextChanged(CharSequence s, int start, int before, int count) {
						events.add("on " + s + " " + start + " " + before + " " + count);
					}

					@Override
					public void afterTextChanged(Editable s) {
						events.add("after " + s);
					}
				});
				edit.setText("abc");
				edit.setText("xy");
				edit.setText("xy");
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		String[] expected = {
		    "before  0 0 3", "on abc 0 0 3", "after abc",
		    "before abc 0 3 2", "on xy 0 3 2", "after xy",
		    "before xy 0 2 2", "on xy 0 2 2", "after xy",
		};
		assertEquals(java.util.Arrays.asList(expected).toString(), events.toString());
	}
}
