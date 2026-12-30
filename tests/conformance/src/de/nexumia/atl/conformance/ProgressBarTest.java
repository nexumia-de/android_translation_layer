package de.nexumia.atl.conformance;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.ContextThemeWrapper;
import android.widget.ProgressBar;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Material's ProgressBar: indeterminate, with an animated spinner drawable. */
public class ProgressBarTest extends AndroidTestCase {
	public void testDefaultSpinner() throws Exception {
		final Throwable[] failure = new Throwable[1];
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					// android.R.style.Theme_Material (ATL's android.R does not name it)
					ProgressBar bar = new ProgressBar(new ContextThemeWrapper(getContext(), 0x01030224));
					assertTrue(bar.isIndeterminate());
					Drawable spinner = bar.getIndeterminateDrawable();
					assertNotNull(spinner);
					assertTrue(spinner.getClass().getName(), spinner instanceof Animatable);
					// 48dp with animations on, the static 24dp one with animations off
					assertTrue(spinner.getIntrinsicWidth() > 0);
					assertEquals(spinner.getIntrinsicWidth(), spinner.getIntrinsicHeight());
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

	static class OwnDrawable extends ColorDrawable {}

	/* as Material's BaseProgressIndicator: invalidate() casts the progress drawable, which its
	 * constructor sets only after setIndeterminateDrawable (CoMaps' download screen) */
	static class CastingBar extends ProgressBar {
		CastingBar(Context context) {
			super(context, null, 0);
			setIndeterminateDrawable(new ColorDrawable(Color.RED));
			setProgressDrawable(new OwnDrawable());
		}

		@Override
		public OwnDrawable getProgressDrawable() {
			return (OwnDrawable)super.getProgressDrawable();
		}

		@Override
		public void invalidate() {
			super.invalidate();
			getProgressDrawable();
		}
	}

	public void testSubclassInvalidateDuringConstruction() throws Exception {
		final Throwable[] failure = new Throwable[1];
		final CountDownLatch done = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					CastingBar bar = new CastingBar(new ContextThemeWrapper(getContext(), 0x01030224));
					assertNotNull(bar.getProgressDrawable());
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
}
