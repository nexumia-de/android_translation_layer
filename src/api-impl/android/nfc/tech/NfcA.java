package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/**
 * NFC-A (ISO 14443-3A). PC/SC hides the anticollision data, so ATQA and SAK are those of
 * an ISO-DEP card: SAK bit 6 (0x20) set, ATQA 0x0004 (single UID size, bit frame anticollision).
 */
public final class NfcA extends BasicTagTechnology {
	public static NfcA get(Tag tag) {
		return tag != null && tag.atlHasTech(NfcA.class.getName()) ? new NfcA(tag) : null;
	}

	private NfcA(Tag tag) {
		super(tag);
	}

	public byte[] getAtqa() {
		return new byte[] {0x04, 0x00};
	}

	public short getSak() {
		return 0x20;
	}

	public void setTimeout(int timeout) {
		this.timeout = timeout;
	}

	public int getTimeout() {
		return timeout;
	}

	/** raw NFC-A frames; PC/SC only carries APDUs */
	public byte[] transceive(byte[] data) throws IOException {
		return transceive(data, true);
	}
}
