package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/**
 * NFC-A (ISO 14443-3A). PC/SC hides the anticollision data, so ATQA and SAK are the usual
 * ones of the kind of card: an ISO-DEP card (SAK bit 6, ATQA 0x0004) or a Type 2 tag
 * (SAK 0, ATQA 0x0044: double size UID, as MIFARE Ultralight and NTAG have).
 */
public final class NfcA extends BasicTagTechnology {
	public static NfcA get(Tag tag) {
		return tag != null && tag.atlHasTech(NfcA.class.getName()) ? new NfcA(tag) : null;
	}

	private NfcA(Tag tag) {
		super(tag);
	}

	public byte[] getAtqa() {
		return tag.atlCard().atlIsType2() ? new byte[] {0x44, 0x00} : new byte[] {0x04, 0x00};
	}

	public short getSak() {
		return (short)(tag.atlCard().atlIsType2() ? 0x00 : 0x20);
	}

	public void setTimeout(int timeout) {
		this.timeout = timeout;
	}

	public int getTimeout() {
		return timeout;
	}

	@Override
	public int getMaxTransceiveLength() {
		return 253;
	}

	/** raw NFC-A frames: to a Type 2 tag; for an ISO-DEP card PC/SC only carries APDUs */
	public byte[] transceive(byte[] data) throws IOException {
		return transceive(data, true);
	}
}
