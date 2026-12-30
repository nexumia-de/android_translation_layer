package android.view;

import android.R;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.transition.Transition;
import android.widget.FrameLayout;
import android.widget.Toolbar;

public class Window {
	public static final int FEATURE_OPTIONS_PANEL = 0;
	public static final int FEATURE_NO_TITLE = 1;

	public ViewTreeObserver view_tree_observer = null;
	private WindowManager.LayoutParams params = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, 0, 0, 0);

	public static interface Callback {
		public void onContentChanged();

		public abstract boolean onCreatePanelMenu(int featureId, Menu menu);

		public View onCreatePanelView(int featureId);

		public boolean onPreparePanel(int featureId, View view, Menu menu);

		public boolean onMenuItemSelected(int featureId, MenuItem item);

		public void onPanelClosed(int featureId, Menu menu);

		public boolean onMenuOpened(int featureId, Menu menu);

		public void onWindowAttributesChanged(WindowManager.LayoutParams attrs);

		public boolean dispatchPopulateAccessibilityEvent(android.view.accessibility.AccessibilityEvent event);

		public default ActionMode onWindowStartingActionMode(ActionMode.Callback callback) {
			return null;
		}

		public default ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) {
			return null;
		}

		public default void onActionModeStarted(ActionMode mode) {}

		public default void onActionModeFinished(ActionMode mode) {}
	}

	public static interface OnFrameMetricsAvailableListener {}

	// frames are drawn by GTK and not measured, so there are no metrics to report
	public void addOnFrameMetricsAvailableListener(OnFrameMetricsAvailableListener listener, Handler handler) {}

	public void removeOnFrameMetricsAvailableListener(OnFrameMetricsAvailableListener listener) {}

	public long native_window;
	private ViewGroup decorView;

	/* every window of the process, for WindowInspector; a window is dropped when nothing else holds it */
	private static final java.util.List<java.lang.ref.WeakReference<Window>> atlWindows = new java.util.ArrayList<java.lang.ref.WeakReference<Window>>();

	/* adds the decor views of the windows that are shown, oldest window first */
	public static void atlAddShownDecorViews(java.util.List<View> views) {
		synchronized (atlWindows) {
			java.util.Iterator<java.lang.ref.WeakReference<Window>> it = atlWindows.iterator();
			while (it.hasNext()) {
				Window window = it.next().get();
				if (window == null)
					it.remove();
				else if (window.decorView.isAttachedToWindow())
					views.add(window.decorView);
			}
		}
	}

	private Window.Callback callback;
	private Context context;

	public Window(Context context, Window.Callback callback) {
		this.callback = callback;
		this.context = context;
		decorView = new FrameLayout(context);
		// DecorView grabs all touch events and propagates them in Java
		decorView.native_registerTouchEventPropagation(decorView.widget);
		decorView.setId(android.R.id.content);
		synchronized (atlWindows) {
			atlWindows.add(new java.lang.ref.WeakReference<Window>(this));
		}
	}

	public void set_native_window(long native_window) {
		this.native_window = native_window;
		set_jobject(native_window, this);
	}

	public void addFlags(int flags) {
		setFlags(flags, flags);
	}
	public void setFlags(int flags, int mask) {
		params.flags = (params.flags & ~mask) | (flags & mask);
		if ((mask & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0)
			update_dim();
		if ((mask & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0)
			decorView.setKeepScreenOn((params.flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0);
	}
	public void clearFlags(int flags) {
		setFlags(0, flags);
	}

	/* only dialogs dim what is behind them */
	private void update_dim() {
		boolean dim = (params.flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0;
		set_dim_amount(native_window, dim ? params.dimAmount : 0);
	}

	public final Callback getCallback() {
		return this.callback;
	}
	public void setCallback(Window.Callback callback) {
		this.callback = callback;
	}

	public void setContentView(View view) {
		if (decorView.getBackground() == null) {
			TypedArray ta = context.obtainStyledAttributes(new int[] {R.attr.windowBackground});
			if (ta.hasValue(0))
				setBackgroundDrawable(ta.getDrawable(0));
			ta.recycle();
		}
		decorView.removeAllViews();
		decorView.addView(view);
	}

	public void addContentView(View view, ViewGroup.LayoutParams params) {
		decorView.addView(view, params);
	}

	public View getDecorView() {
		return decorView;
	}

	public void takeInputQueue(InputQueue.Callback callback) {
		take_input_queue(native_window, callback, new InputQueue());
	}

	public boolean requestFeature(int featureId) {
		return false;
	}

	public View findViewById(int id) {
		if (id == com.android.internal.R.id.action_bar)
			return new Toolbar(context);
		return decorView.findViewById(id);
	}

	public View peekDecorView() {
		return decorView;
	}

	public View getCurrentFocus() {
		return decorView != null ? decorView.findFocus() : null;
	}

	public WindowManager.LayoutParams getAttributes() {
		return params;
	}

	public void setBackgroundDrawable(Drawable drawable) {
		// HACK: disable transparent background for WhatsApp dialogs
		// For some unknown reason, the language picker in WhatsApp doesn't render the BottomSheet background currently.
		if (!"com.whatsapp".equals(context.getPackageName()))
			remove_gtk_background(native_window);
		decorView.setBackgroundDrawable(drawable);
	}

	public void setAttributes(WindowManager.LayoutParams params) {
		if (params.screenBrightness != -1)
			set_screen_brightness(params.screenBrightness);
		this.params = params;
		setLayout(params.width, params.height);
		update_dim();
		decorView.setKeepScreenOn((params.flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0);
	}

	public void takeSurface(SurfaceHolder.Callback2 callback) {}

	/* Phosh draws the bars, so their colours are only kept for apps that read them back;
	 * until set they come from the theme, as on Android */
	private Integer statusBarColor;
	private Integer navigationBarColor;

	private int themeColor(int attr) {
		TypedArray ta = context.obtainStyledAttributes(new int[] {attr});
		int color = ta.getColor(0, 0xFF000000);
		ta.recycle();
		return color;
	}

	public void setStatusBarColor(int color) {
		statusBarColor = color;
	}

	public int getStatusBarColor() {
		if (statusBarColor == null)
			statusBarColor = themeColor(com.android.internal.R.attr.statusBarColor);
		return statusBarColor;
	}

	public void setNavigationBarColor(int color) {
		navigationBarColor = color;
	}

	public int getNavigationBarColor() {
		if (navigationBarColor == null)
			navigationBarColor = themeColor(com.android.internal.R.attr.navigationBarColor);
		return navigationBarColor;
	}

	/* ATL draws no navigation bar of its own, so there is no divider to colour */
	private int navigationBarDividerColor;

	public void setNavigationBarDividerColor(int color) {
		navigationBarDividerColor = color;
	}

	public int getNavigationBarDividerColor() {
		return navigationBarDividerColor;
	}

	public void setFormat(int format) {}

	public void setLayout(int width, int height) {
		params.width = width;
		params.height = height;
		set_layout(native_window, width, height);
	}

	public WindowManager getWindowManager() {
		return new WindowManagerImpl();
	}

	public void setSoftInputMode(int dummy) {}

	public void setBackgroundDrawableResource(int resId) {
		setBackgroundDrawable(context.getDrawable(resId));
	}


	public Context getContext() {
		return context;
	}

	/* views get keys through GTK directly, so nothing is left to dispatch here */
	public boolean superDispatchKeyEvent(KeyEvent event) {
		return false;
	}

	public boolean hasFeature(int featureId) {
		return false;
	}

	public void setTitle(CharSequence title) {
		set_title(native_window, title != null ? title.toString() : context.getPackageName());
	}

	public Transition getSharedElementEnterTransition() {
		return new Transition();
	}

	public void setSharedElementExitTransition(Transition transition) {}

	public void setSharedElementReenterTransition(Transition transition) {}

	public void setSharedElementReturnTransition(Transition transition) {}

	public Transition getSharedElementExitTransition() {
		return new Transition();
	}

	public Transition getSharedElementReenterTransition() {
		return new Transition();
	}

	public void setReturnTransition(Transition transition) {}

	public void setEnterTransition(Transition transition) {}

	public void setExitTransition(Transition transition) {}

	public Transition getExitTransition() {
		return null;
	}

	public void setGravity(int gravity) {
		set_gravity(native_window, gravity);
	}

	public void setDecorFitsSystemWindows(boolean fits) {}

	private InsetsController insetsController;

	/* one per window, so appearance set through it can be read back */
	public WindowInsetsController getInsetsController() {
		if (insetsController == null)
			insetsController = new InsetsController();
		return insetsController;
	}

	public void setStatusBarContrastEnforced(boolean enforced) {}

	public void setNavigationBarContrastEnforced(boolean enforced) {}

	public void setSharedElementEnterTransition(Transition transition) {}

	public Transition getEnterTransition() {
		return null;
	}

	public void setWindowAnimations(int resId) {}

	public void setDimAmount(float dimAmount) {
		params.dimAmount = dimAmount;
		update_dim();
	}

	private native void set_title(long native_window, String title);
	public native void take_input_queue(long native_window, InputQueue.Callback callback, InputQueue queue);
	public native void set_layout(long native_window, int width, int height);
	private static native void set_jobject(long ptr, Window obj);
	private native void remove_gtk_background(long native_window);
	private native void set_dim_amount(long native_window, float dim_amount);
	private native void set_gravity(long native_window, int gravity);
	private native void set_screen_brightness(float brightness);

	/* API 31: there are no overlay windows of other apps */
	public void setHideOverlayWindows(boolean hide) {}

	/* API 31: the windows of ATL have no blur behind them */
	public void setBackgroundBlurRadius(int blurRadius) {}

	public boolean isNavigationBarContrastEnforced() {
		return false;
	}

	public void setElevation(float elevation) {}
}
