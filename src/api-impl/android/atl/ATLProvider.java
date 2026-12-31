package android.atl;

import android.app.Application;
import android.content.ContentProvider;
import android.content.pm.PackageParser;
import android.util.Slog;
import java.util.Objects;

public final class ATLProvider {
	private static final String TAG = "ATLProvider";
	private final ATLLoadedApp atlLoadedApp;
	private final PackageParser.Provider provider;
	private ContentProvider contentProvider;
	private boolean triedLoading;

	public ATLProvider(ATLLoadedApp atlLoadedApp, PackageParser.Provider provider) {
		Objects.requireNonNull(atlLoadedApp);
		Objects.requireNonNull(provider);
		this.atlLoadedApp = atlLoadedApp;
		this.provider = provider;
		this.triedLoading = false;
	}

	public ATLProvider(ContentProvider contentProvider) {
		Objects.requireNonNull(contentProvider);
		this.atlLoadedApp = null;
		this.provider = null;
		this.contentProvider = contentProvider;
		this.triedLoading = true;
	}

	public ContentProvider getContentProvider() {
		if (this.triedLoading) {
			return this.contentProvider;
		}
		this.triedLoading = true;
		ContentProvider contentProvider = null;
		Slog.i(TAG, "Loading content provider " + this.provider.info.authority + "(" + this.provider.className + ")");
		try {
			/* first the application, as on Android: a component factory may take providers from it */
			Application application = this.atlLoadedApp.getApplication();
			contentProvider = this.atlLoadedApp.getComponentFactory().instantiateProvider(this.atlLoadedApp.class_loader, this.provider.className);
			contentProvider.attachInfo(application, this.provider.info);
			contentProvider.onCreate();
			this.contentProvider = contentProvider;
		} catch (Throwable t) {
			// Catch all errors when loading a content provider to help the application boot up.
			Slog.e(TAG, "Failed to load content provider " + this.provider.info.authority, t);
		}
		return contentProvider;
	}
}
