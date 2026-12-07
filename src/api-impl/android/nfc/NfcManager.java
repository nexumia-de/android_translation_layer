package android.nfc;

public final class NfcManager {
	public NfcAdapter getDefaultAdapter() {
		return NfcAdapter.getDefaultAdapter(null);
	}
}
