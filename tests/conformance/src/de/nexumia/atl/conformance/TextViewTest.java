package de.nexumia.atl.conformance;

import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** What a TextView reports before an app changes it. */
public class TextViewTest extends AndroidTestCase {
	/* React Native's ReactTextView applies a centred textAlign only when the gravity it
	 * reads differs from it */
	public void testDefaultGravity() throws Exception {
		final AtomicInteger gravity = new AtomicInteger(-1);
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				gravity.set(new TextView(getContext()).getGravity());
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		assertEquals(Gravity.TOP | Gravity.START, gravity.get());
	}

	private float[] onMainThread(final TextViewAction action) throws Exception {
		final AtomicReference<float[]> result = new AtomicReference<>();
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				result.set(action.run(new TextView(getContext())));
				done.countDown();
			}
		});
		assertTrue(done.await(10, TimeUnit.SECONDS));
		return result.get();
	}

	private interface TextViewAction {
		float[] run(TextView view);
	}

	/* setTextSize(float) takes scaled pixels, setTextSize(unit, size) the unit given; ATL took
	 * pixels for both, a third of the size at density 3 */
	public void testTextSizeUnits() throws Exception {
		float[] sizes = onMainThread(new TextViewAction() {
			@Override
			public float[] run(TextView view) {
				view.setTextSize(14f);
				float sp = view.getTextSize();
				view.setTextSize(TypedValue.COMPLEX_UNIT_PX, 30f);
				float px = view.getTextSize();
				view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10f);
				return new float[] {sp, px, view.getTextSize()};
			}
		});
		float scaledDensity = getContext().getResources().getDisplayMetrics().scaledDensity;
		float density = getContext().getResources().getDisplayMetrics().density;
		assertEquals(14f * scaledDensity, sizes[0], 0.01f);
		assertEquals(30f, sizes[1], 0.01f);
		assertEquals(10f * density, sizes[2], 0.01f);
	}

	/* setEms: exactly that many line heights wide, whatever the text (ING's code field) */
	public void testEmsGiveTheWidth() throws Exception {
		float[] r = onMainThread(new TextViewAction() {
			@Override
			public float[] run(TextView view) {
				int unbounded = android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED);
				view.setEms(3);
				view.measure(unbounded, unbounded);
				float empty = view.getMeasuredWidth();
				view.setText("a text that is much wider than three ems");
				view.measure(unbounded, unbounded);
				return new float[] {empty, view.getMeasuredWidth(), 3 * view.getLineHeight(), view.getMinEms(), view.getMaxEms()};
			}
		});
		assertEquals(r[2], r[0], 0.01f);
		assertEquals(r[2], r[1], 0.01f);
		assertEquals(3f, r[3], 0.01f);
		assertEquals(3f, r[4], 0.01f);
	}

	/* setFilters: setText runs the new text through the filters, each one called with an
	 * empty destination; a view's focus listener is kept */
	public void testSetTextGoesThroughFilters() throws Exception {
		float[] r = onMainThread(new TextViewAction() {
			@Override
			public float[] run(TextView unused) {
				android.widget.EditText edit = new android.widget.EditText(getContext());
				final int[] calls = {0, -1};
				android.text.InputFilter counting = new android.text.InputFilter() {
					@Override
					public CharSequence filter(CharSequence source, int start, int end, android.text.Spanned dest, int dstart, int dend) {
						calls[0]++;
						calls[1] = dest.length() + dstart + dend;
						return null;
					}
				};
				edit.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.AllCaps(), new android.text.InputFilter.LengthFilter(4), counting});
				edit.setText("abcdef");
				android.view.View.OnFocusChangeListener listener = new android.view.View.OnFocusChangeListener() {
					@Override
					public void onFocusChange(android.view.View v, boolean hasFocus) {}
				};
				edit.setOnFocusChangeListener(listener);
				return new float[] {"ABCD".equals(edit.getText().toString()) ? 1 : 0, edit.getFilters().length, calls[0], calls[1],
				                    edit.getOnFocusChangeListener() == listener ? 1 : 0};
			}
		});
		assertEquals(1f, r[0]);
		assertEquals(3f, r[1]);
		assertEquals(1f, r[2]);
		assertEquals(0f, r[3]);
		assertEquals(1f, r[4]);
	}

	/* InputFilter.AllCaps: null when nothing changes, else the upper case text */
	public void testAllCapsFilter() {
		android.text.InputFilter filter = new android.text.InputFilter.AllCaps();
		android.text.SpannableStringBuilder dest = new android.text.SpannableStringBuilder();
		assertNull(filter.filter("DE12 3", 0, 6, dest, 0, 0));
		assertEquals("DE", filter.filter("xdey", 1, 3, dest, 0, 0).toString());
	}

	/* ObjectAnimator.ofObject along a path: the property ends at the path's end, converted */
	public void testObjectAnimatorAlongPath() throws Exception {
		float[] r = onMainThread(new TextViewAction() {
			@Override
			public float[] run(TextView view) {
				final float[] got = new float[2];
				android.util.Property<TextView, Float> sum = new android.util.Property<TextView, Float>(Float.class, "sum") {
					@Override
					public Float get(TextView object) {
						return got[0];
					}

					@Override
					public void set(TextView object, Float value) {
						got[0] = value;
						got[1]++;
					}
				};
				android.graphics.Path path = new android.graphics.Path();
				path.moveTo(1, 2);
				path.lineTo(30, 40);
				android.animation.ObjectAnimator animator = android.animation.ObjectAnimator.ofObject(view, sum,
				    new android.animation.TypeConverter<android.graphics.PointF, Float>(android.graphics.PointF.class, Float.class) {
					    @Override
					    public Float convert(android.graphics.PointF value) {
						    return value.x + value.y;
					    }
				    }, path);
				animator.setDuration(0);
				animator.start();
				animator.end();
				return got;
			}
		});
		assertEquals(70f, r[0], 0.01f);
		assertTrue(r[1] > 0);
	}

	/* DownloadManager.Request: the setters ING's Wero pages call exist, and only HTTP(S) is taken.
	 * Nothing is enqueued: on Android that needs the INTERNET permission and a network. */
	public void testDownloadRequest() {
		android.app.DownloadManager.Request request = new android.app.DownloadManager.Request(android.net.Uri.parse("https://example.org/file.pdf"));
		assertSame(request, request.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "conformance.pdf"));
		assertSame(request, request.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED));
		assertNotNull(getContext().getSystemService("download"));
		try {
			new android.app.DownloadManager.Request(android.net.Uri.parse("file:///tmp/x"));
			fail("a file URI was accepted");
		} catch (IllegalArgumentException expected) {
		}
	}
}
