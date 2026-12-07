package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/** NFC-B (ISO 14443-3B). PC/SC does not pass on the ATQB, so its parts are empty. */
public final class NfcB extends BasicTagTechnology {
	public static NfcB get(Tag tag) {
		return tag != null && tag.atlHasTech(NfcB.class.getName()) ? new NfcB(tag) : null;
	}

	private NfcB(Tag tag) {
		super(tag);
	}

	public byte[] getApplicationData() {
		return new byte[4];
	}

	public byte[] getProtocolInfo() {
		return new byte[3];
	}

	/** raw NFC-B frames; PC/SC only carries APDUs */
	public byte[] transceive(byte[] data) throws IOException {
		return transceive(data, true);
	}
}
