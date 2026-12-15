package android.content;

import android.R;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.Application;
import android.app.ContextImpl;
import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.app.Service;
import android.app.SharedPreferencesImpl;
import android.app.StatusBarManager;
import android.app.UiModeManager;
import android.app.job.JobScheduler;
import android.atl.ATLLoadedApp;
import android.atl.annotation.Export;
import android.bluetooth.BluetoothManager;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageParser;
import android.content.pm.ShortcutManager;
import android.content.res.AssetManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.content.res.XmlResourceParser;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.drawable.Drawable;
import android.hardware.SensorManager;
import android.hardware.display.ColorDisplayManager;
import android.hardware.display.DisplayManager;
import android.hardware.input.InputManager;
import android.hardware.usb.UsbManager;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.MediaRouter;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.LocaleList;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.os.RemoteException;
import android.os.UserManager;
import android.os.Vibrator;
import android.telephony.TelephonyManager;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.Slog;
import android.view.Display;
import android.view.LayoutInflater;
import android.view.WindowManagerImpl;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.CaptioningManager;
import android.view.inputmethod.InputMethodManager;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.security.Provider;
import java.security.Security;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

public abstract class Context {
	private final static String TAG = "Context";

	public static final int MODE_PRIVATE = 0;
	public static final int MODE_APPEND = 0x8000;
	public static final String ACCOUNT_SERVICE = "account";
	public static final String ACTIVITY_SERVICE = "activity";
	public static final String AUDIO_SERVICE = "audio";
	public static final String CLIPBOARD_SERVICE = "clipboard";
	public static final String DISPLAY_SERVICE = "display";
	public static final String INPUT_METHOD_SERVICE = "input_method";
	public static final String INPUT_SERVICE = "input";
	public static final String LOCATION_SERVICE = "location";
	public static final String MEDIA_ROUTER_SERVICE = "media_router";
	public static final String POWER_SERVICE = "power";
	public static final String PERFORMANCE_HINT_SERVICE = "performance_hint";
	public static final String VIBRATOR_SERVICE = "vibrator";
	public static final String VIBRATOR_MANAGER_SERVICE = "vibrator_manager";
	public static final String WINDOW_SERVICE = "window";
	/* service names as in Android; apps also read them through JNI (Adjust's signer) */
	public static final String ACCESSIBILITY_SERVICE = "accessibility";
	public static final String ALARM_SERVICE = "alarm";
	public static final String APP_OPS_SERVICE = "appops";
	public static final String BATTERY_SERVICE = "batterymanager";
	public static final String BIOMETRIC_SERVICE = "biometric";
	public static final String BLUETOOTH_SERVICE = "bluetooth";
	public static final String CAMERA_SERVICE = "camera";
	public static final String CAPTIONING_SERVICE = "captioning";
	public static final String COMPANION_DEVICE_SERVICE = "companiondevice";
	public static final String CONNECTIVITY_SERVICE = "connectivity";
	public static final String DOWNLOAD_SERVICE = "download";
	public static final String FINGERPRINT_SERVICE = "fingerprint";
	public static final String JOB_SCHEDULER_SERVICE = "jobscheduler";
	public static final String KEYGUARD_SERVICE = "keyguard";
	public static final String LAYOUT_INFLATER_SERVICE = "layout_inflater";
	public static final String MIDI_SERVICE = "midi";
	public static final String NOTIFICATION_SERVICE = "notification";
	public static final String RESTRICTIONS_SERVICE = "restrictions";
	public static final String SEARCH_SERVICE = "search";
	public static final String SENSOR_SERVICE = "sensor";
	public static final String STORAGE_SERVICE = "storage";
	public static final String STORAGE_STATS_SERVICE = "storagestats";
	public static final String TELECOM_SERVICE = "telecom";
	public static final String TELEPHONY_SERVICE = "phone";
	public static final String TELEPHONY_SUBSCRIPTION_SERVICE = "telephony_subscription_service";
	public static final String TEXT_SERVICES_MANAGER_SERVICE = "textservices";
	public static final String UI_MODE_SERVICE = "uimode";
	public static final String USAGE_STATS_SERVICE = "usagestats";
	public static final String USB_SERVICE = "usb";
	public static final String USER_SERVICE = "user";
	public static final String WIFI_SERVICE = "wifi";

	public static Vibrator vibrator;

	public static PackageManager package_manager;
	public static Configuration sys_config;

	// TODO: Migrate to ATLLoadedApp, cannot remove yet due to being called by native
	// The current replacement is ATLLoadedApp.getPrimaryApplication().getApplication()
	@Deprecated
	private static Application this_application;

	File data_dir = null;
	File prefs_dir = null;
	File files_dir = null;
	File obb_dir = null;
	File cache_dir = null;
	File nobackup_dir = null;

