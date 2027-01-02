package android.app;

import android.accounts.AccountManager;
import android.annotation.Nullable;
import android.annotation.UnsupportedAppUsage;
import android.app.AlertDialog;
import android.app.SearchManager;
import android.app.job.JobScheduler;
import android.app.usage.StorageStatsManager;
import android.app.usage.UsageStatsManager;
import android.atl.ATLLoadedApp;
import android.atl.ATLLoadedAppManager;
import android.atl.ATLPaths;
import android.bluetooth.BluetoothManager;
import android.companion.CompanionDeviceManager;
import android.content.*;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageParser;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraManager;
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
import android.os.*;
import android.os.storage.StorageManager;
import android.telephony.TelephonyManager;
import android.util.Log;
import android.util.Slog;
import android.view.Display;
import android.view.LayoutInflater;
import android.view.WindowManager;
import android.view.WindowManagerImpl;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.CaptioningManager;
import android.view.inputmethod.InputMethodManager;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;

public final class ContextImpl extends Context {
	private static final int ATL_FLAG_NO_CODE = 0x00000001;
	private static final int ATL_FLAG_RESTRICTED = 0x00000002;
	private static final int ATL_FLAG_PROTECTED_STORAGE = 0x00000004;
	private final static String TAG = "ContextImpl";
	private final Resources resources;
	private final ATLLoadedApp atl_loaded_app;
	/**
	 * While not being part of the official Android API, some applications use it to reset/reload the theme in the context.
	 */
	@UnsupportedAppUsage
	private Resources.Theme mTheme;
	/**
	 * While not being part of the official Android API, some application use it to get the theme resource ID.
	 */
	@UnsupportedAppUsage
	private int mThemeResource;

	private final LayoutInflater layout_inflater = new LayoutInflater(this);
	private final JobScheduler job_scheduler = new JobScheduler(this);

	private final int atl_flags;

	public ContextImpl(Resources resources, ATLLoadedApp loadedApp, Resources.Theme theme) {
		this(resources, loadedApp, 0, 0);
		getTheme().setTo(theme);
	}

	private ContextImpl(Resources resources, ATLLoadedApp loadedApp, Resources.Theme theme, int flags) {
		this(resources, loadedApp, 0, flags);
		getTheme().setTo(theme);
	}

	public ContextImpl(Resources resources, ATLLoadedApp loadedApp, int themeResource) {
		this(resources, loadedApp, themeResource, 0);
	}

	private ContextImpl(Resources resources, ATLLoadedApp loadedApp, int themeResource, int flags) {
		this.resources = resources;
		this.atl_loaded_app = loadedApp;
		mThemeResource = themeResource;
		this.atl_flags = flags;
	}

	@Nullable
	private ATLLoadedApp atl_get_intent_target(Intent intent) {
		ATLLoadedApp targetApp;
		String targetPackage = intent.getComponent() != null ? intent.getComponent().getPackageName() : null;
		if (targetPackage != null || (targetPackage = intent.getPackage()) != null) {
			if (targetPackage.equals(this.atl_loaded_app.pkg.packageName)) {
				targetApp = this.atl_loaded_app;
			} else {
				targetApp = ATLLoadedAppManager.getAppFromPackageName(targetPackage);
			}
		} else {
			targetApp = this.atl_loaded_app;
		}
		return targetApp;
	}

	@Override
	public ApplicationInfo getApplicationInfo() {
		return atl_loaded_app.pkg.applicationInfo;
	}

	@Override
	public void setTheme(int resId) {
		mThemeResource = resId;
		if (mTheme != null) {
			mTheme.applyStyle(resId, true);
		}
	}

	@Override
	public boolean isRestricted() {
		return (this.atl_flags & ATL_FLAG_RESTRICTED) != 0;
	}

	@Override
	public boolean stopService(Intent intent) {
		ATLLoadedApp targetApp = this.atl_get_intent_target(intent);
		if (targetApp == null) {
			return false;
		}
		return targetApp.stopService(intent);
	}

