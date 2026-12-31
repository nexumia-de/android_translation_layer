package android.content.pm.verify.domain;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;

/* API 31 */
public final class DomainVerificationUserState {
	public static final int DOMAIN_STATE_NONE = 0;
	public static final int DOMAIN_STATE_SELECTED = 1;
	public static final int DOMAIN_STATE_VERIFIED = 2;

	private final String packageName;

	DomainVerificationUserState(String packageName) {
		this.packageName = packageName;
	}

	public String getPackageName() {
		return packageName;
	}

	public android.os.UserHandle getUser() {
		return android.os.Process.myUserHandle();
	}

	public boolean isLinkHandlingAllowed() {
		return true;
	}

	public Map<String, Integer> getHostToStateMap() {
		return Collections.emptyMap();
	}

	public UUID getIdentifier() {
		return new UUID(0, 0);
	}
}
