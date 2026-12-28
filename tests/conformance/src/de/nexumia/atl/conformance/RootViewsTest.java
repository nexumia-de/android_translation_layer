package de.nexumia.atl.conformance;

import android.graphics.PixelFormat;
import android.test.ActivityInstrumentationTestCase2;
import android.view.View;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * WindowInspector.getGlobalWindowViews() (API 29) lists the root views of the process: the
 * decor view of a shown activity, and a view from WindowManager.addView() until it is
 * removed. Compose UI asks for the list, so a missing class ends the app.
 *
 * The name sorts before the WebView tests: on Android the main thread is never idle after
 * them, and getActivity() waits for an idle main thread.
 */
public class RootViewsTest extends ActivityInstrumentationTestCase2<DrawActivity> {
	public RootViewsTest() {
		super(DrawActivity.class);
	}

	/* ATL closes the app with its last activity, which would end the test run before its report */
	@Override
	protected void tearDown() throws Exception {
	}

	/* one test, so that one activity is started: see tearDown() */
	public void testRootViews() throws Exception {
		final DrawActivity activity = getActivity();
		getInstrumentation().waitForIdleSync();
		final AtomicBoolean decor = new AtomicBoolean();
		final AtomicBoolean added = new AtomicBoolean();
		final AtomicBoolean removed = new AtomicBoolean();
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				decor.set(WindowInspector.getGlobalWindowViews().contains(activity.getWindow().getDecorView()));
				View view = new View(activity);
				/* 1000 = TYPE_APPLICATION_PANEL, a sub-window of the activity's window */
				WindowManager.LayoutParams params = new WindowManager.LayoutParams(10, 10, 1000,
				                                                                   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
				activity.getWindowManager().addView(view, params);
				List<View> views = WindowInspector.getGlobalWindowViews();
				added.set(views.contains(view));
				activity.getWindowManager().removeViewImmediate(view);
				removed.set(!WindowInspector.getGlobalWindowViews().contains(view));
			}
		});
		assertTrue("decor view of the shown activity", decor.get());
		assertTrue("view from addView() is listed", added.get());
		assertTrue("view is gone after removeViewImmediate()", removed.get());
	}
}
