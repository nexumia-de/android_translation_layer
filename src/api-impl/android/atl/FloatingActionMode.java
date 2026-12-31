package android.atl;

import android.app.Activity;
import android.atl.annotation.Export;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.Window;
import java.util.List;

/**
 * An action mode shown as a toolbar in a popover next to the view that started it: Android's
 * floating toolbar (text selection: Copy, Select all, …), and also used for primary action modes
 * that no window callback (such as AppCompat's) took over.
 *
 * The toolbar is a GtkPopover without autohide, so a touch elsewhere still reaches the app,
 * which ends the mode itself (as on Android). For a floating mode the popover points at the
 * content rect from ActionMode.Callback2.onGetContentRect, above it where there is room.
 */
public class FloatingActionMode extends ActionMode implements ActionMenu.OnChangedListener {
	private static final int DEFAULT_HIDE_MILLIS = 2000; // ViewConfiguration.getDefaultActionModeHideDuration

	private final View view;
	private final Callback callback;
	private final Window.Callback windowCallback;
	private final ActionMenu menu;
	private final Handler handler = new Handler(Looper.getMainLooper());
	private final Rect contentRect = new Rect();
	private CharSequence title;
	private CharSequence subtitle;
	private View customView;
	private long popover;
	private boolean finished;
	private boolean hidden;
	private boolean rebuildPosted;
	private boolean overflowOpen;

	private final Runnable rebuild = new Runnable() {
		@Override
		public void run() {
			rebuildPosted = false;
			show();
		}
	};

	private final Runnable unhide = new Runnable() {
		@Override
		public void run() {
			hidden = false;
			show();
		}
	};

	private FloatingActionMode(View view, Callback callback, int type, Window.Callback windowCallback) {
		this.view = view;
		this.callback = callback;
		this.windowCallback = windowCallback;
		this.menu = new ActionMenu(view.getContext());
		setType(type);
	}

	private static Activity activityOf(Context context) {
		while (context instanceof ContextWrapper) {
			if (context instanceof Activity)
				return (Activity)context;
			context = ((ContextWrapper)context).getBaseContext();
		}
		return null;
	}

	/**
	 * Starts an action mode for a view at the top of its hierarchy, as Android's window does: the
	 * window callback may start its own mode first (AppCompat does for primary modes).
	 */
	public static ActionMode startFromRoot(View originalView, Callback callback, int type) {
		if (!originalView.isAttachedToWindow())
			return null;
		Activity activity = activityOf(originalView.getContext());
		Window.Callback windowCallback = null;
		if (activity != null && activity.getWindow() != null)
			windowCallback = activity.getWindow().getCallback();
		if (windowCallback != null) {
			ActionMode mode;
			try {
				mode = windowCallback.onWindowStartingActionMode(callback, type);
			} catch (AbstractMethodError e) {
				mode = type == TYPE_PRIMARY ? windowCallback.onWindowStartingActionMode(callback) : null;
			}
			if (mode != null)
				return mode;
		}
		FloatingActionMode mode = new FloatingActionMode(originalView, callback, type, windowCallback);
		if (!mode.start())
			return null;
		if (windowCallback != null)
			windowCallback.onActionModeStarted(mode);
		return mode;
	}

	private boolean start() {
		if (!callback.onCreateActionMode(this, menu))
			return false;
		callback.onPrepareActionMode(this, menu);
		menu.setOnChangedListener(this);
		popover = native_create(view.widget);
		show();
		return true;
	}

