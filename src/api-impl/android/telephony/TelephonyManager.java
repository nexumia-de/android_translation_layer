package android.telephony;

import java.util.ArrayList;
import java.util.List;

public class TelephonyManager {
	private static Boolean hasModem;

	/* whether the device has a cellular modem, as ModemManager reports it; ATL_HAS_TELEPHONY=1 or 0 overrides.
	 * Asked once per process: a modem that ModemManager finds later (e.g. an app started right after boot) shows only after a restart of the app */
	public static synchronized boolean hasModem() {
		if (hasModem == null) {
			String override = System.getenv("ATL_HAS_TELEPHONY");
			hasModem = override != null ? override.equals("1") : nativeHasModem();
		}
		return hasModem;
	}

	private static native boolean nativeHasModem();

	public static TelephonyManager getDefault() {
		return new TelephonyManager();
	}

	// FIXME: can we return null instead of ""?
	public String getNetworkOperator() {
		return "";
	}

	public String getNetworkOperatorName() {
		return "";
	}

	public boolean hasCarrierPrivileges() {
		return false;
	}

	public String getSimOperator() {
		return "";
	}

	public String getSubscriberId() {
		return "";
	}

	public int getPhoneType() {
		return 0; // PHONE_TYPE_NONE
	}

	public String getNetworkCountryIso() { return ""; }
	public String getSimCountryIso() { return ""; }

	public List getNeighboringCellInfo() {
		return new ArrayList(0);
	}

	/* no cell information is passed to apps */
	public List<CellInfo> getAllCellInfo() {
		return new ArrayList<>(0);
	}

	public CellLocation getCellLocation() {
		return new CellLocation();
	}

	public boolean isNetworkRoaming() {
		return false;
	}

	public void listen(PhoneStateListener listener, int events) {}

	public int getNetworkType() {
		return 0; // NETWORK_TYPE_UNKNOWN
	}

	public String getLine1Number() {
		return "";
	}

	public int getSimState() {
		return 0; // SIM_STATE_UNKNOWN
	}

	public String getSimOperatorName() {
		return "";
	}

	public int getCallState() {
		return 0; // CALL_STATE_IDLE
	}

	public String getDeviceId() {
		return "";
	}

	public static abstract class CellInfoCallback {
		public static final int ERROR_TIMEOUT = 1;
		public static final int ERROR_MODEM_ERROR = 2;

		public abstract void onCellInfo(java.util.List<CellInfo> cellInfo);

		public void onError(int errorCode, Throwable detail) {}
	}

	/* a device without a modem the app may use: no SIM, no data network, no SMS */
	public TelephonyManager createForSubscriptionId(int subId) { return this; }
	public int getActiveModemCount() { return 0; }
	public int getPhoneCount() { return 0; }
	public int getDataActivity() { return 0; } // DATA_ACTIVITY_NONE
	public int getDataNetworkType() { return 0; } // NETWORK_TYPE_UNKNOWN
	public int getDataState() { return 0; } // DATA_DISCONNECTED
	public String getGroupIdLevel1() { return null; }
	public int getSimCarrierId() { return -1; } // UNKNOWN_CARRIER_ID
	public CharSequence getSimCarrierIdName() { return null; }
	public SignalStrength getSignalStrength() { return null; } // none received
	public String getSimSerialNumber() { return null; }
	public int getSimState(int slotIndex) { return 1; } // SIM_STATE_ABSENT
	public boolean hasIccCard() { return false; }
	public boolean isDataEnabled() { return false; }
	public boolean isDataRoamingEnabled() { return false; }
	public boolean isDeviceSmsCapable() { return false; }
	public boolean isSmsCapable() { return false; }
	public void registerTelephonyCallback(java.util.concurrent.Executor executor, TelephonyCallback callback) {}
	public void registerTelephonyCallback(int includeLocationData, java.util.concurrent.Executor executor, TelephonyCallback callback) {}
	public void unregisterTelephonyCallback(TelephonyCallback callback) {}

	public void requestCellInfoUpdate(java.util.concurrent.Executor executor, final CellInfoCallback callback) {
		executor.execute(new Runnable() {
			public void run() { callback.onCellInfo(new ArrayList<CellInfo>()); }
		});
	}
}