	private static Map<IntentFilter, BroadcastReceiver> receiverMap = new ConcurrentHashMap<>();

	static {
		sys_config = new Configuration();
		native_updateConfig(sys_config);
		/* the host's languages (main.c passes them as atl.locales, the first also as
		 * user.locale): the whole list for LocaleList, unless -X -Duser.locale chose another */
		String locales = System.getProperty("atl.locales");
		if (locales != null && locales.indexOf(',') >= 0) {
			LocaleList list = LocaleList.forLanguageTags(locales);
			if (!list.isEmpty() && list.get(0).equals(Locale.getDefault()))
				LocaleList.setDefault(list);
		}
		sys_config.setLocales(LocaleList.getDefault());
		ATLLoadedApp primary_application = ATLLoadedApp.getPrimaryApplication();

		ApplicationInfo application_info = primary_application.pkg.applicationInfo;
		application_info.dataDir = Environment.getExternalStorageDirectory().getAbsolutePath();
		application_info.deviceProtectedDataDir = application_info.dataDir;
		application_info.nativeLibraryDir = (new File(Environment.getExternalStorageDirectory(), "lib")).getAbsolutePath();
		package_manager = new PackageManager();

		Security.insertProviderAt(android.security.keystore.AndroidKeyStoreProvider.create(), 1);
		// keystore RSA keys are software keys: Android's keystore provider for RSA
		Security.addProvider(android.security.keystore.AndroidKeyStoreProvider.createBCWorkaround());
		if (Security.getProvider("AndroidOpenSSL") == null)
			Security.addProvider(new android.security.keystore.AndroidOpenSSLProvider());

		boolean unifiedpush = false;
		for (PackageParser.Activity receiver : primary_application.pkg.receivers) {
			if (receiver.intents == null)
				continue;
			for (PackageParser.ActivityIntentInfo intent : receiver.intents) {
				if (intent.matchAction("org.unifiedpush.android.connector.MESSAGE"))
					unifiedpush = true;
			}
		}
		// also answers calls that came in before, e.g. the one that D-Bus-activated the app
		nativeExportUnifiedPush(application_info.packageName, unifiedpush);
	}

	protected static native void native_updateConfig(Configuration config);

	/* called from native code when the window got a new size, after Display and sys_config */
	private static void atlScreenSizeChanged() {
		Resources.atlScreenSizeChanged();
		Application application = ATLLoadedApp.getPrimaryApplication().getApplication();
		if (application != null)
			application.onConfigurationChanged(new Configuration(sys_config));
	}
	protected static native void nativeOpenFile(int fd);
	protected static native void nativeLaunchDesktopApp(String desktopId, String action);
	protected static native void nativeShareCopy(String text, int fd);
	protected static native void nativeShareEmail(String text, int fd);
	protected static native void nativeShareOpenWith(int fd);
	private static native void nativeExportUnifiedPush(String packageName, boolean wanted);
	protected static native boolean nativeHasDBusName(String name);
	private static native String nativeUnifiedPushDistributor();
	private static native String nativeRegisterUnifiedPush(String token, String application, String description);
	private static native void nativeUnregisterUnifiedPush(String token);

	/** Package name under which apps see the host's D-Bus UnifiedPush distributor. */
	public static final String UNIFIEDPUSH_DBUS_DISTRIBUTOR = "org.unifiedpush.distributor.dbus";

	/** Whether a UnifiedPush distributor runs on the session bus or can be started by it. */
	public static boolean hasUnifiedPushDistributor() {
		return nativeUnifiedPushDistributor() != null;
	}

	/* Maps the Android UnifiedPush distributor broadcasts to the D-Bus distributor.
	 * Returns true if the intent was for it. */
	private boolean sendUnifiedPushBroadcast(Intent intent) {
		String action = intent.getAction();
		if (action == null || !action.startsWith("org.unifiedpush.android.distributor."))
			return false;
		String pkg = intent.getPackage();
		if (pkg != null && !UNIFIEDPUSH_DBUS_DISTRIBUTOR.equals(pkg))
			return false; // e.g. a distributor embedded in the app itself
		String token = intent.getStringExtra("token");
		switch (action) {
			case "org.unifiedpush.android.distributor.REGISTER":
				String reason = nativeRegisterUnifiedPush(token, getPackageName(), intent.getStringExtra("message"));
				if (reason != null) {
					Intent failed = new Intent("org.unifiedpush.android.connector.REGISTRATION_FAILED");
					failed.setPackage(getPackageName());
					failed.putExtra("token", token);
					failed.putExtra("reason", reason);
					sendBroadcast(failed);
				}
				break;
			case "org.unifiedpush.android.distributor.UNREGISTER":
				nativeUnregisterUnifiedPush(token);
				break;
			default: // MESSAGE_ACK: D-Bus messages are acknowledged by the method return
				break;
		}
		return true;
	}
	protected static native void nativeStartExternalService(Intent service);

