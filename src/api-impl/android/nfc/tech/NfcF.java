package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/**
 * ATL-STUB: NFC-F (JIS 6319-4, FeliCa). No tag has this technology here (the PC/SC mapping finds ISO-DEP cards and
 * Type 2 tags), so get() returns null as it does on Android for a tag of another kind.
 */
public final class NfcF extends BasicTagTechnology {
	public static NfcF get(Tag tag) {
		return null;
	}

	private NfcF(Tag tag) {
		super(tag);
	}

	public byte[] getSystemCode() {
		return new byte[2];
	}

	public byte[] getManufacturer() {
		return new byte[8];
	}

	public byte[] transceive(byte[] data) throws IOException {
		return transceive(data, true);
	}

	@Override
	public int getMaxTransceiveLength() {
		return 253;
	}

	public void setTimeout(int timeout) {
		this.timeout = timeout;
	}

	public int getTimeout() {
		return timeout;
	}
}
