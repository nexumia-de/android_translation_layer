package android.app;

import android.R;
import android.atl.ATLLoadedApp;
import android.atl.ATLPaths;
import android.atl.ApkSigners;
import android.atl.annotation.Export;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageParser;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import java.io.File;
import java.util.ArrayList;

public class Application extends ContextWrapper {
	public long native_window;

	/* for --install-flatpak: reads the app's name, icon and permissions without running its code (its
	 * Application subclass, content providers and activities), since the installer runs outside the
	 * sandbox the app gets */
	@Export
	static Application create_for_installer() {
		ATLLoadedApp app = ATLLoadedApp.getPrimaryApplication();
		Application application = new Application();
		application.atl_attach_base_context(new ContextImpl(app.createDefaultResources(), app, app.pkg.applicationInfo.theme));
		app.setPlainApplication(application);
		return application;
	}

	/* the <uses-permission> names, separated by ';' */
	@Export
	String get_requested_permissions() {
		return String.join(";", this.get_atl_loaded_app().pkg.requestedPermissions);
	}

	@Export
	private String get_app_icon_path() {
		String icon_path = null;
		try {
			/* the largest one: launchers and the install page show it at 128 px and more, the
			 * one for ATL's own density is 48 px and looks blurry scaled up */
			TypedValue value = new TypedValue();
			getResources().getValueForDensity(this.get_atl_loaded_app().pkg.applicationInfo.icon, DisplayMetrics.DENSITY_XXXHIGH, value, true);
			if (value.string != null)
				icon_path = value.string.toString();
		} catch (android.content.res.Resources.NotFoundException e) {
			e.printStackTrace();
		}
		if (icon_path == null) {
			icon_path = getString(R.mipmap.sym_def_app_icon);
		} else if (icon_path.endsWith(".xml")) {
			icon_path = null;
		}
		return icon_path;
	}

	@Export
	private long get_app_icon_paintable() {
		/* adaptive and other XML icons: with resources for xxxhdpi, like get_app_icon_path. With ATL's
		 * own density a bitmap layer was the 108 px mdpi one and looked blurry in the launcher; the
		 * bigger bitmaps are drawn at the same size, only sharper */
		ATLLoadedApp app = this.get_atl_loaded_app();
		try {
			Configuration config = new Configuration(app.default_resources.getConfiguration());
			config.densityDpi = DisplayMetrics.DENSITY_XXXHIGH;
			DisplayMetrics metrics = new DisplayMetrics();
			metrics.setTo(app.default_resources.getDisplayMetrics());
			Resources resources = app.createResources(metrics, config);
			Resources.Theme theme = resources.newTheme();
			theme.applyStyle(app.pkg.applicationInfo.theme, true);
			Drawable icon = resources.getDrawable(app.pkg.applicationInfo.icon, theme);
			if (icon != null && icon.paintable != 0)
				return icon.paintable;
		} catch (RuntimeException e) {
			e.printStackTrace();
		}
		return getPackageManager().getApplicationIcon(app.pkg.applicationInfo).paintable;
	}

	@Export
	String get_app_label() {
		ApplicationInfo info = this.get_atl_loaded_app().pkg.applicationInfo;
		if (info.labelRes != 0)
			return getString(info.labelRes);
		// android:label can also be a literal string
		if (info.nonLocalizedLabel != null && info.nonLocalizedLabel.length() > 0)
			return info.nonLocalizedLabel.toString();
		return info.packageName;
	}

	/* for --install-ask and --install-flatpak: what installing this apk would do, see enum
	 * install_state in main.c */
	static final int INSTALL_NEW = 0;
	static final int INSTALL_UPDATE = 1;
	static final int INSTALL_REINSTALL = 2;
	static final int INSTALL_DOWNGRADE = 3;
	static final int INSTALL_CONFLICT = 4;
	static final int INSTALL_INVALID = 5;
	private String installed_version_name;
	private boolean install_signers_checked;

	@Export
	String get_version_name() {
		return this.get_atl_loaded_app().pkg.mVersionName;
	}

