package android.app;

import android.content.BroadcastReceiver;
import android.content.ContentProvider;
import android.content.Intent;
import android.content.pm.ApplicationInfo;

/*
 * Creates the components of an app. An app names its own subclass in its manifest
 * (android:appComponentFactory), e.g. to pass constructor arguments to its activities;
 * ATLLoadedApp.getComponentFactory returns it.
 */
public class AppComponentFactory {
	/** @hide for apps without a factory of their own */
	public static final AppComponentFactory DEFAULT = new AppComponentFactory();

	/* ATL does not call this one: the class loader exists before the manifest is parsed */
	public ClassLoader instantiateClassLoader(ClassLoader cl, ApplicationInfo aInfo) {
		return cl;
	}

	public Application instantiateApplication(ClassLoader cl, String className) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
		return (Application)create(cl, className);
	}

	public Activity instantiateActivity(ClassLoader cl, String className, Intent intent) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
		return (Activity)create(cl, className);
	}

	public BroadcastReceiver instantiateReceiver(ClassLoader cl, String className, Intent intent) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
		return (BroadcastReceiver)create(cl, className);
	}

	public Service instantiateService(ClassLoader cl, String className, Intent intent) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
		return (Service)create(cl, className);
	}

	public ContentProvider instantiateProvider(ClassLoader cl, String className) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
		return (ContentProvider)create(cl, className);
	}

	/* not cl.loadClass: cl is null for the framework's own package */
	private static Object create(ClassLoader cl, String className) throws InstantiationException, IllegalAccessException, ClassNotFoundException {
		return Class.forName(className, false, cl).newInstance();
	}
}
