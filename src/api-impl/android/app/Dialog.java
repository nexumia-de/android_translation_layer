package android.app;

import android.R;
import android.atl.annotation.Export;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.TypedArray;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager.LayoutParams;

public class Dialog implements Window.Callback, KeyEvent.Callback, DialogInterface {
	protected long nativePtr;

	protected native long nativeInit(long decor_view);
	private native void nativeSetTitle(long ptr, String title);
	private native void nativeSetContentView(long ptr, long widget);
	private native void nativeShow(long ptr);
	private native void nativeClose(long ptr);
	private native boolean nativeIsShowing(long ptr);
	private native void nativeSetCanceledOnTouchOutside(long ptr, boolean cancel);
	private native void nativeSetCovered(long ptr, boolean covered);

	private Context context;
	private Window window;
	private OnDismissListener onDismissListener;
	private OnShowListener onShowListener;

	public Dialog(Context context, int themeResId) {
		// like Android: the given theme, or else the context theme's android:dialogTheme
		if (themeResId == 0) {
			TypedValue outValue = new TypedValue();
			context.getTheme().resolveAttribute(R.attr.dialogTheme, outValue, true);
			themeResId = outValue.resourceId;
		}
		this.context = themeResId != 0 ? new ContextThemeWrapper(context, themeResId) : context;
		context = this.context;
		window = new Window(context, this);
		// like Android: a dialog made with an activity context belongs to that activity
		Context base = context;
		while (base instanceof android.content.ContextWrapper && !(base instanceof Activity))
			base = ((android.content.ContextWrapper)base).getBaseContext();
		if (base instanceof Activity)
			ownerActivity = (Activity)base;
		nativePtr = nativeInit(window.getDecorView().widget);

		window.set_native_window(nativePtr);
		// like Android, dim what is behind the dialog as the theme says
		TypedArray a = context.obtainStyledAttributes(R.styleable.Window);
		window.setDimAmount(a.getFloat(R.styleable.Window_backgroundDimAmount, 0.6f));
		if (a.getBoolean(R.styleable.Window_backgroundDimEnabled, true))
			window.addFlags(LayoutParams.FLAG_DIM_BEHIND);
		// like Android's PhoneWindow: only a floating dialog wraps its content, others (DB Navigator's
		// full screen progress dialog) fill the window; without a dialog theme ATL keeps wrapping
		if (themeResId != 0 && !a.getBoolean(R.styleable.Window_windowIsFloating, false))
			window.setLayout(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
		a.recycle();
	}

	public Dialog(Context context) {
		this(context, 0);
	}

	public final boolean requestWindowFeature(int featureId) {
		return false;
	}

	public Context getContext() {
		return context;
	}

	public void setContentView(View view) {
		getWindow().setContentView(view);
	}

	public void setContentView(int layoutResId) {
		setContentView(LayoutInflater.from(context).inflate(layoutResId, null));
	}

	public void setContentView(View view, ViewGroup.LayoutParams lp) {
		view.setLayoutParams(lp);
		setContentView(view);
	}

	public void setTitle(CharSequence title) {
		nativeSetTitle(nativePtr, String.valueOf(title));
	}

	public void setTitle(int titleId) {
		nativeSetTitle(nativePtr, context.getString(titleId));
	}

	private Activity ownerActivity;

	public final void setOwnerActivity(Activity activity) {
		ownerActivity = activity;
	}

	public final Activity getOwnerActivity() {
		return ownerActivity;
	}

	protected void onStart() {}

	protected void onStop() {}

	private boolean cancelable = true;

	public void setCancelable(boolean cancelable) {
		this.cancelable = cancelable;
	}

	/* the back button while the dialog shows; ComponentDialog (Compose) overrides it */
	private android.window.WindowOnBackInvokedDispatcher onBackInvokedDispatcher;

	/* API 33; ATL sends a dialog's back press to onBackPressed() */
	public android.window.OnBackInvokedDispatcher getOnBackInvokedDispatcher() {
		if (onBackInvokedDispatcher == null)
			onBackInvokedDispatcher = new android.window.WindowOnBackInvokedDispatcher();
		return onBackInvokedDispatcher;
	}

	public void onBackPressed() {
		if (cancelable)
			cancel();
	}

	public void setOnCancelListener(OnCancelListener onCancelListener) {}

	public void setOnDismissListener(OnDismissListener onDismissListener) {
		this.onDismissListener = onDismissListener;
	}

	public View findViewById(int id) {
		return window.findViewById(id);
	}

	private boolean created;
	private boolean showing;

	/* windowMinWidthMajor/Minor may be a fraction or, as in Bumble's theme, a dimension (like
	 * Android's DecorView, which takes both) */
	private float minWidthFraction(TypedArray a, int index, int displayWidth) {
		android.util.TypedValue value = new android.util.TypedValue();
		if (!a.getValue(index, value))
			return 1;
		if (value.type == android.util.TypedValue.TYPE_FRACTION)
			return value.getFraction(1, 1);
		if (value.type == android.util.TypedValue.TYPE_DIMENSION && displayWidth > 0)
			return Math.min(1, value.getDimension(context.getResources().getDisplayMetrics()) / displayWidth);
		return 1;
	}

	public void show() {
		System.out.println("showing the Dialog " + this);
		Runnable action = new Runnable() {
			@Override
			public void run() {
				// like Android: showing a shown (or hidden) dialog only makes it visible again, onCreate runs once
				if (showing) {
					nativeShow(nativePtr);
					return;
				}
				if (!created) {
					created = true;
					onCreate(null);
				}
				onStart();
				// Read the size of the main window. Floating dialogs should be smaller as specified in the windowMinWidth* attributes.
				// Non-floating are typically constructed with MATCH_PARENT layout params and thus get the exact size of the main window.
				// Most non-floating dialogs are technically dialogs, but are expected to behave more like full size activities.
				Rect displayFrame = new Rect();
				getWindow().getDecorView().getWindowVisibleDisplayFrame(displayFrame);

				TypedArray a = context.obtainStyledAttributes(R.styleable.Window);
				if (a.hasValue(R.styleable.Window_windowCloseOnTouchOutside))
					setCanceledOnTouchOutside(a.getBoolean(R.styleable.Window_windowCloseOnTouchOutside, true));
				float windowWidthFraction = 1;
				if (a.getBoolean(R.styleable.Window_windowIsFloating, false)) {
					int index = displayFrame.width() > displayFrame.height() ? R.styleable.Window_windowMinWidthMajor : R.styleable.Window_windowMinWidthMinor;
					windowWidthFraction = minWidthFraction(a, index, displayFrame.width());
				}
				a.recycle();

				LayoutParams lp = getWindow().getAttributes();
				/* MATCH_PARENT is the full width also for a floating dialog, as on Android (Bumble's
				 * profile viewer); the windowMinWidth* share applies to WRAP_CONTENT */
				int widthMeasureSpec = View.MeasureSpec.makeMeasureSpec(lp.width >= 0 ? lp.width : lp.width == LayoutParams.MATCH_PARENT ? displayFrame.width() : (int)(displayFrame.width() * windowWidthFraction),
				                                                        lp.width == LayoutParams.WRAP_CONTENT ? View.MeasureSpec.AT_MOST : View.MeasureSpec.EXACTLY);

				int heightMeasureSpec = View.MeasureSpec.makeMeasureSpec(lp.height >= 0 ? lp.height : (int)(displayFrame.height()),
				                                                         lp.height == LayoutParams.WRAP_CONTENT ? View.MeasureSpec.AT_MOST : View.MeasureSpec.EXACTLY);

				getWindow().getDecorView().internalSetDefaultMeasureSpec(widthMeasureSpec, heightMeasureSpec);

				nativeShow(nativePtr);
				showing = true;
				if (ownerActivity != null) {
					if (!ownerActivity.atlDialogs.contains(Dialog.this))
						ownerActivity.atlDialogs.add(Dialog.this);
					atlSetCovered(ownerActivity.atlIsStopped());
				}
				/* GTK can allocate a new layer 0x0 in the frame it is added (FAIRTIQ's Compose hCaptcha
				 * dialog); measure it again once it is in place */
				final View decor = getWindow().getDecorView();
				new Handler(Looper.getMainLooper()).post(new Runnable() {
					@Override
					public void run() {
						decor.requestLayout();
					}
				});
				if (onShowListener != null)
					onShowListener.onShow(Dialog.this);
			}
		};
		if (Looper.myLooper() == Looper.getMainLooper()) {
			action.run();
		} else {
			new Handler(Looper.getMainLooper()).post(action);
		}
	}

	public boolean isShowing() {
		return covered ? showing : nativeIsShowing(nativePtr);
	}

	/* On Android a dialog is a window of its activity: an activity started later covers it, and
	 * it goes away with its activity. Here dialogs are layers above all activities, so the
	 * dialog of an activity that is not in front is hidden (Bumble's travel sheet stayed over
	 * the cards its button opens). */
	private boolean covered;

	void atlSetCovered(boolean covered) {
		if (this.covered == covered)
			return;
		this.covered = covered;
		nativeSetCovered(nativePtr, covered);
	}

	/* the owner was destroyed: Android removes the window ("leaked window") without telling
	 * the dialog's listeners */
	void atlOwnerDestroyed() {
		if (!showing)
			return;
		covered = false;
		nativeSetCovered(nativePtr, false);
		nativeClose(nativePtr);
		showing = false;
	}

	@Export
	public void dismiss() {
		System.out.println("dismissing the Dialog " + Dialog.this);
		// HACK: dismissing the Dialog takes some time in AOSP, as the request goes back and forth between the application
		// and the system server. We replicate this behavior by adding 10 ms delay.
		// This Hack is required for NewPipe RouterActivity which has a race condition. It subscribes an rxJava observable
		// and immediately calls Dialog.dismiss(). The OnDismissListener would unsubscribes the observable again.
		new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
			@Override
			public void run() {
				// like Android: dismissing a dialog that is not showing does nothing
				if (!showing)
					return;
				nativeClose(nativePtr);
				onStop();
				showing = false;
				if (ownerActivity != null)
					ownerActivity.atlDialogs.remove(Dialog.this);
				if (onDismissListener != null)
					onDismissListener.onDismiss(Dialog.this);
			}
		}, 10);
	}

	public Window getWindow() {
		return window;
	}

	public void setCanceledOnTouchOutside(boolean cancel) {
		nativeSetCanceledOnTouchOutside(nativePtr, cancel);
	}

	public class Builder {
		public Builder(Context context) {
			System.out.println("making a Dialog$Builder");
		}
	}

	public void onAttachedToWindow() {}

	public void onDetachedFromWindow() {}

	@Override
	public void onWindowAttributesChanged(android.view.WindowManager.LayoutParams params) {}

	public void onContentChanged() {
	}
	@Override
	public boolean onCreatePanelMenu(int featureId, Menu menu) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'onCreatePanelMenu'");
	}
	@Override
	public View onCreatePanelView(int featureId) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'onCreatePanelView'");
	}
	@Override
	public boolean onPreparePanel(int featureId, View view, Menu menu) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'onPreparePanel'");
	}
	@Override
	public boolean onMenuItemSelected(int featureId, MenuItem item) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'onMenuItemSelected'");
	}
	@Override
	public void onPanelClosed(int featureId, Menu menu) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'onPanelClosed'");
	}

	@Override
	public boolean onMenuOpened(int featureId, Menu menu) {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException("Unimplemented method 'onMenuOpened'");
	}

	public Bundle onSaveInstanceState() {
		return new Bundle();
	}

	public void onRestoreInstanceState(Bundle savedInstanceState) {}

	/* runs onCreate like show() does, without showing the dialog */
	public void create() {
		if (!created) {
			created = true;
			onCreate(null);
		}
	}

	protected void onCreate(Bundle savedInstanceState) {
		System.out.println("- onCreate - Dialog!");
	}

	public void hide() {
		System.out.println("hiding the Dialog " + this);
		nativeClose(nativePtr);
	}

	@Override
	public void cancel() {
		dismiss();
	}

	public void setOnShowListener(OnShowListener onShowListener) {
		this.onShowListener = onShowListener;
	}

	public void setCancelMessage(Message msg) {}

	public void setDismissMessage(Message msg) {}

	public boolean onTouchEvent(MotionEvent event) {
		return false;
	}

	private OnKeyListener onKeyListener;

	public void setOnKeyListener(OnKeyListener onKeyListener) {
		this.onKeyListener = onKeyListener;
	}

	/* KEYCODE_BACK from navigation.c while the dialog shows, like Android:
	 * the OnKeyListener first, then onKeyUp -> onBackPressed */
	public boolean dispatchPopulateAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) {
		return false;
	}

	public boolean dispatchKeyEvent(KeyEvent event) {
		if (onKeyListener != null && onKeyListener.onKey(this, event.getKeyCode(), event))
			return true;
		return event.dispatch(this, null, this);
	}

	public boolean onKeyDown(int keyCode, KeyEvent event) {
		return keyCode == KeyEvent.KEYCODE_BACK;
	}

	public boolean onKeyLongPress(int keyCode, KeyEvent event) {
		return false;
	}

	public boolean onKeyUp(int keyCode, KeyEvent event) {
		if (keyCode == KeyEvent.KEYCODE_BACK && !event.isCanceled()) {
			onBackPressed();
			return true;
		}
		return false;
	}

	public boolean onKeyMultiple(int keyCode, int repeatCount, KeyEvent event) {
		return false;
	}

	public View getCurrentFocus() {
		return null;
	}
}