	@Export
	int get_min_sdk_version() {
		return this.get_atl_loaded_app().pkg.applicationInfo.minSdkVersion;
	}

	@Export
	int get_target_sdk_version() {
		return this.get_atl_loaded_app().pkg.applicationInfo.targetSdkVersion;
	}

	@Export
	String get_installed_version_name() {
		return installed_version_name;
	}

	/* the last get_install_state_for compared the signers of both apks (a broken install skips it) */
	@Export
	boolean get_install_signers_checked() {
		return install_signers_checked;
	}

	@Export
	int get_install_state() {
		return get_install_state_for(new File(ATLPaths.installed_apks_dir, this.get_atl_loaded_app().pkg.packageName + ".apk").getPath());
	}

	/* like Android's installer: the apk must be signed and unchanged, an update keeps the signer (or
	 * one it rotated to) and does not go back to an older version; installed_apk is the installed
	 * app's apk, in _installed_apks_ or in its Flatpak */
	@Export
	int get_install_state_for(String installed_apk) {
		install_signers_checked = false;
		PackageParser.Package pkg = this.get_atl_loaded_app().pkg;
		ApkSigners opened_signers = ApkSigners.verify(pkg.applicationInfo.sourceDir);
		if (opened_signers == null)
			return INSTALL_INVALID;
		File installed_file = new File(installed_apk);
		if (!installed_file.isFile())
			return INSTALL_NEW;
		PackageParser.Package installed = parse(installed_file);
		if (installed == null)
			return INSTALL_UPDATE; // a broken install, replacing it is what the user wants
		installed_version_name = installed.mVersionName;
		ApkSigners installed_signers = ApkSigners.verify(installed_apk);
		if (installed_signers == null || !opened_signers.canUpdate(installed_signers))
			return INSTALL_CONFLICT;
		install_signers_checked = true;
		PackageParser.Package opened = parse(new File(pkg.applicationInfo.sourceDir));
		if (opened == null)
			return INSTALL_INVALID;
		if (opened.mVersionCode < installed.mVersionCode)
			return INSTALL_DOWNGRADE;
		return opened.mVersionCode == installed.mVersionCode ? INSTALL_REINSTALL : INSTALL_UPDATE;
	}

	private static PackageParser.Package parse(File apk) {
		PackageParser parser = new PackageParser(apk.getPath());
		return parser.parsePackage(apk, apk.getPath(), new DisplayMetrics(), 0);
	}

	/** Whether a .desktop file may claim the scheme of an intent filter. */
	private static boolean isLauncherScheme(String scheme) {
		switch (scheme) {
			// there is no way to only handle specific hosts in a .desktop file
			case "http":
			case "https":
			// these filters also match on the MIME type or path, which a .desktop file cannot express; GLib
			// prefers a scheme's handler to the file type's, so the app would open every file on the system
			case "file":
			case "content":
			case "data":
				return false;
			default:
				return true;
		}
	}

	@Export
	String get_supported_mime_types() {
		StringBuilder mimeTypes = new StringBuilder();
		for (PackageParser.Activity activity : this.get_atl_loaded_app().pkg.activities) {
			if (activity.intents == null)
				continue;
			for (PackageParser.IntentInfo intent : activity.intents) {
				for (int i = 0; i < intent.countDataSchemes(); i++) {
					String scheme = intent.getDataScheme(i);
					if (isLauncherScheme(scheme))
						mimeTypes.append("x-scheme-handler/").append(scheme).append(";");
				}
			}
		}
		return (mimeTypes.length() == 0) ? null : mimeTypes.toString();
	}

