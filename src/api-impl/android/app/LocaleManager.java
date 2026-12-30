package android.app;

import android.os.LocaleList;
import android.util.Slog;

/* API 33. An app's own language in ATL is set on its App info page (ATL_APP_LANGUAGE), which
 * takes the place of the system's language: here the app has no language of its own */
public class LocaleManager {
	private static final String TAG = "LocaleManager";

	public LocaleList getApplicationLocales() {
		return LocaleList.getEmptyLocaleList();
	}

	public void setApplicationLocales(LocaleList locales) {
		Slog.w(TAG, "setApplicationLocales(" + locales + ") is not supported; the app's language is set on its App info page");
	}

	public LocaleList getSystemLocales() {
		return LocaleList.getDefault();
	}
}
