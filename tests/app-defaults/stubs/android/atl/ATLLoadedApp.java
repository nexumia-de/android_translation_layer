package android.atl;

/* stand-in for the test of AppDefaults on a plain JVM */
public class ATLLoadedApp {
	static String primaryPackageName() {
		return System.getProperty("test.package");
	}
}