	public interface ActivityLifecycleCallbacks {
		void onActivityCreated(Activity activity, Bundle savedInstanceState);
		void onActivityStarted(Activity activity);
		void onActivityResumed(Activity activity);
		void onActivityPaused(Activity activity);
		void onActivityStopped(Activity activity);
		void onActivitySaveInstanceState(Activity activity, Bundle outState);
		void onActivityDestroyed(Activity activity);
		/* API 29 */
		default void onActivityPreCreated(Activity activity, Bundle savedInstanceState) {}
		default void onActivityPostCreated(Activity activity, Bundle savedInstanceState) {}
		default void onActivityPreStarted(Activity activity) {}
		default void onActivityPostStarted(Activity activity) {}
		default void onActivityPreResumed(Activity activity) {}
		default void onActivityPostResumed(Activity activity) {}
		default void onActivityPrePaused(Activity activity) {}
		default void onActivityPostPaused(Activity activity) {}
		default void onActivityPreStopped(Activity activity) {}
		default void onActivityPostStopped(Activity activity) {}
		default void onActivityPreSaveInstanceState(Activity activity, Bundle outState) {}
		default void onActivityPostSaveInstanceState(Activity activity, Bundle outState) {}
		default void onActivityPreDestroyed(Activity activity) {}
		default void onActivityPostDestroyed(Activity activity) {}
	}
	/**
	 * Callback interface for use with {@link Application#registerOnProvideAssistDataListener}
	 * and {@link Application#unregisterOnProvideAssistDataListener}.
	 */
	public interface OnProvideAssistDataListener {
		/**
		 * This is called when the user is requesting an assist, to build a full
		 * {@link Intent#ACTION_ASSIST} Intent with all of the context of the current
		 * application.  You can override this method to place into the bundle anything
		 * you would like to appear in the {@link Intent#EXTRA_ASSIST_CONTEXT} part
		 * of the assist Intent.
		 */
		public void onProvideAssistData(Activity activity, Bundle data);
	}

	private final ArrayList<ActivityLifecycleCallbacks> activityLifecycleCallbacks = new ArrayList<>();

	public Application() {
		super(null);
	}

	/**
	 * Called when the application is starting, before any activity, service,
	 * or receiver objects (excluding content providers) have been created.
	 * Implementations should be as quick as possible (for example using
	 * lazy initialization of state) since the time spent in this function
	 * directly impacts the performance of starting the first activity,
	 * service, or receiver in a process.
	 * If you override this method, be sure to call super.onCreate().
	 */
	@Export
	public void onCreate() {
	}
	/**
	 * This method is for use in emulated process environments.  It will
	 * never be called on a production Android device, where processes are
	 * removed by simply killing them; no user code (including this callback)
	 * is executed when doing so.
	 */
	public void onTerminate() {
	}
	public void onConfigurationChanged(Configuration newConfig) {
	}
	public void onLowMemory() {
	}
	public void onTrimMemory(int level) {
	}
	/*public void registerComponentCallbacks(ComponentCallbacks callback) {
	}
	public void unregisterComponentCallbacks(ComponentCallbacks callback) {
	}*/
	public void registerActivityLifecycleCallbacks(ActivityLifecycleCallbacks callback) {
		synchronized (activityLifecycleCallbacks) {
			activityLifecycleCallbacks.add(callback);
		}
	}
	public void unregisterActivityLifecycleCallbacks(ActivityLifecycleCallbacks callback) {
		synchronized (activityLifecycleCallbacks) {
			activityLifecycleCallbacks.remove(callback);
		}
	}

	/* a copy, so callbacks can register and unregister while they are called */
	private ActivityLifecycleCallbacks[] collectActivityLifecycleCallbacks() {
		synchronized (activityLifecycleCallbacks) {
			return activityLifecycleCallbacks.toArray(new ActivityLifecycleCallbacks[0]);
		}
	}

