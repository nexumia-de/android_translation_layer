package android.telephony;

/* ATL never calls this; it exists so that app classes extending it load */
public class TelephonyCallback {
	public interface CellInfoListener {
		void onCellInfoChanged(java.util.List<CellInfo> cellInfo);
	}

	public interface DataConnectionStateListener {
		void onDataConnectionStateChanged(int state, int networkType);
	}

	public interface DisplayInfoListener {
		void onDisplayInfoChanged(TelephonyDisplayInfo telephonyDisplayInfo);
	}

	public interface ServiceStateListener {
	}

	public interface SignalStrengthsListener {
		void onSignalStrengthsChanged(SignalStrength signalStrength);
	}
}
