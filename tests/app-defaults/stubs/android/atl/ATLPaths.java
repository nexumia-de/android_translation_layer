package android.atl;

import java.io.File;

/* stand-in for the test of AppDefaults on a plain JVM */
public class ATLPaths {
	public static final File api_impl_jar = new File(System.getProperty("test.dir"), "api-impl.jar");
}