	@Override
	public Resources.Theme getTheme() {
		if (mTheme == null) {
			mTheme = resources.newTheme();
			if (mThemeResource != 0) {
				mTheme.applyStyle(mThemeResource, true);
			}
		}
		return mTheme;
	}

	@Override
	public Object getSystemService(String name) {
		switch (name) {
			case "window":
				return new WindowManagerImpl();
			case "clipboard":
				return new ClipboardManager();
			case "sensor":
				return new SensorManager();
			case "connectivity":
				return new ConnectivityManager();
			case "keyguard":
				return new KeyguardManager();
			case "biometric":
				return new android.hardware.biometrics.BiometricManager();
			case "phone":
				return new TelephonyManager();
			case "telecom":
				return new android.telecom.TelecomManager();
			case "shortcut":
				return new android.content.pm.ShortcutManager();
			case "media_session":
				return new android.media.session.MediaSessionManager();
			case "print":
				return new android.print.PrintManager();
			case "autofill":
				return new android.view.autofill.AutofillManager();
			case "media_projection":
				return new android.media.projection.MediaProjectionManager();
			case "telephony_subscription_service":
				return new android.telephony.SubscriptionManager();
			case "audio":
				return new AudioManager();
			case "activity":
				return new ActivityManager();
			case "account":
				return AccountManager.get(this);
			case "usb":
				return new UsbManager();
			case "midi":
				return new android.media.midi.MidiManager();
			case "vibrator":
				return (vibrator != null) ? vibrator : (vibrator = new Vibrator());
			case "vibrator_manager":
				return new VibratorManager();
			case "power":
				return new PowerManager();
			case "display":
				return new DisplayManager();
			case "media_router":
				return new MediaRouter();
			case "notification":
				return new NotificationManager();
			case "alarm":
				return new AlarmManager();
			case "input":
				return new InputManager();
			case "location":
				return new LocationManager();
			case "uimode":
				return new UiModeManager();
			case "input_method":
				return new InputMethodManager(this);
			case "accessibility":
				return new AccessibilityManager();
			case "layout_inflater":
				return layout_inflater;
			case "wifi":
				return new WifiManager();
			case "bluetooth":
				return new BluetoothManager();
			case "nfc":
				return new android.nfc.NfcManager();
			case "companiondevice":
				return new CompanionDeviceManager();
			case "jobscheduler":
				return job_scheduler;
			case "appops":
				return new AppOpsManager();
			case "user":
				return new UserManager();
			case "captioning":
				return new CaptioningManager();
			case "statusbar":
				return new StatusBarManager();
			case "camera":
				return new CameraManager();
			case "color_display":
				return new ColorDisplayManager();
			case "search":
				return new SearchManager();
			case "storage":
				return new StorageManager();
			case "usagestats":
				return new UsageStatsManager();
			case "storagestats":
				return new StorageStatsManager();
			case "batterymanager":
				return new BatteryManager();
			case "download":
				return new DownloadManager(this);
			case "device_policy":
				/* Only where there is a camera. CameraX (camera2.pipe) asks it first; with an
				 * answer its initialisation goes on and never ends with an empty camera list,
				 * and an app that waits for it on the main thread freezes. Without the service
				 * the initialisation fails at once and the app goes on without a camera. */
				return android.hardware.camera2.AtlCameras.any() ? new android.app.admin.DevicePolicyManager() : null;
			case "restrictions":
				return new RestrictionsManager();
			case "textservices":
				return new android.view.textservice.TextServicesManager();
			case "performance_hint":
				return new android.os.PerformanceHintManager();
			case "locale":
				return new LocaleManager();
			case "role":
				return new android.app.role.RoleManager();
			case "domain_verification":
				return new android.content.pm.verify.domain.DomainVerificationManager();
			default:
				Slog.e(TAG, "!!!!!!! getSystemService: case >" + name + "< is not implemented yet");
				return null;
		}
	}

	@Override
	public Object getSystemService(Class<?> serviceClass) throws InstantiationException, IllegalAccessException, InvocationTargetException {
		if (serviceClass == LayoutInflater.class)
			return layout_inflater;
		if (serviceClass == JobScheduler.class)
			return job_scheduler;
		if (serviceClass == WindowManager.class)
			return new WindowManagerImpl();
		return serviceClass.getConstructors()[0].newInstance();
	}