	/* events Activity dispatches to ActivityLifecycleCallbacks */
	static final int ACTIVITY_PRE_CREATED = 0;
	static final int ACTIVITY_CREATED = 1;
	static final int ACTIVITY_POST_CREATED = 2;
	static final int ACTIVITY_PRE_STARTED = 3;
	static final int ACTIVITY_STARTED = 4;
	static final int ACTIVITY_POST_STARTED = 5;
	static final int ACTIVITY_PRE_RESUMED = 6;
	static final int ACTIVITY_RESUMED = 7;
	static final int ACTIVITY_POST_RESUMED = 8;
	static final int ACTIVITY_PRE_PAUSED = 9;
	static final int ACTIVITY_PAUSED = 10;
	static final int ACTIVITY_POST_PAUSED = 11;
	static final int ACTIVITY_PRE_STOPPED = 12;
	static final int ACTIVITY_STOPPED = 13;
	static final int ACTIVITY_POST_STOPPED = 14;
	static final int ACTIVITY_PRE_SAVE_INSTANCE_STATE = 15;
	static final int ACTIVITY_SAVE_INSTANCE_STATE = 16;
	static final int ACTIVITY_POST_SAVE_INSTANCE_STATE = 17;
	static final int ACTIVITY_PRE_DESTROYED = 18;
	static final int ACTIVITY_DESTROYED = 19;
	static final int ACTIVITY_POST_DESTROYED = 20;

	static void callActivityLifecycleCallback(ActivityLifecycleCallbacks callback, int event, Activity activity, Bundle bundle) {
		switch (event) {
			case ACTIVITY_PRE_CREATED:
				callback.onActivityPreCreated(activity, bundle);
				break;
			case ACTIVITY_CREATED:
				callback.onActivityCreated(activity, bundle);
				break;
			case ACTIVITY_POST_CREATED:
				callback.onActivityPostCreated(activity, bundle);
				break;
			case ACTIVITY_PRE_STARTED:
				callback.onActivityPreStarted(activity);
				break;
			case ACTIVITY_STARTED:
				callback.onActivityStarted(activity);
				break;
			case ACTIVITY_POST_STARTED:
				callback.onActivityPostStarted(activity);
				break;
			case ACTIVITY_PRE_RESUMED:
				callback.onActivityPreResumed(activity);
				break;
			case ACTIVITY_RESUMED:
				callback.onActivityResumed(activity);
				break;
			case ACTIVITY_POST_RESUMED:
				callback.onActivityPostResumed(activity);
				break;
			case ACTIVITY_PRE_PAUSED:
				callback.onActivityPrePaused(activity);
				break;
			case ACTIVITY_PAUSED:
				callback.onActivityPaused(activity);
				break;
			case ACTIVITY_POST_PAUSED:
				callback.onActivityPostPaused(activity);
				break;
			case ACTIVITY_PRE_STOPPED:
				callback.onActivityPreStopped(activity);
				break;
			case ACTIVITY_STOPPED:
				callback.onActivityStopped(activity);
				break;
			case ACTIVITY_POST_STOPPED:
				callback.onActivityPostStopped(activity);
				break;
			case ACTIVITY_PRE_SAVE_INSTANCE_STATE:
				callback.onActivityPreSaveInstanceState(activity, bundle);
				break;
			case ACTIVITY_SAVE_INSTANCE_STATE:
				callback.onActivitySaveInstanceState(activity, bundle);
				break;
			case ACTIVITY_POST_SAVE_INSTANCE_STATE:
				callback.onActivityPostSaveInstanceState(activity, bundle);
				break;
			case ACTIVITY_PRE_DESTROYED:
				callback.onActivityPreDestroyed(activity);
				break;
			case ACTIVITY_DESTROYED:
				callback.onActivityDestroyed(activity);
				break;
			case ACTIVITY_POST_DESTROYED:
				callback.onActivityPostDestroyed(activity);
				break;
		}
	}

	/* package */ void dispatchActivityLifecycleEvent(Activity activity, int event, Bundle bundle) {
		for (ActivityLifecycleCallbacks callback : collectActivityLifecycleCallbacks())
			callActivityLifecycleCallback(callback, event, activity, bundle);
	}
	public void registerOnProvideAssistDataListener(OnProvideAssistDataListener callback) {
	}
	public void unregisterOnProvideAssistDataListener(OnProvideAssistDataListener callback) {
	}
	public static String getProcessName() {
		// note: we currently don't set the process name
		return ATLLoadedApp.getPrimaryApplication().pkg.packageName;
	}
}
