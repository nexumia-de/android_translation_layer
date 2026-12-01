package android.atl;

import android.annotation.NonNull;
import android.app.Activity;
import android.app.Application;
import android.app.ContextImpl;
import android.app.Service;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageParser;
import android.content.res.AssetManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Slog;
import dalvik.system.BaseDexClassLoader;
import dalvik.system.PathClassLoader;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import org.xmlpull.v1.XmlPullParserException;

/**
 * Hold ATL Specific application data to load apps
 */
public final class ATLLoadedApp {
	private final static String TAG = "ATLLoadedApp";
	static final HashSet<String> play_services = new HashSet<>(Arrays.asList(
	    "com.android.vending", "com.google.android.gms", "com.google.android.gsf"));
	private static ATLLoadedApp system_application;
	private static ATLLoadedApp primary_application;
	public final Resources default_resources;
	public final ClassLoader class_loader;
	public final PackageParser.Package pkg;
	public final int effective_sdk_compat;
	private final Object init_lock;
	private final HashMap<String, Service> running_services;
	private Application application;
	private Resources.Theme default_theme;
	/* the paths of default_resources' AssetManager, for one with another configuration */
	private String asset_path;

	ATLLoadedApp(Resources resources, ClassLoader classLoader,
	             PackageParser.Package pkg) {
		this.default_resources = resources;
		this.class_loader = classLoader;
		this.pkg = pkg;
		this.effective_sdk_compat = Math.min(pkg.applicationInfo.targetSdkVersion, Build.VERSION.SDK_INT);
		this.init_lock = new Object();
		this.running_services = new HashMap<>();
	}

	@NonNull
	public static ATLLoadedApp getSystemApplication() {
		if (system_application != null) {
			return system_application;
		}
		PackageParser packageParser = new PackageParser(null);
		Resources resources = Resources.getSystem();
		String[] outError = new String[1];
		PackageParser.Package pkg;
		try {
			pkg = packageParser.parsePackage(resources,
			                                 resources.getAssets().openXmlResourceParser(1, "AndroidManifest.xml"),
			                                 PackageParser.PARSE_IS_SYSTEM, outError);
		} catch (XmlPullParserException | IOException e) {
			throw new RuntimeException(outError[0], e);
		}
		packageParser.collectCertificates(pkg, PackageParser.PARSE_IS_SYSTEM);
		return system_application = new ATLLoadedApp(resources,
		                                             ATLLoadedApp.class.getClassLoader(), pkg);
	}

	/* the primary app's package, or null while it is still loading; never loads it */
	static synchronized String primaryPackageName() {
		return primary_application != null ? primary_application.pkg.packageName : null;
	}

	@NonNull
	public static synchronized ATLLoadedApp getPrimaryApplication() {
		if (primary_application != null) {
			return primary_application;
		}
		final String classLoaderPath = System.getProperty("atl.app.class.path");
		final String nativePath = System.getProperty("atl.app.library.path");
		if (classLoaderPath == null && nativePath == null) {
			// Allow ATL test runner to not fail when no primary application is present
			Slog.w(TAG, "No primary application defined, using framework-res.apk as fallback");
			return primary_application = getSystemApplication();
		}
		final int pathsIndex = classLoaderPath.indexOf(':');
		try {
			return primary_application = loadFromPath(
				   pathsIndex == -1 ? classLoaderPath : classLoaderPath.substring(0, pathsIndex),
				   nativePath, classLoaderPath);
		} catch (IOException e) {
			// Failing to get the primary application should always be an error
			throw new Error("Failed to parse primary application", e);
		}
	}

	@NonNull
	public static ATLLoadedApp loadFromPath(String mainApk, String nativePath, String classLoaderPath) throws IOException {
		return loadFromPath(mainApk, nativePath, classLoaderPath, true);
	}

	/** ghax: put ghax.jar first, for app code (not for the fake GMS package's own libraries) */
	public static ATLLoadedApp loadFromPath(String mainApk, String nativePath, String classLoaderPath, boolean ghax) throws IOException {
		return loadFromPath(mainApk, nativePath, classLoaderPath, ghax, null);
	}

