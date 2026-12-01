package android.atl;

import java.io.File;

public final class ATLPaths {
	public static final File app_data_dir_base;
	public static final File installed_apks_dir;
	public static final File api_impl_jar;
	public static final File gstub_jar;
	public static final File ghax_jar;
	/* microG's Google Maps on MapLibre for the fake GMS package (flatpak/gms-maps): <prefix>/lib/atl-gms-maps,
	 * or ATL_GMS_MAPS_APK */
	public static final File gms_maps_apk;
	/* inside an app's own Flatpak: installed apps come from the host's installer service */
	public static final boolean in_flatpak = new File("/.flatpak-info").isFile();

	static {
		// The main executable set api-impl.jar as the first element of "java.class.path"
		String cp = System.getProperty("java.class.path");
		api_impl_jar = new File(cp.substring(0, cp.indexOf(':'))).getAbsoluteFile();
		// additional .jar files are always next to api-impl.jar both when installed and when running from builddir
		File extraJarsDirectory = ATLPaths.api_impl_jar.getParentFile();
		gstub_jar = new File(extraJarsDirectory, "gstub.jar");
		ghax_jar = new File(extraJarsDirectory, "ghax.jar");
		String mapsApk = System.getenv("ATL_GMS_MAPS_APK");
		gms_maps_apk = mapsApk != null && !mapsApk.isEmpty() ? new File(mapsApk)
		    : new File(extraJarsDirectory, "../../../atl-gms-maps/atl-gms-maps.apk");
		// Mirror how main.c calculates app_data_dir_base
		String ANDROID_APP_DATA_DIR = System.getenv("ANDROID_APP_DATA_DIR");
		if (ANDROID_APP_DATA_DIR != null && !ANDROID_APP_DATA_DIR.isEmpty()) {
			app_data_dir_base = new File(ANDROID_APP_DATA_DIR).getAbsoluteFile();
		} else {
			// Mirror g_get_user_data_dir(); behavior
			String user_data_dir = System.getenv("XDG_DATA_HOME");
			if (user_data_dir == null || user_data_dir.isEmpty()) {
				user_data_dir = System.getenv("HOME") + "/.local/share";
			}
			app_data_dir_base = new File(user_data_dir + "/android_translation_layer").getAbsoluteFile();
		}
		// in a Flatpak links to the apks the installer service handed over, see PackageInstaller.refreshInstalled
		installed_apks_dir = new File(app_data_dir_base, in_flatpak ? "_installed_apks_view_" : "_installed_apks_");
	}
}
