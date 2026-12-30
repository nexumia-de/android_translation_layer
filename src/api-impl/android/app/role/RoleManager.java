package android.app.role;

import android.content.Intent;

/* API 29: ATL has no roles (default browser, assistant, dialer...), none is available */
public final class RoleManager {
	public static final String ROLE_ASSISTANT = "android.app.role.ASSISTANT";
	public static final String ROLE_BROWSER = "android.app.role.BROWSER";
	public static final String ROLE_CALL_REDIRECTION = "android.app.role.CALL_REDIRECTION";
	public static final String ROLE_CALL_SCREENING = "android.app.role.CALL_SCREENING";
	public static final String ROLE_DIALER = "android.app.role.DIALER";
	public static final String ROLE_EMERGENCY = "android.app.role.EMERGENCY";
	public static final String ROLE_HOME = "android.app.role.HOME";
	public static final String ROLE_NOTES = "android.app.role.NOTES";
	public static final String ROLE_SMS = "android.app.role.SMS";
	public static final String ROLE_WALLET = "android.app.role.WALLET";

	public boolean isRoleAvailable(String roleName) {
		return false;
	}

	public boolean isRoleHeld(String roleName) {
		return false;
	}

	public Intent createRequestRoleIntent(String roleName) {
		return new Intent("android.app.role.action.REQUEST_ROLE").putExtra("android.app.role.extra.ROLE_NAME", roleName);
	}
}
