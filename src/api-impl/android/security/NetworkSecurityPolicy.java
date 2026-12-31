package android.security;

/* ATL reads no network security configuration: cleartext traffic is
 * allowed, which is Android's default up to API 27 */
public class NetworkSecurityPolicy {
	private static final NetworkSecurityPolicy INSTANCE = new NetworkSecurityPolicy();

	private NetworkSecurityPolicy() {}

	public static NetworkSecurityPolicy getInstance() {
		return INSTANCE;
	}

	public boolean isCleartextTrafficPermitted() {
		return true;
	}

	public boolean isCleartextTrafficPermitted(String hostname) {
		return true;
	}
}
