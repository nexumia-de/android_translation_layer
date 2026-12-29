package android.app;

public class AppOpsManager {

	public static String permissionToOp(String permission) {
		return permission;
	}

	public int noteProxyOpNoThrow(String op, String pkg) {
		return 0;
	}

	public int checkOpNoThrow(String op, int uid, String packageName) {
		return 0; // MODE_ALLOWED
	}

	/* throws SecurityException when the package does not belong to the uid; an ATL process holds one app */
	public void checkPackage(int uid, String packageName) {}

	public interface OnOpChangedListener {
		void onOpChanged(String op, String packageName);
	}

	public int unsafeCheckOpNoThrow(String op, int uid, String packageName) {
		return checkOpNoThrow(op, uid, packageName);
	}

	public int unsafeCheckOpRawNoThrow(String op, int uid, String packageName) {
		return checkOpNoThrow(op, uid, packageName);
	}
}