	/* builds the toolbar from the menu as it is now and puts it at the content */
	private void show() {
		if (finished || popover == 0)
			return;
		handler.removeCallbacks(rebuild);
		rebuildPosted = false;
		List<MenuItem> items = menu.getVisibleItems();
		if (hidden || !view.isAttachedToWindow() || (items.isEmpty() && title == null)) {
			native_hide(popover);
			return;
		}
		int n = items.size();
		String[] titles = new String[n];
		boolean[] enabled = new boolean[n];
		for (int i = 0; i < n; i++) {
			MenuItem item = items.get(i);
			CharSequence t = item.getTitle();
			titles[i] = t != null ? t.toString() : "";
			enabled[i] = item.isEnabled();
		}
		Rect rect = new Rect();
		if (getType() == TYPE_FLOATING && callback instanceof Callback2)
			((Callback2)callback).onGetContentRect(this, view, rect);
		else
			rect.set(0, 0, view.getWidth(), view.getHeight());
		// only the visible part of the content: a toolbar pointing outside the view would be lost
		if (!rect.intersect(0, 0, view.getWidth(), view.getHeight())) {
			native_hide(popover);
			return;
		}
		contentRect.set(rect);
		native_show(popover, title != null ? title.toString() : null, titles, enabled,
		            rect.left, rect.top, rect.width(), rect.height(), getType() == TYPE_FLOATING, overflowOpen);
	}

	private void postRebuild() {
		if (!rebuildPosted && !finished) {
			rebuildPosted = true;
			handler.post(rebuild);
		}
	}

	@Override
	public void onMenuChanged(ActionMenu menu) {
		postRebuild();
	}

	// callback from native code: the index-th visible item was clicked
	@Export
	void itemClicked(int index) {
		if (finished)
			return;
		List<MenuItem> items = menu.getVisibleItems();
		if (index < 0 || index >= items.size())
			return;
		MenuItem item = items.get(index);
		if (item instanceof ActionMenu.Item && ((ActionMenu.Item)item).invoke())
			return;
		callback.onActionItemClicked(this, item);
	}

	// callback from native code: the overflow button opens or closes the list of the other items
	@Export
	void overflowClicked() {
		overflowOpen = !overflowOpen;
		show();
	}

	@Override
	public void setTitle(CharSequence title) {
		this.title = title;
		postRebuild();
	}

	@Override
	public void setTitle(int resId) {
		setTitle(resId != 0 ? view.getContext().getText(resId) : null);
	}

	@Override
	public void setSubtitle(CharSequence subtitle) {
		this.subtitle = subtitle;
	}

	@Override
	public void setSubtitle(int resId) {
		setSubtitle(resId != 0 ? view.getContext().getText(resId) : null);
	}

	@Override
	public void setCustomView(View view) {
		customView = view;
	}

	@Override
	public void invalidate() {
		if (finished)
			return;
		callback.onPrepareActionMode(this, menu);
		show();
	}

	@Override
	public void invalidateContentRect() {
		postRebuild();
	}

	@Override
	public void hide(long duration) {
		if (finished)
			return;
		if (duration == DEFAULT_HIDE_DURATION)
			duration = DEFAULT_HIDE_MILLIS;
		duration = Math.min(duration, 3000);
		handler.removeCallbacks(unhide);
		hidden = duration > 0;
		show();
		if (hidden)
			handler.postDelayed(unhide, duration);
	}

	@Override
	public void onWindowFocusChanged(boolean hasWindowFocus) {}

	@Override
	public void finish() {
		if (finished)
			return;
		finished = true;
		handler.removeCallbacks(rebuild);
		handler.removeCallbacks(unhide);
		menu.setOnChangedListener(null);
		if (popover != 0) {
			native_destroy(popover);
			popover = 0;
		}
		callback.onDestroyActionMode(this);
		if (windowCallback != null)
			windowCallback.onActionModeFinished(this);
	}

	@Override
	public Menu getMenu() {
		return menu;
	}

	@Override
	public CharSequence getTitle() {
		return title;
	}

	@Override
	public CharSequence getSubtitle() {
		return subtitle;
	}

	@Override
	public View getCustomView() {
		return customView;
	}

	@Override
	public MenuInflater getMenuInflater() {
		return new MenuInflater(view.getContext());
	}

	private native long native_create(long view);
	private native void native_show(long popover, String title, String[] items, boolean[] enabled, int x, int y, int width, int height, boolean floating, boolean overflowOpen);
	private native void native_hide(long popover);
	private native void native_destroy(long popover);
}