	@Override
	public Resources getResources() {
		return resources;
	}

	@Override
	public ClassLoader getClassLoader() {
		if ((this.atl_flags & ATL_FLAG_NO_CODE) != 0) {
			return null;
		}
		return this.atl_loaded_app.class_loader;
	}

	/*
	 * Cloud Messaging intents and services of com.google.android.gms that ATL does not run in the
	 * app's process go to an external Google Play services over D-Bus, which talks to Google's
	 * servers and may be started by D-Bus for the call. Without the app's consent
	 * (atl.google-services) or without such a service, drop them; registrations get
	 * SERVICE_NOT_AVAILABLE at once, as Google Play services answers when it cannot reach Google.
	 * Returns true if the intent was dropped.
	 */
	private boolean googleServiceUnavailable(Intent intent) {
		String action = intent.getAction();
		String pkg = intent.getPackage();
		if (pkg == null && intent.getComponent() != null)
			pkg = intent.getComponent().getPackageName();
		if (!(action != null && action.startsWith("com.google.android.c2dm")) && !"com.google.android.gms".equals(pkg))
			return false;
		boolean allowed = checkSelfPermission(android.atl.ATLToggles.GOOGLE_SERVICES_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED;
		if (allowed && nativeHasDBusName("com.google.android.gms"))
			return false;
		Slog.w(TAG, action + " to Google Play services: " + (allowed ? "none on the session bus" : "no consent for Google services") + ", dropped");
		if (!"com.google.android.c2dm.intent.REGISTER".equals(action) && !"com.google.android.c2dm.intent.UNREGISTER".equals(action))
			return true;
		String error = "SERVICE_NOT_AVAILABLE";
		String kid = intent.getStringExtra("kid"); // request id of the old InstanceID protocol, "|ID|<n>|"
		if (kid != null && kid.startsWith("|ID|"))
			error = kid + error;
		final Intent response = new Intent("com.google.android.c2dm.intent.REGISTRATION");
		response.setPackage(getPackageName());
		response.putExtra("error", error);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				sendBroadcast(response);
			}
		});
		return true;
	}

	public ComponentName startService(Intent intent) {
		// One way Messenger interface for GCM. Request per intent and response per Messenger.
		// Wrap the response part in a BroadcastReceiver for compatibility with our gcm_service
		if ("com.google.android.c2dm.intent.REGISTER".equals(intent.getAction()) && intent.getParcelableExtra("google.messenger") instanceof Messenger) {
			final Messenger messenger = (Messenger)intent.getParcelableExtra("google.messenger");
			this.registerReceiver(new BroadcastReceiver() {
				@Override
				public void onReceive(Context context, Intent resultIntent) {
					unregisterReceiver(this); // one reply per request
					try {
						messenger.send(Message.obtain(null, 0, resultIntent));
					} catch (RemoteException e) {
						e.printStackTrace();
					}
				}
			}, new IntentFilter("com.google.android.c2dm.intent.REGISTRATION"));
		}
		ATLLoadedApp targetApp = this.atl_get_intent_target(intent);
		// Cloud Messaging (c2dm) intents should always be started using DBus. Delivering them to the in process gstub is pointless
		if (targetApp == null || (intent.getAction() != null && intent.getAction().startsWith("com.google.android.c2dm"))) {
			// External package. Try to start using DBus Action
			// also for intents with only a component, which get their answer there
			if (googleServiceUnavailable(intent))
				return null;
			if (intent.getPackage() != null)
				nativeStartExternalService(intent);
			return null;
		}
		return targetApp.startOrBindService(intent, null);
	}

	@Override
	public boolean bindService(Intent intent, ServiceConnection serviceConnection, int flags) {
		// Two way Messenger interface for GCM. Request and response are send over Messenger.
		// Wrap it on top of the old intent interface for compatibility with our gcm_service
		if ("com.google.android.c2dm.intent.REGISTER".equals(intent.getAction())) {
			Messenger requestMessenger = new Messenger(new Handler(Looper.getMainLooper()) {
				@Override
				public void handleMessage(Message requestMessage) {
					int request_id = requestMessage.arg1;
					Messenger responseMessenger = requestMessage.replyTo;
					registerReceiver(new BroadcastReceiver() {
						@Override
						public void onReceive(Context context, Intent responseIntent) {
							unregisterReceiver(this); // one reply per request
							try {
								// map response Intent to Message
								Message responseMessage = Message.obtain(null, 0, request_id, 0);
								Bundle data = new Bundle();
								data.putBundle("data", responseIntent.getExtras());
								responseMessage.setData(data);
								responseMessenger.send(responseMessage);
							} catch (RemoteException e) {
								e.printStackTrace();
							}
						}
					}, new IntentFilter("com.google.android.c2dm.intent.REGISTRATION"));
					// map request Message to Intent
					Intent requestIntent = new Intent("com.google.android.c2dm.intent.REGISTER");
					requestIntent.setPackage("com.google.android.gms");
					requestIntent.replaceExtras(requestMessage.getData().getBundle("data"));
					if (!googleServiceUnavailable(requestIntent))
						nativeStartExternalService(requestIntent);
				}
			});
			serviceConnection.onServiceConnected(intent.getComponent(), requestMessenger.getBinder());
			return true;
		}
		ATLLoadedApp targetApp = this.atl_get_intent_target(intent);
		if (targetApp == null) {
			return false;
		}
		return targetApp.startOrBindService(intent, serviceConnection) != null;
	}

	/* a layer in the app window like every dialog: phoc would show a window of its own over the accent colour */
	private void showShareDialog(final String text, final ParcelFileDescriptor fd, final Uri stream, final String type) {
		final int fd_int = fd != null ? fd.getFd() : -1;
		final String name = fd != null ? stream.getLastPathSegment() : null;
		/* no XDG share portal yet: what the desktop offers for a file instead of Android's share targets */
		final java.util.ArrayList<String> actions = new java.util.ArrayList<>();
		if (fd != null) {
			actions.add("Save…");
			actions.add("Open with…");
		}
		actions.add("Copy");
		actions.add("Email");
		final boolean[] keepOpen = {false};
		AlertDialog dialog = new AlertDialog.Builder(this)
		    .setTitle(name != null ? "Share " + name : "Share")
		    .setItems(actions.toArray(new CharSequence[0]), new DialogInterface.OnClickListener() {
			    @Override
			    public void onClick(DialogInterface d, int which) {
				    switch (actions.get(which)) {
					    case "Save…":
						    saveSharedFile(stream, name, type);
						    break;
					    case "Open with…":
						    keepOpen[0] = true; // the portal call below takes the descriptor and closes it
						    nativeShareOpenWith(fd.detachFd());
						    break;
					    case "Copy":
						    nativeShareCopy(text, fd_int);
						    break;
					    case "Email":
						    nativeShareEmail(text, fd_int);
						    break;
				    }
			    }
		    })
		    .setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
			    @Override
			    public void onClick(DialogInterface d, int which) {}
		    })
		    .create();
		dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
			@Override
			public void onDismiss(DialogInterface d) {
				if (fd != null && !keepOpen[0]) {
					try {
						fd.close();
					} catch (IOException e) {
						e.printStackTrace();
					}
				}
			}
		});
		dialog.show();
	}

	/* the shared file copied to a place the user picks */
	private void saveSharedFile(final Uri stream, final String name, final String type) {
		new Thread(new Runnable() {
			@Override
			public void run() {
				String path = android.atl.ATLSaveDialog.choosePath(name, type, type != null && type.startsWith("image/") ? "Pictures" : null);
				if (path == null)
					return;
				try (java.io.InputStream in = getContentResolver().openInputStream(stream);
				     java.io.OutputStream out = new java.io.FileOutputStream(path)) {
					byte[] buffer = new byte[65536];
					int n;
					while ((n = in.read(buffer)) > 0)
						out.write(buffer, 0, n);
				} catch (IOException | NullPointerException e) {
					Slog.w(TAG, "share: could not save " + stream + " to " + path + ": " + e);
				}
			}
		}, "ATL share save").start();
	}

	@Override
	public void startActivity(Intent intent) {
		Slog.i(TAG, "startActivity(" + intent + ") called");
		if (intent.getAction() != null && intent.getAction().equals("android.intent.action.CHOOSER")) {
			intent = (Intent)intent.getExtras().get("android.intent.extra.INTENT");
		}

		String className = null;
		if (intent.getComponent() != null) {
			className = intent.getComponent().getClassName();
		} else {
			if (intent.getAction() != null && intent.getAction().equals("android.intent.action.SEND")) {
				Slog.i(TAG, "sharing intent via composeMail: " + intent);
				String text = intent.getStringExtra("android.intent.extra.TEXT");
				ParcelFileDescriptor fd = null;
				if (intent.hasExtra(Intent.EXTRA_STREAM)) {
					try {
						fd = getContentResolver().openFileDescriptor((Uri)intent.getParcelableExtra(Intent.EXTRA_STREAM), "r");
					} catch (FileNotFoundException e) {
						e.printStackTrace();
					}
				}
				final ParcelFileDescriptor fd_final = fd;
				final Uri stream = (Uri)intent.getParcelableExtra(Intent.EXTRA_STREAM);
				final String type = intent.getType();
				Runnable runnable = new Runnable() {
					@Override
					public void run() {
						showShareDialog(text, fd_final, stream, type);
					}
				};
				if (Looper.myLooper() == Looper.getMainLooper()) {
					runnable.run();
				} else {
					new Handler(Looper.getMainLooper()).post(runnable);
				}
				return;
			} else if ((Intent.ACTION_DELETE.equals(intent.getAction()) || Intent.ACTION_UNINSTALL_PACKAGE.equals(intent.getAction()))
			           && intent.getData() != null && "package".equals(intent.getData().getScheme())) {
				// asks on the same page as the launcher's Uninstall action; the store hears of it from PackageInstaller's watcher
				String packageName = intent.getData().getSchemeSpecificPart();
				PackageInstaller.refreshInstalled(false);
				if (ATLPaths.in_flatpak && new File(ATLPaths.installed_apks_dir, packageName + ".apk").isFile()) {
					Slog.i(TAG, "startActivity: uninstalling " + packageName + " through the installer service");
					new Thread(new Runnable() {
						@Override
						public void run() {
							new PackageInstaller().uninstall(packageName, null);
						}
					}).start();
				} else if (new File(ATLPaths.installed_apks_dir, packageName + ".apk").isFile()) {
					Slog.i(TAG, "startActivity: uninstalling " + packageName + " through its desktop entry");
					PackageInstaller.watchInstalledApks();
					nativeLaunchDesktopApp(packageName + ".desktop", "uninstall");
				} else {
					Slog.w(TAG, "startActivity: can't uninstall " + packageName + ", it is not an installed APK");
				}
				return;
			} else if (android.atl.ATLCaptioningSettings.ACTION.equals(intent.getAction())) {
				// the Settings app's screen on Android, here dialogs over the app
				new Handler(Looper.getMainLooper()).post(new Runnable() {
					@Override
					public void run() {
						android.atl.ATLCaptioningSettings.show(ContextImpl.this, null);
					}
				});
				return;
			} else if (intent.getData() != null) {
				Slog.i(TAG, "starting extern activity with intent: " + intent);
				if (intent.getData().getScheme().equals("content")) {
					try (ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(intent.getData(), "r")) {
						if (fd != null) {
							nativeOpenFile(fd.getFd());
							return;
						}
					} catch (IOException e) {
						e.printStackTrace();
					}
				}
				Activity.nativeOpenURI(String.valueOf(intent.getData()));
				return;
			}
			for (PackageParser.Activity activity : this.atl_loaded_app.pkg.activities) {
				for (PackageParser.IntentInfo intentInfo : activity.intents) {
					if (intentInfo.matchAction(intent.getAction())) {
						className = activity.className;
						break;
					}
				}
			}
		}
		if (className == null) {
			Slog.w(TAG, "startActivity: intent could not be handled.");
			return;
		}
		if (intent.getComponent() != null && !intent.getComponent().getPackageName().equals(atl_loaded_app.pkg.packageName)
		    && Intent.ACTION_MAIN.equals(intent.getAction())) {
			// another installed app runs in its own process: start it through the launcher --install created
			String packageName = intent.getComponent().getPackageName();
			PackageInstaller.refreshInstalled(false);
			if (ATLPaths.in_flatpak && new File(ATLPaths.installed_apks_dir, packageName + ".apk").isFile()) {
				Slog.i(TAG, "startActivity: launching " + packageName + " through the installer service");
				PackageInstaller.nativeLaunchThroughService(packageName, null);
				return;
			} else if (new File(ATLPaths.installed_apks_dir, packageName + ".apk").isFile()) {
				Slog.i(TAG, "startActivity: launching " + packageName + " through its desktop entry");
				nativeLaunchDesktopApp(packageName + ".desktop", null);
				return;
			}
		}
		final String className_ = className;
		final Intent intent_ = intent;
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					if ((intent_.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0 && intent_.getComponent() != null) {
						boolean found = Activity.nativeResumeActivity(
						    ContextImpl.this.atl_loaded_app.loadClass(intent_.getComponent().getClassName())
							.asSubclass(Activity.class),
						    intent_);
						if (found)
							return;
					}
					Activity activity = Activity.internalCreateActivity(
					    className_, ContextImpl.this.atl_loaded_app.getNativeWindow(), intent_);
					Activity.nativeStartActivity(activity);
				} catch (Exception e) {
					e.printStackTrace();
				}
			}
		});
	}

	@Override
	public Context createPackageContext(String packageName, int flags) {
		if (packageName.equals(atl_loaded_app.pkg.packageName)) {
			return this;
		}
		ATLLoadedApp primaryApplication = ATLLoadedApp.getPrimaryApplication();
		if (primaryApplication.pkg.packageName.equals(packageName)) {
			return primaryApplication.getApplication();
		}
		if (packageName.equals("android")) {
			// Shortcut for system application
			ATLLoadedApp system = ATLLoadedApp.getSystemApplication();
			return new ContextImpl(Resources.getSystem(), system,
			                       Resources.selectDefaultTheme(0, Build.VERSION.SDK_INT));
		}
		ATLLoadedApp loadedApplication = ATLLoadedAppManager.getAppFromPackageName(packageName);
		if (loadedApplication != null) {
			int atl_flags = 0;
			if ((flags & Context.CONTEXT_INCLUDE_CODE) == 0) {
				atl_flags |= ATL_FLAG_NO_CODE;
			}
			if ((flags & Context.CONTEXT_RESTRICTED) != 0) {
				atl_flags |= ATL_FLAG_RESTRICTED;
			}
			return new ContextImpl(loadedApplication.createDefaultResources(),
			                       loadedApplication, loadedApplication.pkg.applicationInfo.theme,
			                       atl_flags);
		}
		// Return the application context as a fallback
		Log.e(TAG, "!!!!!!! createPackageContext: case >" + packageName + "< is not implemented yet");
		return primaryApplication.getApplication();
	}

	@Override
	public Context createConfigurationContext(Configuration config_override) {
		Configuration config = new Configuration();
		config.setTo(getResources().getConfiguration());
		if (config_override != null)
			config.updateFrom(config_override);
		return this.atl_loaded_app.createContext(null, config, getTheme());
	}

	@Override
	public Context createDisplayContext(Display display) {
		return new ContextImpl(getResources(), this.atl_loaded_app, getTheme(), this.atl_flags);
	}

	@Override
	public boolean isDeviceProtectedStorage() {
		return (this.atl_flags & ATL_FLAG_PROTECTED_STORAGE) != 0;
	}

	@Override
	public Context createDeviceProtectedStorageContext() {
		return new ContextImpl(getResources(), this.atl_loaded_app, getTheme(),
		                       this.atl_flags | ATL_FLAG_PROTECTED_STORAGE);
	}

	@Override
	public int getThemeResId() {
		return mThemeResource;
	}

	@Override
	public ATLLoadedApp get_atl_loaded_app() {
		return atl_loaded_app;
	}
}
