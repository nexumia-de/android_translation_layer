package android.telephony;

/* no TelephonyCallback is ever called with one; it exists so that app code using it loads */
public final class TelephonyDisplayInfo {
	public static final int OVERRIDE_NETWORK_TYPE_NONE = 0;

	TelephonyDisplayInfo() {}

	public int getNetworkType() {
		return 0; // NETWORK_TYPE_UNKNOWN
	}

	public int getOverrideNetworkType() {
		return OVERRIDE_NETWORK_TYPE_NONE;
	}
}