	/** classLoader: use this one instead of a PathClassLoader over classLoaderPath (which only gives the assets then) */
	public static ATLLoadedApp loadFromPath(String mainApk, String nativePath, String classLoaderPath, boolean ghax, ClassLoader classLoaderOverride) throws IOException {
		if (ghax && ATLToggles.ATL_GHAX) {
			// Always load ghax.jar as the first element to override application library classes
			classLoaderPath = ATLPaths.ghax_jar.getPath() + File.pathSeparator + classLoaderPath;
		}
		ClassLoader classLoader = classLoaderOverride != null ? classLoaderOverride : new PathClassLoader(
		    classLoaderPath, nativePath, ATLLoadedApp.class.getClassLoader());
		String assetPath = classLoaderPath + ":" + System.getProperty("java.class.path");
		AssetManager assetManager = new AssetManager(assetPath);
		PackageParser packageParser = new PackageParser(mainApk);
		Resources resources = new Resources(assetManager, new DisplayMetrics(), Context.sys_config);
		String[] outError = new String[1];
		PackageParser.Package pkg;
		try {
			pkg = packageParser.parsePackage(resources,
			                                 assetManager.openXmlResourceParser(1, "AndroidManifest.xml"), 0, outError);
		} catch (XmlPullParserException e) {
			throw new IOException(outError[0], e);
		}
		if (packageParser.getParseError() != PackageManager.INSTALL_SUCCEEDED) {
			throw new IOException(outError[0]);
		}
		packageParser.collectCertificates(pkg, 0);
		// Support for MicroG and other custom GMS implementations.
		if (ATLToggles.gmsStub() && play_services.contains(pkg.packageName)) {
			ATLSigHelper.addGMSSignatures(pkg);
		}
		pkg.applicationInfo.sourceDir = mainApk;
		pkg.applicationInfo.publicSourceDir = mainApk;
		/* the split APKs follow the base APK in the class path; apps that require splits
		 * (com.android.vending.splits.required) check splitSourceDirs and refuse to start without */
		ArrayList<String> splits = new ArrayList<>();
		for (String path : classLoaderPath.split(File.pathSeparator)) {
			if (!path.isEmpty() && !path.equals(mainApk) && !path.equals(ATLPaths.ghax_jar.getPath()))
				splits.add(path);
		}
		if (!splits.isEmpty()) {
			pkg.applicationInfo.splitSourceDirs = splits.toArray(new String[0]);
			pkg.applicationInfo.splitPublicSourceDirs = pkg.applicationInfo.splitSourceDirs;
		}
		ATLLoadedApp app = new ATLLoadedApp(resources, classLoader, pkg);
		app.asset_path = assetPath;
		return app;
	}

	public Resources createDefaultResources() {
		return this.createResources(this.default_resources.getDisplayMetrics(), Context.sys_config);
	}

	public Resources createResources(DisplayMetrics displayMetrics, Configuration configuration) {
		if (displayMetrics == null)
			displayMetrics = this.default_resources.getDisplayMetrics();
		if (configuration == null)
			configuration = Context.sys_config;
		/* the AssetManager selects resources for the configuration of the Resources that was created or
		 * updated last, so one with another configuration (createConfigurationContext) needs its own:
		 * AppCompat asks for one with uiMode -1 for every activity, which left the shared one matching
		 * neither day nor night resources */
		AssetManager assets = this.default_resources.getAssets();
		if (asset_path != null && (configuration.diff(this.default_resources.getConfiguration()) & ~ActivityInfo.CONFIG_FONT_SCALE) != 0)
			assets = new AssetManager(asset_path);
		Resources resources = new Resources(assets, displayMetrics, configuration);
		return resources;
	}

	public ContextImpl createContext(DisplayMetrics displayMetrics, Configuration configuration, int theme) {
		return new ContextImpl(this.createResources(displayMetrics, configuration), this, theme);
	}

	public ContextImpl createContext(DisplayMetrics displayMetrics, Configuration configuration, Resources.Theme theme) {
		return new ContextImpl(this.createResources(displayMetrics, configuration), this, theme);
	}

