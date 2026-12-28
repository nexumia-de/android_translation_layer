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
 */
public class WindowInspectorTest extends ActivityInstrumentationTestCase2<DrawActivity> {
	public WindowInspectorTest() {
		super(DrawActivity.class);
	}

	public void testActivityDecorView() throws Exception {
		final DrawActivity activity = getActivity();
		getInstrumentation().waitForIdleSync();
		final AtomicBoolean listed = new AtomicBoolean();
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
				listed.set(WindowInspector.getGlobalWindowViews().contains(activity.getWindow().getDecorView()));
			}
		});
		assertTrue("decor view of the shown activity", listed.get());
	}

	public void testAddedView() throws Exception {
		final DrawActivity activity = getActivity();
		getInstrumentation().waitForIdleSync();
		final AtomicBoolean added = new AtomicBoolean();
		final AtomicBoolean removed = new AtomicBoolean();
		getInstrumentation().runOnMainSync(new Runnable() {
			@Override
			public void run() {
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
		assertTrue("view from addView() is listed", added.get());
		assertTrue("view is gone after removeViewImmediate()", removed.get());
	}
}
