package android.view.inspector;

import android.view.View;
import android.view.Window;
import android.view.WindowManagerImpl;
import java.util.ArrayList;
import java.util.List;

public final class WindowInspector {
	private WindowInspector() {}

	/**
	 * The root views of everything the process shows: the decor views of the windows of
	 * activities and dialogs, and the views added with WindowManager.addView().
	 */
	public static List<View> getGlobalWindowViews() {
		List<View> views = new ArrayList<View>();
		Window.atlAddShownDecorViews(views);
		WindowManagerImpl.atlAddRootViews(views);
		return views;
	}
}