	@Export
	static Application createApplication(long native_window) throws Exception {
		setDefaultUserAgent();
		DBG_start();
		/* Android preloads Uri in the zygote. When two threads of the app are the first to
		 * use Uri and its inner class Builder at the same time, the static initializers of
		 * Uri and of its subclass HierarchicalUri wait for each other forever */
		android.net.Uri.EMPTY.getClass();
		ATLLoadedApp loaded_app = ATLLoadedApp.getPrimaryApplication();
		/* apps made for Android before 6 never ask: one review before their code runs */
		android.atl.ATLPermissions.legacyReviewIfNeeded(loaded_app.effective_sdk_compat);
		Application application = loaded_app.getApplication();
		application.native_window = native_window;
		this_application = application;
		return application;
	}

	/* DEBUG ONLY, never merged: view tree dump on request */
	static boolean DBG_registered = false;
	static android.app.Activity DBG_activity;
	static void DBG_dump(android.view.View v, String indent) {
		String id = "";
		try { if (v.getId() > 0) id = " #" + v.getResources().getResourceEntryName(v.getId()); } catch (Exception e) { id = " #0x" + Integer.toHexString(v.getId()); }
		int[] loc = new int[2];
		v.getLocationInWindow(loc);
		android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
		String lps = lp == null ? "null" : lp.getClass().getName() + "(" + lp.width + "," + lp.height + ")";
		if (lp instanceof android.view.ViewGroup.MarginLayoutParams) { android.view.ViewGroup.MarginLayoutParams m = (android.view.ViewGroup.MarginLayoutParams)lp; lps += " mg=" + m.leftMargin + "," + m.topMargin + "," + m.rightMargin + "," + m.bottomMargin; }
		if (lp instanceof android.widget.FrameLayout.LayoutParams) lps += " g=0x" + Integer.toHexString(((android.widget.FrameLayout.LayoutParams)lp).gravity);
		String extra = "";
		String cn = v.getClass().getName();
		if (!cn.startsWith("android.") && !cn.startsWith("androidx.")) { Class<?> c = v.getClass().getSuperclass(); extra += " <"; for (int k = 0; c != null && k < 6; k++, c = c.getSuperclass()) { extra += c.getName() + "<"; if (c.getName().startsWith("android.")) break; } }
		if (v instanceof android.view.TextureView) extra += " TV avail=" + ((android.view.TextureView)v).isAvailable() + " opaque=" + v.isOpaque();
		if (v instanceof android.widget.TextView) extra += " text=\"" + ((android.widget.TextView)v).getText() + "\"";
		if (v instanceof android.widget.ImageView) { android.graphics.drawable.Drawable d = ((android.widget.ImageView)v).getDrawable(); extra += " d=" + (d == null ? "null" : d.getClass().getName() + d.getBounds() + " i=" + d.getIntrinsicWidth() + "x" + d.getIntrinsicHeight()) + " st=" + ((android.widget.ImageView)v).getScaleType(); }
		System.err.println("DBGVIEW " + indent + v.getClass().getName() + id + " vis=" + v.getVisibility() + " a=" + v.getAlpha() + " t=" + v.getTranslationX() + "," + v.getTranslationY() + " s=" + v.getScaleX() + "," + v.getScaleY() + " m=" + v.getMeasuredWidth() + "x" + v.getMeasuredHeight() + " ltrb=" + v.getLeft() + "," + v.getTop() + "," + v.getRight() + "," + v.getBottom() + " win=" + loc[0] + "," + loc[1] + " pad=" + v.getPaddingLeft() + "," + v.getPaddingTop() + "," + v.getPaddingRight() + "," + v.getPaddingBottom() + " lp=" + lps + extra);
		if (v instanceof android.view.ViewGroup) {
			android.view.ViewGroup g = (android.view.ViewGroup)v;
			for (int i = 0; i < g.getChildCount(); i++) DBG_dump(g.getChildAt(i), indent + "  ");
		}
	}
	static void DBG_start() {
		final String f = System.getenv("DBG_VIEWS_FILE");
		if (f == null) return;
		Thread t = new Thread(new Runnable() { public void run() {
			while (true) {
				try { Thread.sleep(200); } catch (InterruptedException e) {}
				if (DBG_registered == false && this_application != null) {
					DBG_registered = true;
					this_application.registerActivityLifecycleCallbacks(new android.app.Application.ActivityLifecycleCallbacks() {
						public void onActivityCreated(android.app.Activity a, android.os.Bundle b) { DBG_activity = a; }
						public void onActivityStarted(android.app.Activity a) {}
						public void onActivityResumed(android.app.Activity a) { DBG_activity = a; }
						public void onActivityPaused(android.app.Activity a) {}
						public void onActivityStopped(android.app.Activity a) {}
						public void onActivitySaveInstanceState(android.app.Activity a, android.os.Bundle b) {}
						public void onActivityDestroyed(android.app.Activity a) {}
					});
				}
				java.io.File vf = new java.io.File(f);
				if (vf.exists() && DBG_activity != null) {
					vf.delete();
					new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() { public void run() {
						System.err.println("DBGVIEW ---- " + System.currentTimeMillis());
						DBG_dump(DBG_activity.getWindow().getDecorView(), "");
						System.err.println("DBGVIEW ---- end");
					}});
				}
			}
		}}, "atl-dbgviews");
		t.setDaemon(true);
		t.start();
	}

	/* as RuntimeInit.commonInit on Android: HttpURLConnection sends http.agent,
	 * without it libcore sends "Java" + java.version ("Java0"), which some
	 * servers refuse (Post & DHL's login page answered 403) */
	private static void setDefaultUserAgent() {
		if (System.getProperty("http.agent") != null)
			return;
		StringBuilder agent = new StringBuilder(64);
		agent.append("Dalvik/").append(System.getProperty("java.vm.version"));
		agent.append(" (Linux; U; Android ");
		String release = android.os.Build.VERSION.RELEASE;
		agent.append(release != null && release.length() > 0 ? release : "1.0");
		if ("REL".equals(android.os.Build.VERSION.CODENAME)) {
			String model = android.os.Build.MODEL;
			if (model != null && model.length() > 0)
				agent.append("; ").append(model);
		}
		String id = android.os.Build.ID;
		if (id != null && id.length() > 0)
			agent.append(" Build/").append(id);
		agent.append(")");
		System.setProperty("http.agent", agent.toString());
	}

	public Context() {
		if (Log.isLoggable(TAG, Log.VERBOSE))
			Slog.v(TAG, "new Context! this one is: " + this);
	}

	public int checkUriPermission(android.net.Uri uri, int pid, int uid, int modeFlags) {
		return android.content.pm.PackageManager.PERMISSION_GRANTED;
	}

	public int checkPermission(String permission, int pid, int uid) {
		return getPackageManager().checkPermission(permission, getPackageName());
	}

	public abstract Resources.Theme getTheme();

	public abstract ApplicationInfo getApplicationInfo();

	public Context getApplicationContext() {
		return ATLLoadedApp.getPrimaryApplication().getApplication();
	}

	public ContentResolver getContentResolver() {
		return new ContentResolver();
	}

	public abstract Object getSystemService(String name);

	public abstract Object getSystemService(Class<?> serviceClass) throws InstantiationException, IllegalAccessException, InvocationTargetException;

	public static final int RECEIVER_VISIBLE_TO_INSTANT_APPS = 0x1;
	public static final int RECEIVER_EXPORTED = 0x2;
	public static final int RECEIVER_NOT_EXPORTED = 0x4;

	public Intent registerReceiver(final BroadcastReceiver receiver, IntentFilter filter) {
		/* ACTION_BATTERY_CHANGED is sticky: apps read the battery state from the
		 * returned intent, often with a null receiver */
		final Intent sticky = (filter != null && filter.hasAction(Intent.ACTION_BATTERY_CHANGED)) ? android.os.BatteryManager.getBatteryChangedIntent() : null;
		if (receiver == null)
			return sticky;
		receiverMap.put(filter, receiver);
		if (sticky != null) {
			/* like Android, a new receiver also gets the sticky broadcast, after this call returns */
			new Handler(Looper.getMainLooper()).post(new Runnable() {
				@Override
				public void run() {
					if (receiverMap.containsValue(receiver))
						receiver.onReceive(Context.this, sticky);
				}
			});
			return sticky;
		}
		return new Intent();
	}

	public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter, int flags) {
		return registerReceiver(receiver, filter);
	}

	public android.view.Display getDisplay() {
		return new android.view.WindowManagerImpl().getDefaultDisplay();
	}

	public int getDeviceId() {
		return 0;
	}

	public Looper getMainLooper() {
		return Looper.getMainLooper();
	}

	public Executor getMainExecutor() {
		final Handler handler = new Handler(Looper.getMainLooper());
		return new Executor() {
			public void execute(Runnable command) {
				handler.post(command);
			}
		};
	}

	@Export
	public String getPackageName() {
		return getApplicationInfo().packageName;
	}

	public String getPackageCodePath() {
		return getApplicationInfo().sourceDir;
	}

	public int getColor(int resId) {
		return this.getResources().getColor(resId);
	}

	public final String getString(int resId) {
		return this.getResources().getString(resId);
	}

	public final String getString(int resId, Object... formatArgs) {
		return this.getResources().getString(resId, formatArgs);
	}

	public PackageManager getPackageManager() {
		return package_manager;
	}

	public abstract Resources getResources();

	public AssetManager getAssets() {
		return getResources().getAssets();
	}

	private File makeFilename(File base, String name) {
		if (name.indexOf(File.separatorChar) < 0) {
			return new File(base, name);
		}
		throw new IllegalArgumentException(
		    "File " + name + " contains a path separator");
	}

	private File getDataDirFile() {
		if (data_dir == null) {
			data_dir = android.os.Environment.getExternalStorageDirectory();
		}
		return data_dir;
	}

	public File getDataDir() {
		return getDataDirFile();
	}

	public File getFilesDir() {
		if (files_dir == null) {
			files_dir = new File(getDataDirFile(), "files");
		}
		if (!files_dir.exists()) {
			if (!files_dir.mkdirs()) {
				if (files_dir.exists()) {
					// spurious failure; probably racing with another process for this app
					return files_dir;
				}
				Slog.w(TAG, "Unable to create files directory " + files_dir.getPath());
				return null;
			}
		}
		return files_dir;
	}

	public File getExternalFilesDir(String type) {
		return getFilesDir();
	}

	public File[] getExternalFilesDirs(String type) {
		return new File[] {getExternalFilesDir(type)};
	}

	public File getObbDir() {
		if (obb_dir == null) {
			obb_dir = new File(getDataDirFile(), "Android/obb/" + getPackageName());
		}
		if (!obb_dir.exists()) {
			if (!obb_dir.mkdirs()) {
				if (obb_dir.exists()) {
					// spurious failure; probably racing with another process for this app
					return obb_dir;
				}
				Slog.w(TAG, "Unable to create obb directory >" + obb_dir.getPath() + "<");
				return null;
			}
		}
		return obb_dir;
	}

	public File[] getObbDirs() {
		return new File[] {getObbDir()};
	}

	public File getCacheDir() {
		if (cache_dir == null) {
			/* per user: a shared directory in /tmp belongs to whichever user created it first */
			String cache_home = System.getenv("XDG_CACHE_HOME");
			if (cache_home == null || cache_home.isEmpty())
				cache_home = System.getenv("HOME") + "/.cache";
			cache_dir = new File(cache_home + "/android_translation_layer/" + getPackageName());
		}
		if (!cache_dir.exists()) {
			if (!cache_dir.mkdirs()) {
				if (cache_dir.exists()) {
					// spurious failure; probably racing with another process for this app
					return cache_dir;
				}
				Slog.w(TAG, "Unable to create cache directory >" + cache_dir.getPath() + "<");
				return null;
			}
		}
		return cache_dir;
	}

	public File getExternalCacheDir() {
		return getCacheDir();
	}

	public File[] getExternalCacheDirs() {
		return new File[] {getCacheDir()};
	}

	public File getNoBackupFilesDir() {
		if (nobackup_dir == null) {
			nobackup_dir = new File(getDataDirFile(), "no_backup/" + getPackageName());
		}
		if (!nobackup_dir.exists()) {
			if (!nobackup_dir.mkdirs()) {
				if (nobackup_dir.exists()) {
					// spurious failure; probably racing with another process for this app
					return nobackup_dir;
				}
				Slog.w(TAG, "Unable to create no_backup directory >" + nobackup_dir.getPath() + "<");
				return null;
			}
		}
		return nobackup_dir;
	}

	private File getPreferencesDir() {
		if (prefs_dir == null) {
			prefs_dir = new File(getDataDirFile(), "shared_prefs");
		}
		return prefs_dir;
	}

	public File getCodeCacheDir() {
		File dir = new File(getDataDirFile(), "code_cache");
		if (!dir.exists() && !dir.mkdirs() && !dir.exists()) {
			Slog.w(TAG, "Unable to create code cache directory >" + dir.getPath() + "<");
			return null;
		}
		return dir;
	}

	public boolean deleteFile(String name) {
		return new File(getFilesDir(), name).delete();
	}

	public File[] getExternalMediaDirs() {
		return getExternalFilesDirs("media");
	}

	public File getDir(String name, int mode) {
		File dir = new File(getFilesDir(), name);
		if (!dir.exists()) {
			if (!dir.mkdirs()) {
				if (dir.exists()) {
					// spurious failure; probably racing with another process for this app
					return dir;
				}
				Slog.w(TAG, "Unable to create directory >" + dir.getPath() + "<");
				return null;
			}
		}
		return dir;
	}

	public File getFileStreamPath(String name) {
		return makeFilename(getFilesDir(), name);
	}

	public File getSharedPrefsFile(String name) {
		return makeFilename(getPreferencesDir(), name + ".xml");
	}

	private static Map<String, SharedPreferences> sharedPrefs = new HashMap<String, SharedPreferences>();

	public SharedPreferences getSharedPreferences(String name, int mode) {
		if (Log.isLoggable(TAG, Log.VERBOSE))
			Slog.v(TAG, "\n\n...> getSharedPreferences(" + name + ")\n\n");
		if (sharedPrefs.containsKey(name)) {
			return sharedPrefs.get(name);
		} else {
			File prefsFile = getSharedPrefsFile(name);
			SharedPreferences prefs = new SharedPreferencesImpl(prefsFile, mode);
			sharedPrefs.put(name, prefs);
			return prefs;
		}
	}

	@Export
	public abstract ClassLoader getClassLoader();

	@Export
	public abstract ComponentName startService(Intent intent);

	// there are no background service limits to lift
	public ComponentName startForegroundService(Intent intent) {
		return startService(intent);
	}

	// TODO: do these both work? make them look more alike
	public FileInputStream openFileInput(String name) throws FileNotFoundException {
		if (Log.isLoggable(TAG, Log.VERBOSE))
			Slog.v(TAG, "openFileInput called for: '" + name + "'");
		File file = new File(getFilesDir(), name);

		return new FileInputStream(file);
	}

	public FileOutputStream openFileOutput(String name, int mode) throws java.io.FileNotFoundException {
		if (Log.isLoggable(TAG, Log.VERBOSE))
			Slog.v(TAG, "openFileOutput called for: '" + name + "'");
		return new FileOutputStream(android.os.Environment.getExternalStorageDirectory().getPath() + "/files/" + name, (mode & MODE_APPEND) != 0);
	}

	public int checkCallingOrSelfPermission(String permission) {
		return getPackageManager().checkPermission(permission, getPackageName());
	}

	public int checkSelfPermission(String permission) {
		return checkCallingOrSelfPermission(permission);
	}

	public void registerComponentCallbacks(ComponentCallbacks callbacks) {}

	public void unregisterComponentCallbacks(ComponentCallbacks callbacks) {}

	public abstract boolean bindService(final Intent intent, final ServiceConnection serviceConnection, int flags);

	public boolean bindService(Intent intent, int flags, final Executor executor, final ServiceConnection serviceConnection) {
		return bindService(intent, new ServiceConnection() {
			@Override
			public void onServiceConnected(final ComponentName name, final IBinder service) {
				executor.execute(new Runnable() {
					@Override
					public void run() {
						serviceConnection.onServiceConnected(name, service);
					}
				});
			}
		}, flags);
	}

	/* For use from native code */
	@Export
	static Activity resolveActivityInternal(Intent intent) throws ReflectiveOperationException {
		String className = null;
		ATLLoadedApp primary = ATLLoadedApp.getPrimaryApplication();
		if (intent.getComponent() != null) {
			className = intent.getComponent().getClassName();
		} else {
			int best_score = -5;
			for (PackageParser.Activity activity : primary.pkg.activities) {
				for (PackageParser.IntentInfo intentInfo : activity.intents) {
					int score = intentInfo.match(intent.getAction(), intent.getType(), intent.getScheme(), intent.getData(), intent.getCategories(), "Context");
					if (score > best_score && score > 0) {
						className = activity.className;
						best_score = score;
					}
				}
			}
		}
		if (className != null) {
			return Activity.internalCreateActivity(className, primary.getNativeWindow(), intent);
		} else {
			return null;
		}
	}

	@Export
	public abstract void startActivity(Intent intent);

	/* the last intent ends up on top, as on Android */
	public void startActivities(Intent[] intents) {
		startActivities(intents, null);
	}

	public void startActivities(Intent[] intents, Bundle options) {
		for (Intent intent : intents)
			startActivity(intent, options);
	}

	public void startActivity(Intent intent, Bundle options) {
		startActivity(intent);
	}

	public final TypedArray obtainStyledAttributes(AttributeSet set, int[] attrs) {
		return getTheme().obtainStyledAttributes(set, attrs, 0, 0);
	}
	public final TypedArray obtainStyledAttributes(AttributeSet set, int[] attrs, int defStyleAttr, int defStyleRes) {
		return getTheme().obtainStyledAttributes(set, attrs, defStyleAttr, defStyleRes);
	}
	public final TypedArray obtainStyledAttributes(int resid, int[] attrs) {
		return getTheme().obtainStyledAttributes(resid, attrs);
	}
	public final TypedArray obtainStyledAttributes(int[] attrs) {
		return getTheme().obtainStyledAttributes(attrs);
	}

	public abstract void setTheme(int resId);

	public final CharSequence getText(int resId) {
		return getResources().getText(resId);
	}

	public final ColorStateList getColorStateList(int id) {
		return getResources().getColorStateList(id);
	}

	public final Drawable getDrawable(int resId) {
		return getResources().getDrawable(resId, getTheme());
	}

	public abstract boolean isRestricted();

	public File getDatabasePath(String dbName) {
		File databaseFile;
		File databaseDir;
		if (dbName.startsWith("/")) {
			databaseFile = new File(dbName);
			databaseDir = databaseFile.getParentFile();
		} else {
			databaseDir = new File(getDataDirFile(), "databases");
			databaseFile = new File(databaseDir, dbName);
		}
		if (!databaseDir.exists())
			databaseDir.mkdirs();
		return databaseFile;
	}

	@Export
	public void sendBroadcast(Intent intent) {
		if (sendUnifiedPushBroadcast(intent))
			return;
		for (BroadcastReceiver receiver : matchingReceivers(intent))
			receiver.onReceive(this, intent);
		ATLLoadedApp.getPrimaryApplication().receiveBroadcast(this, intent);
	}

	/* each receiver once per broadcast, also when an app registered it several times with equal filters
	 * (as Gadgetbridge does in onStart and onResume); Android ignores such repeated registrations */
	private static java.util.List<BroadcastReceiver> matchingReceivers(Intent intent) {
		java.util.List<BroadcastReceiver> result = new java.util.ArrayList<>();
		java.util.Set<BroadcastReceiver> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		for (Map.Entry<IntentFilter, BroadcastReceiver> entry : receiverMap.entrySet())
			if (entry.getKey().matchAction(intent.getAction()) && seen.add(entry.getValue()))
				result.add(entry.getValue());
		return result;
	}

	/* ATL internal: delivers like an ordered broadcast to the registered receivers; true if one called abortBroadcast() */
	public boolean atlSendOrderedBroadcast(Intent intent) {
		for (BroadcastReceiver receiver : matchingReceivers(intent)) {
			receiver.clearAbortBroadcast();
			receiver.onReceive(this, intent);
			if (receiver.getAbortBroadcast()) {
				receiver.clearAbortBroadcast();
				return true;
			}
		}
		ATLLoadedApp.getPrimaryApplication().receiveBroadcast(this, intent);
		return false;
	}

	public void sendBroadcast(Intent intent, String receiverPermission, Bundle options) {
		sendBroadcast(intent);
	}

	public void sendOrderedBroadcast(Intent intent, String receiverPermission) {
		sendBroadcast(intent);
	}

	/* names of the services getSystemService(String) knows, as on Android; null for others */
	public String getSystemServiceName(Class<?> serviceClass) {
		if (serviceClass == null)
			return null;
		switch (serviceClass.getName()) {
			case "android.view.LayoutInflater": return LAYOUT_INFLATER_SERVICE;
			case "android.view.WindowManager": return WINDOW_SERVICE;
			case "android.app.ActivityManager": return ACTIVITY_SERVICE;
			case "android.net.ConnectivityManager": return CONNECTIVITY_SERVICE;
			case "android.media.AudioManager": return AUDIO_SERVICE;
			case "android.hardware.display.DisplayManager": return DISPLAY_SERVICE;
			case "android.os.PowerManager": return POWER_SERVICE;
			case "android.telephony.TelephonyManager": return TELEPHONY_SERVICE;
			case "android.app.NotificationManager": return NOTIFICATION_SERVICE;
			case "android.app.job.JobScheduler": return JOB_SCHEDULER_SERVICE;
			case "android.view.inputmethod.InputMethodManager": return INPUT_METHOD_SERVICE;
			case "android.view.accessibility.AccessibilityManager": return ACCESSIBILITY_SERVICE;
			case "android.content.ClipboardManager": return CLIPBOARD_SERVICE;
			case "android.os.Vibrator": return VIBRATOR_SERVICE;
			case "android.app.UiModeManager": return UI_MODE_SERVICE;
			case "android.app.KeyguardManager": return KEYGUARD_SERVICE;
			case "android.app.AlarmManager": return ALARM_SERVICE;
			case "android.os.storage.StorageManager": return STORAGE_SERVICE;
			case "android.os.UserManager": return USER_SERVICE;
			case "android.view.accessibility.CaptioningManager": return CAPTIONING_SERVICE;
			case "android.net.wifi.WifiManager": return WIFI_SERVICE;
			case "android.location.LocationManager": return LOCATION_SERVICE;
			case "android.hardware.SensorManager": return SENSOR_SERVICE;
			default: return null;
		}
	}

	/* ATL has one display and no attribution tags, splits or virtual devices: the same context fits */
	public boolean isUiContext() {
		return true;
	}

	public Context createAttributionContext(String attributionTag) {
		return this;
	}

	public Context createContextForSplit(String splitName) {
		return this;
	}

	public Context createDeviceContext(int deviceId) {
		return this;
	}

	public void sendBroadcast(Intent intent, String receiverPermission) {
		sendBroadcast(intent);
	}

	public abstract boolean stopService(Intent intent);

	public void unbindService(ServiceConnection serviceConnection) {}

	public void unregisterReceiver(BroadcastReceiver receiver) {
		while (receiverMap.values().remove(receiver))
			;
	}

	public static final int CONTEXT_INCLUDE_CODE = 0x00000001;
	public static final int CONTEXT_IGNORE_SECURITY = 0x00000002;
	public static final int CONTEXT_RESTRICTED = 0x00000004;

	public abstract Context createPackageContext(String packageName, int flags);

	public void grantUriPermission(String dummy, Uri dummy2, int dummy3) {
		System.out.println("grantUriPermission(" + dummy + ", " + dummy2 + ", " + dummy3 + ") called");
	}

	public static final int MODE_ENABLE_WRITE_AHEAD_LOGGING = 0x0008;
	public static final int MODE_NO_LOCALIZED_COLLATORS = 0x0010;

	public SQLiteDatabase openOrCreateDatabase(String name, int mode, SQLiteDatabase.CursorFactory factory) {
		return openOrCreateDatabase(name, mode, factory, null);
	}

	public SQLiteDatabase openOrCreateDatabase(String filename, int mode, SQLiteDatabase.CursorFactory factory, DatabaseErrorHandler errorHandler) {
		int flags = SQLiteDatabase.CREATE_IF_NECESSARY;
		if ((mode & MODE_ENABLE_WRITE_AHEAD_LOGGING) != 0) {
			flags |= SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING;
		}
		if ((mode & MODE_NO_LOCALIZED_COLLATORS) != 0) {
			flags |= SQLiteDatabase.NO_LOCALIZED_COLLATORS;
		}
		SQLiteDatabase db = SQLiteDatabase.openDatabase(filename, factory, flags, errorHandler);
		return db;
	}

	public boolean deleteDatabase(String name) {
		File dbFile = getDatabasePath(name);
		return dbFile.delete();
	}

	public abstract Context createConfigurationContext(Configuration configuration);

	public void sendOrderedBroadcast(Intent intent, String receiverPermission, BroadcastReceiver resultReceiver, Handler handler, int flags, String extra, Bundle options) {
		System.out.println("sendOrderedBroadcast(" + intent + ", " + receiverPermission + ", " + resultReceiver + ", " + handler + ", " + flags + ", " + extra + ", " + options + ") called");
	}

	public abstract Context createDisplayContext(Display display);

	public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter, String broadcastPermission, Handler scheduler) {
		return registerReceiver(receiver, filter);
	}

	public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter, String broadcastPermission, Handler scheduler, int flags) {
		return registerReceiver(receiver, filter);
	}

	public String[] fileList() {
		String[] names = getFilesDir().list();
		return names != null ? names : new String[0];
	}

	public void revokeUriPermission(Uri uri, int mode) {
		System.out.println("revokeUriPermission(" + uri + ", " + mode + ") called");
	}

	public String getOpPackageName() {
		return getPackageName();
	}

	/* hidden API; FullStory calls it */
	public String getBasePackageName() {
		return getPackageName();
	}

	public String getAttributionTag() {
		return null;
	}

	public AttributionSource getAttributionSource() {
		return new AttributionSource(android.os.Process.myUid(), getPackageName(), getAttributionTag());
	}
	public abstract boolean isDeviceProtectedStorage();

	public Drawable getWallpaper() {
		return null;
	}

	public String[] databaseList() {
		File databaseDir = new File(getDataDirFile(), "databases");
		if (databaseDir.exists()) {
			return databaseDir.list();
		} else {
			return new String[0];
		}
	}

	public abstract Context createDeviceProtectedStorageContext();

	public boolean moveSharedPreferencesFrom(Context sourceContext, String name) {
		File sourceFile = sourceContext.getSharedPrefsFile(name);
		if (!sourceFile.exists()) {
			return true;
		}
		deleteSharedPreferences(name);
		return sourceFile.renameTo(getSharedPrefsFile(name));
	}

	public boolean deleteSharedPreferences(String name) {
		getSharedPrefsFile(name).delete();
		sharedPrefs.remove(name);
		return true;
	}

	public String getPackageResourcePath() {
		return get_atl_loaded_app().pkg.applicationInfo.sourceDir;
	}

	public abstract int getThemeResId();

	public abstract ATLLoadedApp get_atl_loaded_app();
}
