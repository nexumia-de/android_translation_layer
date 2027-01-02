package android.app;

import java.io.File;
import android.atl.ATLCaptioningSettings;
import android.atl.ATLDocumentsProvider;
import android.atl.ATLPaths;
import android.app.ActionBar;
import android.atl.ATLLoadedApp;
import android.atl.annotation.Export;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.PackageParser;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.Slog;
import android.view.ActionMode;
import android.view.ContextThemeWrapper;
import android.view.Display;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.WindowManagerImpl;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Activity extends ContextThemeWrapper implements Window.Callback, KeyEvent.Callback, LayoutInflater.Factory2 {
	private final static String TAG = "Activity";

	public static final int RESULT_CANCELED = 0;
	public static final int RESULT_OK = -1;
	public static final int RESULT_FIRST_USER = 1;

	Window window;
	int requested_orientation = -1 /*ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED*/; // dummy
	public Intent intent;
	private Activity resultActivity;
	private int resultRequestCode;
	private boolean paused = false;
	private CharSequence title = null;
	List<Fragment> fragments = new ArrayList<>();
	/* the state the activity's fragments are moved to (Fragment.STATE_*) */
	int fragmentState = Fragment.STATE_CREATED;
	boolean destroyed = false;
	private boolean finishing = false;
	private final ArrayList<Application.ActivityLifecycleCallbacks> activityLifecycleCallbacks = new ArrayList<>();

	public static Activity internalCreateActivity(String className, long native_window, Intent intent) throws ReflectiveOperationException {
		Activity activity = ATLLoadedApp.getPrimaryApplication().createActivity(className, intent);
		activity.window.set_native_window(native_window);
		return activity;
	}

	/**
	 * Helper function to be called from native code to construct main activity
	 *
	 * @param className  class name of activity or null
	 * @return  instance of main activity class
	 * @throws Exception
	 */
	@Export
	private static Activity createMainActivity(String className, long native_window, String uriString) throws ReflectiveOperationException {
		Uri uri = uriString != null ? Uri.parse(uriString) : null;
		int launchMode = ActivityInfo.LAUNCH_MULTIPLE;
		boolean fromLauncher = className == null && uri == null;
		if (className == null) {
			// the launcher activity, or for a URI the activity whose filter matches it best (scheme, host, path)
			int bestMatch = 0;
			for (PackageParser.Activity activity : ATLLoadedApp.getPrimaryApplication().pkg.activities) {
				if (!activity.info.enabled)
					continue;
				for (PackageParser.IntentInfo intent : activity.intents) {
					int match;
					if (uri == null)
						match = intent.hasCategory("android.intent.category.LAUNCHER") && intent.hasAction("android.intent.action.MAIN") ? 1 : 0;
					else if (intent.hasCategory("android.intent.category.DEFAULT"))
						match = Math.max(0, intent.match(intent.hasAction(Intent.ACTION_VIEW) ? Intent.ACTION_VIEW : null, null, uri.getScheme(), uri, null, TAG));
					else
						match = 0;
					if (match > bestMatch) {
						bestMatch = match;
						className = activity.info.targetActivity != null ? activity.info.targetActivity : activity.className;
						launchMode = activity.info.launchMode;
					}
				}
				if (uri == null && bestMatch > 0)
					break;
			}
		} else {
			className = className.replace('/', '.');
		}
		if (className == null) {
			if (uri != null)
				System.err.println("Failed to find Activity to launch URI: " + uri);
			else
				System.err.println("Failed to find main Activity");
			System.exit(1);
		}
		Intent intent = uri != null ? new Intent("android.intent.action.VIEW", uri) : new Intent();
		/* what a launcher sends; apps compare getIntent().getAction() without a null check */
		if (fromLauncher)
			intent.setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
		if (uri != null && launchMode != ActivityInfo.LAUNCH_MULTIPLE) {
			// like Android, a singleTop/singleTask activity that is already open gets the URI in onNewIntent
			// (a login page waiting for the browser's redirect); the caller then starts nothing
			intent.setComponent(new ComponentName(ATLLoadedApp.getPrimaryApplication().pkg.packageName, className));
			if (nativeResumeActivity(ATLLoadedApp.getPrimaryApplication().loadClass(className).asSubclass(Activity.class), intent)) {
				Slog.i(TAG, "createMainActivity: " + uri + " went to the open " + className);
				return null;
			}
		}
		Slog.i(TAG, "createMainActivity: " + className + (uri != null ? " for " + uri : ""));
		return internalCreateActivity(className, native_window, intent);
	}

	public Activity() {
		super(null);
	}

	public View root_view;

	public final Application getApplication() {
		return (Application)getApplicationContext();
	}

	public WindowManager getWindowManager() {
		return new WindowManagerImpl();
	}

	public String getCallingPackage() {
		return null; // [from api reference] Note: if the calling activity is not expecting a result (that is it did not use the startActivityForResult(Intent, int) form that includes a request code), then the calling package will be null.
	}

	public ComponentName getComponentName() {
		return intent.getComponent();
	}

	public Intent getIntent() {
		return intent;
	}

	public int getRequestedOrientation() {
		return requested_orientation;
	}

	public void setRequestedOrientation(int orientation) {
		requested_orientation = orientation;
		if (resumed)
			applyRequestedOrientation();
	}

	/* a phone does not turn the screen for an app here: for landscape, ATL turns the app's content
	 * in a portrait window (see atl_rotate_box.h) */
	private void applyRequestedOrientation() {
		switch (requested_orientation) {
			case 0 /*SCREEN_ORIENTATION_LANDSCAPE*/:
			case 6 /*SCREEN_ORIENTATION_SENSOR_LANDSCAPE*/:
			case 8 /*SCREEN_ORIENTATION_REVERSE_LANDSCAPE*/:
			case 11 /*SCREEN_ORIENTATION_USER_LANDSCAPE*/:
				nativeSetRotated(true);
				break;
			default:
				nativeSetRotated(false);
		}
	}

	public boolean isFinishing() {
		return finishing;
	}

	public final boolean requestWindowFeature(int featureId) {
		return false; // whatever feature it is, it's probably not supported
	}

	public final void setVolumeControlStream(int streamType) {}

	void moveFragmentsToState(int state) {
		fragmentState = state;
		for (Fragment fragment : new ArrayList<>(fragments)) {
			fragment.atlMoveToState(state);
		}
	}

	protected void onCreate(Bundle savedInstanceState) {
		Slog.i(TAG, "- onCreate - yay!");

		for (Fragment fragment : new ArrayList<>(fragments)) {
			fragment.atlMoveToState(Fragment.STATE_CREATED);
		}

		dispatchActivityLifecycleEvent(Application.ACTIVITY_CREATED, savedInstanceState);

		return;
	}

	@Export
	protected void onPostCreate(Bundle savedInstanceState) {
		Slog.i(TAG, "- onPostCreate - yay!");
		return;
	}

	protected void onStart() {
		Slog.i(TAG, "- onStart - yay!");
		window.setTitle(title);

		moveFragmentsToState(Fragment.STATE_STARTED);

		dispatchActivityLifecycleEvent(Application.ACTIVITY_STARTED, null);

		return;
	}

	protected void onRestart() {
		Slog.i(TAG, "- onRestart - yay!");

		return;
	}

	protected void onResume() {
		Slog.i(TAG, "- onResume - yay!");

		moveFragmentsToState(Fragment.STATE_RESUMED);

		dispatchActivityLifecycleEvent(Application.ACTIVITY_RESUMED, null);

		paused = false;
		return;
	}

	protected void onPostResume() {
		Slog.i(TAG, "- onPostResume - yay!");
		return;
	}

	protected void onPause() {
		Slog.i(TAG, "- onPause - yay!");

		moveFragmentsToState(Fragment.STATE_STARTED);

		dispatchActivityLifecycleEvent(Application.ACTIVITY_PAUSED, null);

		paused = true;
		return;
	}

	protected void onStop() {
		Slog.i(TAG, "- onStop - yay!");

		moveFragmentsToState(Fragment.STATE_ACTIVITY_CREATED);

		dispatchActivityLifecycleEvent(Application.ACTIVITY_STOPPED, null);

		return;
	}

	protected void onDestroy() {
		Slog.i(TAG, "- onDestroy - yay!");

		for (Fragment fragment : fragments) {
			fragment.onDestroy();
		}

		dispatchActivityLifecycleEvent(Application.ACTIVITY_DESTROYED, null);

		destroyed = true;
		return;
	}

	@Export
	public void onWindowFocusChanged(boolean hasFocus) {
		Slog.i(TAG, "- onWindowFocusChanged - yay! (hasFocus: " + hasFocus + ")");

		return;
	}

	/* ATL never recreates an activity, so there is no saved state to restore */
	protected void onRestoreInstanceState(Bundle savedInstanceState) {}

	public void onAttachedToWindow() {}

	public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) {
		return null;
	}

	public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) {
		return type == ActionMode.TYPE_PRIMARY ? onWindowStartingActionMode(callback) : null;
	}

	public void onActionModeStarted(ActionMode mode) {}

	public void onActionModeFinished(ActionMode mode) {}

	public void onDetachedFromWindow() {}

	@Deprecated
	public void onAttachFragment(Fragment fragment) {}

	/* touches go from GTK to the views directly; this is only reached when an app calls it */
	public boolean dispatchTouchEvent(MotionEvent ev) {
		View decor = getWindow().getDecorView();
		return decor != null && decor.dispatchTouchEvent(ev);
	}

	protected void onSaveInstanceState(Bundle outState) {
		dispatchActivityLifecycleEvent(Application.ACTIVITY_SAVE_INSTANCE_STATE, outState);
	}

	public void onConfigurationChanged(Configuration newConfig) {
	}

	/* called from native code when the window got a new size. Android recreates an activity for it
	 * unless the activity handles screen size changes itself; ATL does not recreate activities, so
	 * every activity and its views get onConfigurationChanged */
	void atlScreenSizeChanged() {
		Configuration config = new Configuration(getResources().getConfiguration());
		onConfigurationChanged(config);
		if (window != null && window.getDecorView() != null)
			window.getDecorView().dispatchConfigurationChanged(config);
	}

	public void onLowMemory() {
	}

	/* callbacks and hooks the system calls on Android; apps override them and call super */
	public void onTrimMemory(int level) {
	}

	protected void onUserLeaveHint() {
	}

	public boolean onTouchEvent(MotionEvent event) {
		return false;
	}

	public boolean dispatchKeyShortcutEvent(KeyEvent event) {
		return false;
	}

	public boolean dispatchTrackballEvent(MotionEvent event) {
		return false;
	}

	public void onMultiWindowModeChanged(boolean isInMultiWindowMode, Configuration newConfig) {
	}

	public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
	}

	protected void onTitleChanged(CharSequence title, int color) {
	}

	public void openOptionsMenu() {
	}

	public void onCreateContextMenu(android.view.ContextMenu menu, View v, android.view.ContextMenu.ContextMenuInfo menuInfo) {
	}

	public void dump(String prefix, java.io.FileDescriptor fd, java.io.PrintWriter writer, String[] args) {
	}

	/* --- */

	public void setContentView(int layoutResID) throws Exception {
		Slog.i(TAG, "- setContentView - yay!");

		root_view = getLayoutInflater().inflate(layoutResID, null, false);

		window.setContentView(root_view);
		onContentChanged();
	}

	public void setContentView(View view, ViewGroup.LayoutParams layoutParams) {
		setContentView(view);
	}

	public void setContentView(View view) {
		window.setContentView(view);
		onContentChanged();
	}

	public void addContentView(View view, ViewGroup.LayoutParams params) {
		window.addContentView(view, params);
		onContentChanged();
	}

	public <T extends android.view.View> T findViewById(int id) {
		View view = window.findViewById(id);

		return (T)view;
	}

	public void invalidateOptionsMenu() {
		Slog.i(TAG, "invalidateOptionsMenu() called, should we do something?");
	}

	public Window getWindow() {
		return this.window;
	}

	public Display getDisplay() {
		return new Display();
	}

	public final void runOnUiThread(Runnable action) {
		if (Looper.myLooper() == Looper.getMainLooper()) {
			action.run();
		} else {
			new Handler(Looper.getMainLooper()).post(action);
		}
	}

	protected void onActivityResult(int requestCode, int resultCode, Intent data) {}

	// the order must match GtkFileChooserAction enum
	private static final List<String> FILE_CHOOSER_ACTIONS = Arrays.asList(
	    "android.intent.action.OPEN_DOCUMENT",     // (0) GTK_FILE_CHOOSER_ACTION_OPEN
	    "android.intent.action.CREATE_DOCUMENT",   // (1) GTK_FILE_CHOOSER_ACTION_SAVE
	    "android.intent.action.OPEN_DOCUMENT_TREE" // (2) GTK_FILE_CHOOSER_ACTION_SELECT_FOLDER
	);

	/* callback from native code with the paths the user picked, null if the dialog was cancelled.
	 * The result looks like DocumentsUI's: content:// URIs of ATLDocumentsProvider, one in getData(),
	 * several in getClipData(), no action, RESULT_CANCELED with no Intent on cancel */
	@Export
	protected void fileChooserResultCallback(int requestCode, int action, String[] paths) {
		if (paths == null || paths.length == 0) {
			onActivityResult(requestCode, 0 /*RESULT_CANCELED*/, null);
			return;
		}
		Uri[] uris = new Uri[paths.length];
		String[] types = new String[paths.length];
		for (int i = 0; i < paths.length; i++) {
			File file = new File(paths[i]);
			if (action == 1 /*GTK_FILE_CHOOSER_ACTION_SAVE*/ && !file.exists()) {
				/* DocumentsUI creates the document before it returns it */
				try {
					file.createNewFile();
				} catch (IOException e) {
					Slog.w(TAG, "could not create " + file + ": " + e);
				}
			}
			uris[i] = action == 2 /*GTK_FILE_CHOOSER_ACTION_SELECT_FOLDER*/ ? ATLDocumentsProvider.treeUri(file) : ATLDocumentsProvider.documentUri(file);
			types[i] = getContentResolver().getType(uris[i]);
		}
		Intent result = new Intent();
		if (uris.length == 1) {
			result.setData(uris[0]);
		} else {
			ClipData clip = new ClipData(null, types, new ClipData.Item(uris[0]));
			for (int i = 1; i < uris.length; i++)
				clip.addItem(new ClipData.Item(uris[i]));
			result.setClipData(clip);
		}
		int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
		if (action != 0 || openDocumentRequests.remove(requestCode))
			flags |= Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION;
		if (action == 2)
			flags |= Intent.FLAG_GRANT_PREFIX_URI_PERMISSION;
		result.addFlags(flags);
		Slog.i(TAG, "file chooser result: " + Arrays.toString(uris));
		onActivityResult(requestCode, -1 /*RESULT_OK*/, result);
	}

	/* request codes of OPEN_DOCUMENT (persistable grants) as opposed to GET_CONTENT */
	private final java.util.HashSet<Integer> openDocumentRequests = new java.util.HashSet<>();

	/* the MIME types the dialog shows: EXTRA_MIME_TYPES, else the intent's type; null for all files */
	private static String[] fileChooserMimeTypes(Intent intent) {
		String[] types = intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES);
		if (types == null || types.length == 0)
			types = new String[] {intent.getType()};
		ArrayList<String> list = new ArrayList<>();
		for (String type : types) {
			if (type == null || type.isEmpty())
				continue;
			if ("*/*".equals(type) || "*".equals(type))
				return null;
			list.add(type);
		}
		return list.isEmpty() ? null : list.toArray(new String[0]);
	}

	private void startFileChooser(Intent intent, int action, int requestCode) {
		boolean multiple = action == 0 && intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false);
		/* the photo picker (API 33): photos and videos, several up to EXTRA_PICK_IMAGES_MAX */
		if (android.provider.MediaStore.ACTION_PICK_IMAGES.equals(intent.getAction())) {
			multiple = intent.getIntExtra(android.provider.MediaStore.EXTRA_PICK_IMAGES_MAX, 1) > 1;
			if (intent.getType() == null)
				intent = new Intent(intent).putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"image/*", "video/*"});
		}
		if (action == 0 && "android.intent.action.OPEN_DOCUMENT".equals(intent.getAction()))
			openDocumentRequests.add(requestCode);
		else
			openDocumentRequests.remove(requestCode);
		String[] mimeTypes = action == 2 ? null : fileChooserMimeTypes(intent);
		Slog.i(TAG, "file chooser: action " + action + ", types " + Arrays.toString(mimeTypes) + (multiple ? ", multiple" : ""));
		nativeFileChooser(action, mimeTypes, intent.getStringExtra(Intent.EXTRA_TITLE), multiple, requestCode);
	}

	public void startActivityForResult(final Intent intent, final int requestCode, final Bundle options) {
		/* Android creates activities on the main thread whatever thread starts them; androidx's
		 * ComponentActivity constructor throws off it (Post & DHL starts its login from a coroutine) */
		if (Looper.myLooper() != Looper.getMainLooper()) {
			new Handler(Looper.getMainLooper()).post(new Runnable() {
				@Override
				public void run() {
					startActivityForResult(intent, requestCode, options);
				}
			});
			return;
		}
		Slog.i(TAG, "startActivityForResult(" + intent + ", " + requestCode + "," + options + ") called");
		if (intent.getComponent() != null) {
			try {
				final Activity activity = internalCreateActivity(intent.getComponent().getClassName(), getWindow().native_window, intent);
				activity.resultRequestCode = requestCode;
				activity.resultActivity = this;
				Runnable start = new Runnable() {
					@Override
					public void run() {
						nativeStartActivity(activity);
					}
				};
				/* started from onCreate: this activity is not on the stack yet, and the new one
				 * belongs above it, as on Android (Gadgetbridge's pairing page opens the user
				 * settings from onCreate, which then ended up hidden below it) */
				if (creating)
					new Handler(Looper.getMainLooper()).post(start);
				else
					runOnUiThread(start);
			} catch (ReflectiveOperationException e) {
				onActivityResult(requestCode, 0 /*RESULT_CANCELED*/, new Intent());
			}
		} else if (FILE_CHOOSER_ACTIONS.contains(intent.getAction())) {
			startFileChooser(intent, FILE_CHOOSER_ACTIONS.indexOf(intent.getAction()), requestCode);
		} else if (Intent.ACTION_GET_CONTENT.equals(intent.getAction()) || android.provider.MediaStore.ACTION_PICK_IMAGES.equals(intent.getAction())) {
			startFileChooser(intent, 0 /*GTK_FILE_CHOOSER_ACTION_OPEN*/, requestCode);
		} else if ("android.intent.action.INSTALL_PACKAGE".equals(intent.getAction()) && ATLPaths.in_flatpak) {
			final File apk = new File(intent.getData().getPath());
			new Thread(new Runnable() {
				@Override
				public void run() {
					final boolean ok = PackageInstaller.installThroughService(apk);
					new Handler(Looper.getMainLooper()).post(new Runnable() {
						@Override
						public void run() {
							onActivityResult(requestCode, ok ? -1 /*RESULT_OK*/ : 0 /*RESULT_CANCELED*/, new Intent());
						}
					});
				}
			}).start();
		} else if ("android.intent.action.INSTALL_PACKAGE".equals(intent.getAction())) {
			try {
				Process p = new ProcessBuilder("/usr/bin/env", "android-translation-layer", "--install", intent.getData().getPath()).start();
				int exitValue = p.waitFor();
				if (exitValue == 0) {
					onActivityResult(requestCode, -1 /*RESULT_OK*/, new Intent());
				} else {
					onActivityResult(requestCode, 0 /*RESULT_CANCELED*/, new Intent());
				}
			} catch (IOException | InterruptedException e) {
				e.printStackTrace();
				onActivityResult(requestCode, 0 /*RESULT_CANCELED*/, new Intent());
			}
		} else if ((Intent.ACTION_DELETE.equals(intent.getAction()) || Intent.ACTION_UNINSTALL_PACKAGE.equals(intent.getAction()))
		           && intent.getData() != null && "package".equals(intent.getData().getScheme())) {
			confirmUninstall(intent.getData().getSchemeSpecificPart(), requestCode);
		} else if (ATLCaptioningSettings.ACTION.equals(intent.getAction())) {
			// the Settings app's screen on Android, here dialogs over the app
			ATLCaptioningSettings.show(this, new Runnable() {
				@Override
				public void run() {
					if (requestCode >= 0)
						onActivityResult(requestCode, RESULT_CANCELED, null);
				}
			});
		} else if (intent.getAction() != null && intent.getData() == null && findOwnActivity(intent.getAction()) != null) {
			// an action one of the app's own activities handles, e.g. DB Navigator's START_LOGIN
			startActivityForResult(new Intent(intent).setComponent(new ComponentName(getPackageName(), findOwnActivity(intent.getAction()))), requestCode, options);
		} else {
			Slog.i(TAG, "startActivityForResult: intent was not handled. Calling onActivityResult(RESULT_CANCELED).");
			onActivityResult(requestCode, 0 /*RESULT_CANCELED*/, new Intent());
		}
	}

	private static String findOwnActivity(String action) {
		for (PackageParser.Activity activity : ATLLoadedApp.getPrimaryApplication().pkg.activities) {
			for (PackageParser.IntentInfo intentInfo : activity.intents) {
				if (intentInfo.matchAction(action))
					return activity.className;
			}
		}
		return null;
	}
	private void confirmUninstall(final String packageName, final int requestCode) {
		if (ATLPaths.in_flatpak) {
			// the host asks, not a dialog the app could draw itself
			new Thread(new Runnable() {
				@Override
				public void run() {
					final boolean success = PackageInstaller.uninstallThroughService(packageName);
					new Handler(Looper.getMainLooper()).post(new Runnable() {
						@Override
						public void run() {
							onActivityResult(requestCode, success ? RESULT_OK : RESULT_FIRST_USER, new Intent());
						}
					});
				}
			}).start();
			return;
		}
		CharSequence label = packageName;
		try {
			PackageManager pm = getPackageManager();
			label = pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0));
		} catch (Exception e) {
			Slog.w(TAG, "confirmUninstall: no label for " + packageName);
		}
		new AlertDialog.Builder(this)
		    .setTitle("Uninstall " + label + "?")
		    .setMessage("The app and its data will be removed.")
		    .setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
			    @Override
			    public void onClick(DialogInterface dialog, int which) {
				    onActivityResult(requestCode, RESULT_FIRST_USER, new Intent());
			    }
		    })
		    .setPositiveButton("Uninstall", new DialogInterface.OnClickListener() {
			    @Override
			    public void onClick(DialogInterface dialog, int which) {
				    boolean success = PackageInstaller.uninstallPackage(packageName);
				    onActivityResult(requestCode, success ? RESULT_OK : RESULT_FIRST_USER, new Intent());
			    }
		    })
		    .setCancelable(false)
		    .show();
	}

	public void startActivityForResult(Intent intent, int requestCode) {
		startActivityForResult(intent, requestCode, null);
	}

	/* like Android, the result goes to the caller when this activity finishes, RESULT_CANCELED
	 * unless set; Gadgetbridge's pairing page waited forever for the user settings closed with back */
	private int resultCode = RESULT_CANCELED;
	private Intent resultData;
	private boolean resultSent;

	public void setResult(int resultCode, Intent data) {
		this.resultCode = resultCode;
		this.resultData = data;
	}

	private void sendResult() {
		if (resultActivity != null && !resultSent && resultRequestCode >= 0) {
			resultSent = true;
			resultActivity.onActivityResult(resultRequestCode, resultCode, resultData);
		}
	}

	public void setResult(int resultCode) {
		setResult(resultCode, null);
	}

	protected Dialog onCreateDialog(int id) {
		Slog.i(TAG, "Activity.onCreateDialog(" + id + ") called");
		return null;
	}

	protected void onPrepareDialog(int id, Dialog dialog) {
		Slog.i(TAG, "Activity.onPrepareDialog(" + id + ") called");
	}

	private Map<Integer, Dialog> dialogs = new HashMap<Integer, Dialog>();

	public final void showDialog(int id) {
		Slog.i(TAG, "Activity.showDialog(" + id + ") called");
		Dialog dialog = dialogs.get(id);
		if (dialog == null)
			dialogs.put(id, dialog = onCreateDialog(id));
		if (dialog == null) {
			Slog.w(TAG, "Dialog " + id + " was not created");
			return;
		}
		onPrepareDialog(id, dialog);
		dialog.show();
	}

	public boolean showDialog(int id, Bundle args) {
		return false;
	}

	public void removeDialog(int id) {
		Dialog dialog = dialogs.remove(id);
		if (dialog != null)
			dialog.dismiss();
	}

	public void finishAndRemoveTask() {
		finish();
	}

	public void onEnterAnimationComplete() {
	}

	public void finish() {
		finishing = true;
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				sendResult();
				if (window != null && window.native_window != 0) {
					nativeFinish(getWindow().native_window);
					window.native_window = 0;
				}
			}
		});
	}

	public Object getLastNonConfigurationInstance() {
		return null;
	}

	public FragmentManager getFragmentManager() {
		return new FragmentManager(this);
	}

	public LayoutInflater getLayoutInflater() {
		return (LayoutInflater)getSystemService("layout_inflater");
	}

	private boolean changingConfigurations;

	/* true while recreate() replaces the activity, as on Android: apps use it to tell this from
	 * the app going to the background */
	public boolean isChangingConfigurations() { return changingConfigurations; }

	@Override
	public void onWindowAttributesChanged(WindowManager.LayoutParams params) {}

	public boolean dispatchPopulateAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) {
		return false;
	}

	public void onContentChanged() {
		Slog.i(TAG, "- onContentChanged - yay!");
	}

	public boolean onCreateOptionsMenu(Menu menu) {
		return true;
	}

	@Override
	public boolean onCreatePanelMenu(int featureId, Menu menu) {
		if (featureId == Window.FEATURE_OPTIONS_PANEL) {
			// HACK: catch non critical error occuring in Open Sudoku app
			try {
				return onCreateOptionsMenu(menu);
			} catch (Exception e) {
				e.printStackTrace();
				return false;
			}
		}
		return false;
	}

	@Override
	public View onCreatePanelView(int featureId) {
		return null;
	}

	public MenuInflater getMenuInflater() {
		return new MenuInflater(this);
	}

	public boolean onPrepareOptionsMenu(Menu menu) {
		return true;
	}

	@Override
	public boolean onPreparePanel(int featureId, View view, Menu menu) {
		if (featureId == Window.FEATURE_OPTIONS_PANEL && menu != null) {
			return onPrepareOptionsMenu(menu);
		}
		return true;
	}

	@Override
	public boolean onMenuItemSelected(int featureId, MenuItem item) {
		if (featureId == Window.FEATURE_OPTIONS_PANEL) {
			return onOptionsItemSelected(item);
		}
		return false;
	}

	public boolean onOptionsItemSelected(MenuItem item) {
		return false;
	}

	public void onOptionsMenuClosed(Menu menu) {}

	@Override
	public void onPanelClosed(int featureId, Menu menu) {
		if (featureId == Window.FEATURE_OPTIONS_PANEL) {
			onOptionsMenuClosed(menu);
		}
	}

	public void setTitle(CharSequence title) {
		this.title = title;
	}

	public void setTitle(int titleId) {
		this.title = getText(titleId);
	}

	public CharSequence getTitle() {
		return title;
	}

	@Export
	public void onBackPressed() {
		System.out.println("onBackPressed() called");
		finish();
	}

	public void setIntent(Intent newIntent) {
		this.intent = newIntent;
	}

	public Intent getParentActivityIntent() {
		return null;
	}

	/* ATL runs every activity of an app in one task, so the parent is never in another task */
	public boolean shouldUpRecreateTask(Intent targetIntent) {
		return false;
	}

	/* TODO: finish every activity above the parent, not only this one */
	public boolean navigateUpTo(Intent upIntent) {
		finish();
		return true;
	}

	@Override
	public boolean onMenuOpened(int featureId, Menu menu) {
		Slog.i(TAG, "onMenuOpened(" + featureId + ", " + menu + ") called");
		return false;
	}

	public void recreate() {
		finishing = true;
		changingConfigurations = true;
		try {
			/* TODO: check if this is a toplevel activity */
			Activity activity = internalCreateActivity(this.getClass().getName(), getWindow().native_window, intent);
			new Handler().post(new Runnable() {
				@Override
				public void run() {
					nativeFinish(0);
					nativeStartActivity(activity);
				}
			});
		} catch (ReflectiveOperationException e) {
			Slog.i(TAG, "exception in Activity.recreate, this is kinda sus");
			e.printStackTrace();
		}
	}

	public String getLocalClassName() {
		final String pkg = getPackageName();
		final String cls = this.getClass().getName();
		int packageLen = pkg.length();
		if (!cls.startsWith(pkg) || cls.length() <= packageLen || cls.charAt(packageLen) != '.') {
			return cls;
		}
		return cls.substring(packageLen + 1);
	}

	public SharedPreferences getPreferences(int mode) {
		return getSharedPreferences(getLocalClassName(), mode);
	}

	@Export
	protected void onNewIntent(Intent intent) {}

	/** @hide like Android's dispatch of a new intent to a running activity (NFC foreground dispatch) */
	public void atlDeliverNewIntent(Intent intent) {
		onNewIntent(intent);
	}

	public final Activity getParent() {
		return null;
	}

	public boolean hasWindowFocus() {
		return true; // FIXME?
	}

	public boolean isDestroyed() {
		return destroyed;
	}

	public void finishAffinity() {
		finish();
	}

	/* API 34; ATL has no activity transitions, like overridePendingTransition */
	public void overrideActivityTransition(int overrideType, int enterAnim, int exitAnim) {}

	public void overrideActivityTransition(int overrideType, int enterAnim, int exitAnim, int backgroundColor) {}

	public void clearOverrideActivityTransition(int overrideType) {}

	/* there is only one task and its top activity is the resumed one; never called yet */
	public void onTopResumedActivityChanged(boolean isTopResumedActivity) {}

	public void overridePendingTransition(int enterAnim, int exitAnim) {}

	public native boolean isTaskRoot();

	public void postponeEnterTransition() {}

	public void startPostponedEnterTransition() {}

	public boolean isChild() {
		return false;
	}

	public void setTaskDescription(ActivityManager.TaskDescription description) {}

	private native void nativeFinish(long native_window);
	private static native void nativeSetRotated(boolean rotated);
	public static native void nativeStartActivity(Activity activity);
	public static native boolean nativeResumeActivity(Class<? extends Activity> activityClass, Intent intent);
	public static native void nativeOpenURI(String uri);
	public native void nativeFileChooser(int action, String[] mimeTypes, String initialName, boolean multiple, int requestCode);
	public void reportFullyDrawn() {}
	public void setVisible(boolean visible) {}
	public Uri getReferrer() { return null; }
	public void setDefaultKeyMode(int flag) {}
	public void registerForContextMenu(View view) {}
	public native boolean isInMultiWindowMode();

	// we never put an activity into picture-in-picture, so this is always false
	public boolean isInPictureInPictureMode() { return false; }

	public void registerActivityLifecycleCallbacks(Application.ActivityLifecycleCallbacks callback) {
		synchronized (activityLifecycleCallbacks) {
			activityLifecycleCallbacks.add(callback);
		}
	}

	public void unregisterActivityLifecycleCallbacks(Application.ActivityLifecycleCallbacks callback) {
		synchronized (activityLifecycleCallbacks) {
			activityLifecycleCallbacks.remove(callback);
		}
	}

	/* like Android: the application's callbacks, then the activity's own (androidx drives an
	 * activity's Lifecycle through them from API 29) */
	private void dispatchActivityLifecycleEvent(int event, Bundle bundle) {
		Application application = getApplication();
		if (application != null)
			application.dispatchActivityLifecycleEvent(this, event, bundle);
		Application.ActivityLifecycleCallbacks[] callbacks;
		synchronized (activityLifecycleCallbacks) {
			callbacks = activityLifecycleCallbacks.toArray(new Application.ActivityLifecycleCallbacks[0]);
		}
		for (Application.ActivityLifecycleCallbacks callback : callbacks)
			Application.callActivityLifecycleCallback(callback, event, this, bundle);
	}

	/* the lifecycle as ATL runs it, with the pre and post callbacks around the app's methods */
	/* true while onCreate runs */
	private boolean creating;
	/* between onPostResume and onPause */
	private boolean resumed;
	/* between onStop and onStart */
	private boolean stopped;
	/* counts performResume calls; the answer fields describe the last request answered with a resume */
	private int resumeCount;
	private int answerResumeCount = -1;
	private int answerRequestCode;
	private String[] answerPermissions;

	@Export
	final void performCreate(Bundle savedInstanceState) {
		dispatchActivityLifecycleEvent(Application.ACTIVITY_PRE_CREATED, savedInstanceState);
		creating = true;
		try {
			onCreate(savedInstanceState);
		} finally {
			creating = false;
		}
		/* Android's performCreate: fragments get onActivityCreated after the activity's onCreate */
		moveFragmentsToState(Fragment.STATE_ACTIVITY_CREATED);
		dispatchActivityLifecycleEvent(Application.ACTIVITY_POST_CREATED, savedInstanceState);
	}

	/* the dialogs this activity shows, see Dialog.atlSetCovered() */
	final java.util.ArrayList<Dialog> atlDialogs = new java.util.ArrayList<Dialog>();

	boolean atlIsStopped() {
		return stopped;
	}

	@Export
	final void performStart() {
		stopped = false;
		for (Dialog dialog : new java.util.ArrayList<Dialog>(atlDialogs))
			dialog.atlSetCovered(false);
		dispatchActivityLifecycleEvent(Application.ACTIVITY_PRE_STARTED, null);
		onStart();
		dispatchActivityLifecycleEvent(Application.ACTIVITY_POST_STARTED, null);
		if (atlDecorHidden) {
			atlDecorHidden = false;
			View decor = window != null ? window.getDecorView() : null;
			if (decor != null)
				decor.setVisibility(View.VISIBLE);
		}
	}

	/*
	 * As ActivityThread.updateVisibility(): a stopped activity's decor view is made invisible
	 * and visible again when it starts. Views stop their animations on it (onVisibilityChanged):
	 * Rive's TextureViews of Duolingo's home screen went on rendering behind a lesson, and so
	 * took time from the lesson's own animations on the main thread and Rive's render thread.
	 */
	private boolean atlDecorHidden;

	@Export
	final void performResume() {
		/* the orientation of the activity in front counts; only one that asked for one changes it */
		if (requested_orientation != -1 /*SCREEN_ORIENTATION_UNSPECIFIED*/ || Display.rotation != 0)
			applyRequestedOrientation();
		resumeCount++;
		dispatchActivityLifecycleEvent(Application.ACTIVITY_PRE_RESUMED, null);
		onResume();
	}

	@Export
	final void performPostResume() {
		resumed = true;
		onPostResume();
		dispatchActivityLifecycleEvent(Application.ACTIVITY_POST_RESUMED, null);
	}

	@Export
	final void performPause() {
		resumed = false;
		dispatchActivityLifecycleEvent(Application.ACTIVITY_PRE_PAUSED, null);
		onPause();
		dispatchActivityLifecycleEvent(Application.ACTIVITY_POST_PAUSED, null);
	}

	@Export
	final void performStop() {
		stopped = true;
		for (Dialog dialog : new java.util.ArrayList<Dialog>(atlDialogs))
			dialog.atlSetCovered(true);
		dispatchActivityLifecycleEvent(Application.ACTIVITY_PRE_STOPPED, null);
		onStop();
		dispatchActivityLifecycleEvent(Application.ACTIVITY_POST_STOPPED, null);
		View decor = window != null ? window.getDecorView() : null;
		if (decor != null && decor.getVisibility() == View.VISIBLE) {
			decor.setVisibility(View.INVISIBLE);
			atlDecorHidden = true;
		}
	}

	@Export
	final void performDestroy() {
		dispatchActivityLifecycleEvent(Application.ACTIVITY_PRE_DESTROYED, null);
		onDestroy();
		for (Dialog dialog : new java.util.ArrayList<Dialog>(atlDialogs))
			dialog.atlOwnerDestroyed();
		atlDialogs.clear();
		dispatchActivityLifecycleEvent(Application.ACTIVITY_POST_DESTROYED, null);
	}

	public void setDisablePreviewScreenshots(boolean disable) {}
	/* no lock screen integration */
	public void setShowWhenLocked(boolean showWhenLocked) {}

	public void setTurnScreenOn(boolean turnScreenOn) {}
	public final View requireViewById(int id) {
		View view = findViewById(id);
		if (view == null)
			throw new IllegalArgumentException("ID does not reference a View inside this View");
		return view;
	}

	public View onCreateView(View parent, String name, Context context, AttributeSet attrs) {
		return null;
	}

	public View onCreateView(String name, Context context, AttributeSet attrs) {
		return null;
	}

	public boolean onSearchRequested() {
		return false;
	}

	public View getCurrentFocus() {
		return null;
	}

	public void setProgressBarIndeterminateVisibility(boolean indeterminate) {}

	public int getChangingConfigurations() {
		return 0;
	}

	public int getTaskId() {
		/* we don't support multiple activity stacks, so this is probably fine? */
		return System.identityHashCode(this.getApplicationContext());
	}

	boolean moveTaskToBack(boolean nonroot) {
		return true;
	}

	void setFinishOnTouchOutside(boolean finish) {
	}

	public void closeOptionsMenu() {
	}

	public void finishActivity(int requestCode) {
		/* TODO: track started activities so we can finish the right one here */
		Slog.w(TAG, "finishActivity: stub");
	}

	public void finishAfterTransition() {
		finish();
	}

	/* Keys reach focused views through GTK first (WrapperWidget.c), so the
	 * window has nothing left to dispatch; what arrives here is unhandled.
	 * Navigation keys (KEYCODE_BACK) come from src/main-executable/navigation.c. */
	public boolean dispatchKeyEvent(KeyEvent event) {
		onUserInteraction();
		Window window = getWindow();
		if (window.superDispatchKeyEvent(event))
			return true;
		View decor = window.getDecorView();
		return event.dispatch(this, decor != null ? decor.getKeyDispatcherState() : null, this);
	}

	public void onUserInteraction() {}

	public boolean onKeyDown(int keyCode, KeyEvent event) {
		if (keyCode == KeyEvent.KEYCODE_BACK) {
			event.startTracking();
			return true;
		}
		return false;
	}

	public boolean onKeyLongPress(int keyCode, KeyEvent event) {
		return false;
	}

	private android.window.WindowOnBackInvokedDispatcher onBackInvokedDispatcher;

	private android.window.SplashScreen splashScreen;

	/* API 31; ATL shows no splash screen, so the exit animation listener is not called (as on
	 * Android when an activity starts without one) */
	public android.window.SplashScreen getSplashScreen() {
		if (splashScreen == null)
			splashScreen = new android.window.SplashScreen() {
				@Override
				public void setOnExitAnimationListener(android.window.SplashScreen.OnExitAnimationListener listener) {}

				@Override
				public void clearOnExitAnimationListener() {}

				@Override
				public void setSplashScreenTheme(int themeId) {}

				@Override
				public int getSplashScreenTheme() {
					return 0;
				}
			};
		return splashScreen;
	}

	/* API 33: ATL takes no screenshots for the task switcher */
	public void setRecentsScreenshotEnabled(boolean enabled) {}

	public android.window.OnBackInvokedDispatcher getOnBackInvokedDispatcher() {
		if (onBackInvokedDispatcher == null)
			onBackInvokedDispatcher = new android.window.WindowOnBackInvokedDispatcher();
		return onBackInvokedDispatcher;
	}

	/* KEYCODE_BACK: the app's OnBackInvokedCallback when it opted in (android:enableOnBackInvokedCallback), else onBackPressed() */
	private void dispatchBack() {
		android.window.OnBackInvokedCallback callback = null;
		if (onBackInvokedDispatcher != null && getApplicationInfo().isOnBackInvokedCallbackEnabled())
			callback = onBackInvokedDispatcher.getTopCallback();
		if (callback != null)
			callback.onBackInvoked();
		else
			onBackPressed();
	}

	public boolean onKeyUp(int keyCode, KeyEvent event) {
		if (keyCode == KeyEvent.KEYCODE_BACK && event.isTracking() && !event.isCanceled()) {
			dispatchBack();
			return true;
		}
		return false;
	}

	public boolean onKeyMultiple(int keyCode, int repeatCount, KeyEvent event) {
		return false;
	}

	public boolean onKeyShortcut(int keyCode, KeyEvent event) {
		return false;
	}

	/* permissions the host's installer service decides are asked there (in the app's own Flatpak);
	 * the rest are answered with the current state, like a user who denies what is not granted */
	public void requestPermissions(final String[] permissions, final int requestCode) {
		new Thread(new Runnable() {
			@Override
			public void run() {
				final int[] grantResults = new int[permissions.length];
				for (int i = 0; i < permissions.length; i++) {
					if (android.atl.ATLPermissions.deniedWithoutAsking(permissions[i], permissions))
						grantResults[i] = PackageManager.PERMISSION_DENIED;
					else if (android.atl.ATLPermissions.BACKGROUND_LOCATION.equals(permissions[i]) && android.atl.ATLPaths.in_flatpak)
						grantResults[i] = android.atl.ATLPermissions.backgroundLocationReported() ? PackageManager.PERMISSION_GRANTED : PackageManager.PERMISSION_DENIED;
					else if (android.hardware.camera2.AtlCameras.askable(permissions[i])) {
						android.hardware.camera2.AtlCameras.request();
						grantResults[i] = checkSelfPermission(permissions[i]);
					} else if (android.atl.ATLPermissions.decidedByService(permissions[i]))
						grantResults[i] = android.atl.ATLPermissions.request(permissions[i]) ? PackageManager.PERMISSION_GRANTED : PackageManager.PERMISSION_DENIED;
					else
						grantResults[i] = checkSelfPermission(permissions[i]);
				}
				Slog.i(TAG, "requestPermissions(" + Arrays.toString(permissions) + "): " + Arrays.toString(grantResults));
				new Handler(Looper.getMainLooper()).post(new Runnable() {
					@Override
					public void run() {
						deliverPermissionsResult(requestCode, permissions, grantResults);
					}
				});
			}
		}, "requestPermissions").start();
	}

	public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {}

	/*
	 * On Android the request opens the system's permission activity, so the
	 * app is paused and resumed around the answer. Some apps rely on that,
	 * e.g. CoMaps' splash screen only goes on in onResume.
	 */
	private void deliverPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
		/*
		 * An app that asks again from onResume after a denial would loop:
		 * the answer comes at once, so pause and resume it only once per
		 * request, not when the same request follows the resume we caused.
		 */
		boolean repeated = resumeCount == answerResumeCount && requestCode == answerRequestCode && Arrays.equals(permissions, answerPermissions);
		boolean wasResumed = resumed && !repeated;
		if (wasResumed)
			performPause();
		onRequestPermissionsResult(requestCode, permissions, grantResults);
		/* not when the answer started another activity or finished this one */
		if (wasResumed && !resumed && !stopped && !finishing && !destroyed) {
			performResume();
			performPostResume();
			answerResumeCount = resumeCount;
			answerRequestCode = requestCode;
			answerPermissions = permissions;
		}
	}

	public boolean shouldShowRequestPermissionRationale(String permission) {
		return true;
	}

	public ActionBar getActionBar() {
		return null;
	}

	@Override
	public void atl_attach_base_context(Context baseContext) {
		super.atl_attach_base_context(baseContext);
		this.window = new Window(this, this);
	}

	public void applyOverrideConfiguration(Configuration overrideConfiguration) {}

	public ComponentName getCallingActivity() {
		return resultActivity == null ? null : resultActivity.getComponentName();
	}

	public boolean onNavigateUp() {
		return false;
	}

	public void setExitSharedElementCallback(SharedElementCallback callback) {}

	public void setEnterSharedElementCallback(SharedElementCallback callback) {}
}
