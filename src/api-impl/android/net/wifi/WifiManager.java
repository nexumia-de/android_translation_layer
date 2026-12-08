package android.net.wifi;

public class WifiManager {

	public static final int WIFI_STATE_DISABLED = 1;
	public static final int WIFI_STATE_DISABLING = 0;
	public static final int WIFI_STATE_ENABLED = 3;
	public static final int WIFI_STATE_ENABLING = 2;
	public static final int WIFI_STATE_UNKNOWN = 4;

	public class WifiLock {

		public void setReferenceCounted(boolean referenceCounted) {}

		public void release() {}

		public void acquire() {}

		public boolean isHeld() { return false; }
	}

	public WifiLock createWifiLock(int lockType, String tag) {
		return new WifiLock();
	}

	public WifiLock createWifiLock(String tag) {
		return new WifiLock();
	}

	public WifiInfo getConnectionInfo() {
		return new WifiInfo();
	}

	public int getWifiState() {
		return WIFI_STATE_UNKNOWN;
	}

	public boolean isWifiEnabled() {
		return false;
	}

	/* AOSP's fixed range for the static helpers */
	private static final int MIN_RSSI = -100;
	private static final int MAX_RSSI = -55;

	/**
	 * Calculates the level of the signal, from 0 to numLevels - 1.
	 */
	public static int calculateSignalLevel(int rssi, int numLevels) {
		if (rssi <= MIN_RSSI)
			return 0;
		else if (rssi >= MAX_RSSI)
			return numLevels - 1;
		float inputRange = (MAX_RSSI - MIN_RSSI);
		float outputRange = (numLevels - 1);
		return (int)((float)(rssi - MIN_RSSI) * outputRange / inputRange);
	}

	/**
	 * Compares two signal strengths: negative if the first is weaker.
	 */
	public static int compareSignalLevel(int rssiA, int rssiB) {
		return rssiA - rssiB;
	}
}
