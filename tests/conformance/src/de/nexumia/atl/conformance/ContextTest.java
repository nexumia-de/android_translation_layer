package de.nexumia.atl.conformance;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.test.AndroidTestCase;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** What an app gets from its Context. */
public class ContextTest extends AndroidTestCase {
	public void testPackage() throws Exception {
		assertEquals("de.nexumia.atl.conformance", getContext().getPackageName());
		PackageManager pm = getContext().getPackageManager();
		PackageInfo info = pm.getPackageInfo(getContext().getPackageName(), 0);
		assertEquals("1.0", info.versionName);
		assertEquals(1, info.versionCode);
		try {
			pm.getPackageInfo("does.not.exist.anywhere", 0);
			fail("no NameNotFoundException");
		} catch (PackageManager.NameNotFoundException expected) {
		}
	}

	/* What an app store checks of a package before it offers an update (Aurora Store) */
	public void testPackageKind() throws Exception {
		assertFalse(Process.isApplicationUid(0));
		assertFalse(Process.isApplicationUid(Process.SYSTEM_UID));
		assertFalse(Process.isApplicationUid(-1));
		assertTrue(Process.isApplicationUid(Process.FIRST_APPLICATION_UID));
		assertTrue(Process.isApplicationUid(Process.LAST_APPLICATION_UID));
		assertFalse(Process.isApplicationUid(Process.LAST_APPLICATION_UID + 1));
		assertTrue(Process.isApplicationUid(1000000 + Process.FIRST_APPLICATION_UID)); // user 10
		PackageInfo info = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0);
		assertFalse(info.isApex);
		assertFalse(info.applicationInfo.isResourceOverlay());
	}

	/* read by the bot protection of DB Navigator 26.23 at start */
	public void testAppComponentFactory() throws Exception {
		ApplicationInfo info = getContext().getPackageManager().getApplicationInfo(getContext().getPackageName(), 0);
		assertEquals("de.nexumia.atl.conformance.TestComponentFactory", info.appComponentFactory);
		assertEquals(info.appComponentFactory, new ApplicationInfo(info).appComponentFactory);
	}

	public void testSigningInfo() throws Exception {
		PackageManager pm = getContext().getPackageManager();
		String name = getContext().getPackageName();
		SigningInfo signing = pm.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo;
		assertFalse(signing.hasMultipleSigners());
		assertFalse(signing.hasPastSigningCertificates());
		Signature[] signers = signing.getApkContentsSigners();
		assertEquals(1, signers.length);
		assertTrue(Arrays.equals(signers, signing.getSigningCertificateHistory()));
		assertTrue(Arrays.equals(signers, pm.getPackageInfo(name, PackageManager.GET_SIGNATURES).signatures));
	}

	/* No android:extractNativeLibs in the manifest: Android extracts and sets the flag (bit 28
	 * since API 23). Loaders such as Qt's read it to decide where the app's .so files are. */
	public void testExtractNativeLibsFlag() {
		assertEquals(1 << 28, ApplicationInfo.FLAG_EXTRACT_NATIVE_LIBS);
		ApplicationInfo info = getContext().getApplicationInfo();
		assertTrue((info.flags & ApplicationInfo.FLAG_EXTRACT_NATIVE_LIBS) != 0);
		assertNotNull(info.nativeLibraryDir);
	}

	public void testSharedPreferences() {
		SharedPreferences prefs = getContext().getSharedPreferences("conformance", 0);
		prefs.edit().clear().commit();
		assertFalse(prefs.contains("k"));
		assertTrue(prefs.edit().putString("k", "v").putInt("n", 3).putBoolean("b", true).commit());
		assertEquals("v", prefs.getString("k", null));
		assertEquals(3, prefs.getInt("n", 0));
		assertTrue(prefs.getBoolean("b", false));
		assertEquals(3, prefs.getAll().size());
		prefs.edit().remove("k").apply();
		assertEquals("gone", prefs.getString("k", "gone"));
		// a second handle of the same name sees the same data
		assertEquals(3, getContext().getSharedPreferences("conformance", 0).getInt("n", 0));
	}

	public void testFiles() throws Exception {
		File dir = getContext().getFilesDir();
		assertTrue(dir.isDirectory());
		FileOutputStream out = getContext().openFileOutput("conformance.txt", 0);
		out.write("abc".getBytes());
		out.close();
		assertEquals(3, new File(dir, "conformance.txt").length());
		assertTrue(Arrays.asList(getContext().fileList()).contains("conformance.txt"));
		out = getContext().openFileOutput("conformance.txt", Context.MODE_APPEND);
		out.write("de".getBytes());
		out.close();
		assertEquals(5, new File(dir, "conformance.txt").length());
		assertTrue(getContext().deleteFile("conformance.txt"));
		assertNotNull(getContext().getCacheDir());
	}

	public void testDimensions() {
		DisplayMetrics metrics = getContext().getResources().getDisplayMetrics();
		assertTrue(metrics.density > 0);
		assertEquals(2 * metrics.density, TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 2, metrics), 0.001f);
		assertEquals(7f, TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_PX, 7, metrics), 0);
	}

	public void testHandlerOrder() throws Exception {
		HandlerThread thread = new HandlerThread("conformance");
		thread.start();
		Handler handler = new Handler(thread.getLooper());
		final List<String> order = new ArrayList<>();
		final CountDownLatch done = new CountDownLatch(3);
		handler.postDelayed(new Runnable() {
			public void run() {
				order.add("delayed");
				done.countDown();
			}
		}, 100);
		handler.post(new Runnable() {
			public void run() {
				order.add("first");
				done.countDown();
			}
		});
		handler.post(new Runnable() {
			public void run() {
				order.add("second");
				done.countDown();
			}
		});
		assertTrue(done.await(5, TimeUnit.SECONDS));
		assertEquals(Arrays.asList("first", "second", "delayed"), order);
		thread.quit();
	}
}
