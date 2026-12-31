package android.telephony;

/* TelephonyManager.getSignalStrength never returns one; it exists so that app code using it loads */
public class SignalStrength {
	public int getLevel() {
		return 0; // SIGNAL_STRENGTH_NONE_OR_UNKNOWN
	}
}