	public Resources.Theme getDefaultTheme() {
		if (this.default_theme != null)
			return this.default_theme;
		synchronized (this.init_lock) {
			if (this.default_theme != null)
				return this.default_theme;
			this.default_theme = this.default_resources.newTheme();
			this.default_theme.applyStyle(this.pkg.applicationInfo.theme, true);
		}
		return this.default_theme;
	}

	public Application getApplicationUnsafe() throws ReflectiveOperationException {
		if (this.application != null)
			return application;
		final String applicationClassName = pkg.applicationInfo.className;
		synchronized (this.init_lock) {
			if (application != null)
				return application;
			if (applicationClassName != null) {
				Class<? extends Application> cls =
				    this.loadClass(pkg.applicationInfo.className)
					.asSubclass(Application.class);
				Constructor<? extends Application> constructor = cls.getConstructor();
				application = constructor.newInstance();
			} else {
				application = new Application();
			}
			application.atl_attach_base_context(new ContextImpl(
			    this.createDefaultResources(), this, pkg.applicationInfo.theme));
			/* after Application.onCreate, which runs before the main loop handles this */
			new Handler(Looper.getMainLooper()).post(new Runnable() {
				public void run() {
					bindNotificationListeners();
				}
			});
			/* like Android: temporary files go to the app's own cache directory, not the shared /tmp,
			 * where a directory created by another user is not writable */
			File cache_dir = application.getCacheDir();
			if (cache_dir != null)
				System.setProperty("java.io.tmpdir", cache_dir.getAbsolutePath());
			// HACK: Set WhatsApp's custom logging mechanism to verbose for easier debugging.
			// Should be removed again once WhatsApp is fully supported
			try {
				this.loadClass("com.whatsapp.util.Log").getField("level").setInt(null, 5);
			} catch (Exception ignore) {
			}
		}
		return application;
	}

	public Class<?> loadClass(String name) throws ClassNotFoundException {
		return Class.forName(name, false, class_loader);
	}

	/* for installing: a plain Application in place of the app's own, so that framework code asking
	 * for the application (e.g. AdaptiveIconDrawable) never loads and runs the app's class */
	public void setPlainApplication(Application application) {
		synchronized (this.init_lock) {
			if (this.application == null)
				this.application = application;
		}
	}

