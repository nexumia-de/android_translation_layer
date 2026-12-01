package android.net.nsd;

public class NsdManager {

	public interface DiscoveryListener {
		void onStartDiscoveryFailed(String serviceType, int errorCode);
		void onStopDiscoveryFailed(String serviceType, int errorCode);
		void onDiscoveryStarted(String serviceType);
		void onDiscoveryStopped(String serviceType);
	}

	public interface ResolveListener {
	}
}
