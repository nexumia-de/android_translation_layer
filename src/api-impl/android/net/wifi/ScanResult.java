package android.net.wifi;

/** An access point seen in a scan. ATL scans nothing: WifiManager.getScanResults() is empty. */
public class ScanResult {
	public String SSID;
	public String BSSID;
	public String capabilities;
	public int level;
	public int frequency;
	public long timestamp;

	public boolean is80211mcResponder() {
		return false;
	}
}