	public Application getApplication() {
		try {
			return this.getApplicationUnsafe();
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	public Activity createActivity(String className, Intent intent)
	    throws ReflectiveOperationException {
		int theme_res = 0;
		int label_res = 0;
		for (PackageParser.Activity activity : pkg.activities) {
			if (className.equals(activity.className)) {
				label_res = activity.info.labelRes;
				theme_res = activity.info.getThemeResource();
				break;
			}
		}

		theme_res = Resources.selectDefaultTheme(theme_res, this.effective_sdk_compat);

		Class<? extends Activity> cls = this.loadClass(className).asSubclass(Activity.class);
		Constructor<? extends Activity> constructor = cls.getConstructor();
		Activity activity = constructor.newInstance();
		intent.setComponent(new ComponentName(pkg.packageName, className));
		activity.intent = intent;
		Resources r = this.createDefaultResources();
		activity.atl_attach_base_context(new ContextImpl(r, this, theme_res));
		if (label_res != 0) {
			activity.setTitle(r.getText(label_res));
		} else if (pkg.applicationInfo.labelRes != 0) {
			activity.setTitle(r.getText(pkg.applicationInfo.labelRes));
		}
		return activity;
	}

	/* the app's services that are notification listeners */
	public List<ComponentName> getNotificationListeners() {
		List<ComponentName> result = new ArrayList<>();
		for (PackageParser.Service service : pkg.services) {
			if (service.intents == null)
				continue;
			for (PackageParser.IntentInfo intentInfo : service.intents) {
				if (intentInfo.matchAction(android.service.notification.NotificationListenerService.SERVICE_INTERFACE)) {
					result.add(new ComponentName(pkg.packageName, service.className));
					break;
				}
			}
		}
		return result;
	}

	/* binds them as Android does when the user granted notification access, here ATL_ENABLE_NOTIFICATION_LISTENER */
	public void bindNotificationListeners() {
		if (!android.service.notification.NotificationListenerService.isEnabled())
			return;
		for (ComponentName component : getNotificationListeners()) {
			Intent intent = new Intent(android.service.notification.NotificationListenerService.SERVICE_INTERFACE);
			intent.setComponent(component);
			startOrBindService(intent, new ServiceConnection() {
				public void onServiceConnected(ComponentName name, IBinder binder) {
					android.service.notification.NotificationListenerService.bound(binder);
				}

				public void onServiceDisconnected(ComponentName name) {}
			});
		}
	}

	public ComponentName startOrBindService(final Intent intent, final ServiceConnection serviceConnection) {
		ComponentName component = intent.getComponent();
		if (component == null) {
			int priority = Integer.MIN_VALUE;
			for (PackageParser.Service service : pkg.services) {
				if (service.intents == null)
					continue;
				for (PackageParser.IntentInfo intentInfo : service.intents) {
					if (intentInfo.matchAction(intent.getAction()) && intentInfo.priority > priority) {
						component = new ComponentName(pkg.packageName, service.className);
						priority = intentInfo.priority;
						break;
					}
				}
			}
		}
		if (component == null && ATLPaths.gstub_jar.getPath().equals(pkg.applicationInfo.sourceDir)) {
			String className = ATLGStub.serviceFor(intent.getAction());
			if (className != null)
				component = new ComponentName(pkg.packageName, className);
		}
		if (component == null) {
			Slog.w(TAG, "startService: no matching service found for intent: " + intent);
			return null;
		}
		final String className = component.getClassName();
		final ComponentName bound = component;

		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					Service service = running_services.get(className);
					if (service == null) {
						Class<? extends Service> cls = ATLLoadedApp.this.loadClass(className).asSubclass(Service.class);
						service = cls.getConstructor().newInstance();
						service.attachBaseContext(new ContextImpl(
						    ATLLoadedApp.this.createDefaultResources(), ATLLoadedApp.this,
						    pkg.applicationInfo.theme));
						service.onCreate();
						running_services.put(className, service);
					}

					if (serviceConnection != null) {
						serviceConnection.onServiceConnected(bound, service.onBind(intent));
					} else {
						service.onStartCommand(intent, 0, service.atl_next_start_id());
					}
				} catch (ReflectiveOperationException e) {
					Slog.e(TAG, "startService: failed to start service " + className, e);
				}
			}
		});

		return component;
	}

	/* services are created, started and destroyed on the main thread only;
	 * stopService and stopSelf may come from any thread */
	public boolean stopService(Intent intent) {
		if (intent.getComponent() == null)
			return false;
		final String className = intent.getComponent().getClassName();
		final Service service = running_services.get(className);
		if (service == null)
			return false;
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				if (running_services.get(className) == service)
					destroyService(className, service);
			}
		});
		return true;
	}

	/* Service.stopSelf */
	public void stopService(final Service service) {
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				for (java.util.Map.Entry<String, Service> e : running_services.entrySet()) {
					if (e.getValue() == service) {
						destroyService(e.getKey(), service);
						return;
					}
				}
			}
		});
	}

	private void destroyService(String className, Service service) {
		running_services.remove(className);
		service.atl_stopped();
		service.onDestroy();
	}

	public void receiveBroadcast(Context context, Intent intent) {
		for (PackageParser.Activity receiver : pkg.receivers) {
			if (receiver.intents == null)
				continue;
			for (PackageParser.IntentInfo intentInfo : receiver.intents) {
				if (intentInfo.matchAction(intent.getAction())) {
					try {
						Class<? extends BroadcastReceiver> cls = this.loadClass(receiver.className).asSubclass(BroadcastReceiver.class);
						BroadcastReceiver receiverInstance = cls.newInstance();
						receiverInstance.onReceive(context, intent);
					} catch (ReflectiveOperationException e) {
						Slog.e(TAG, "startService: failed to receive broadcast " + receiver.className, e);
					}
				}
			}
		}
	}

	public long getNativeWindow() {
		return this.application == null ? 0 : this.application.native_window;
	}
}
