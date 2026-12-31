package android.content.pm.verify.domain;

/* API 31: ATL verifies no app links; an app's links are allowed and none of its domains is verified */
public final class DomainVerificationManager {
	public DomainVerificationUserState getDomainVerificationUserState(String packageName) {
		return new DomainVerificationUserState(packageName);
	}
}
