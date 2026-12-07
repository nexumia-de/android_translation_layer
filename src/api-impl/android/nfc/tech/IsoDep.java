package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/** ISO-DEP (ISO 14443-4): APDUs to the card, which here go through PC/SC. */
public final class IsoDep extends BasicTagTechnology {
	public static IsoDep get(Tag tag) {
		return tag != null && tag.atlHasTech(IsoDep.class.getName()) ? new IsoDep(tag) : null;
	}

	private IsoDep(Tag tag) {
		super(tag);
	}

	public void setTimeout(int timeout) {
		this.timeout = timeout;
	}

	public int getTimeout() {
		return timeout;
	}

	/** NfcA: the historical bytes of the ATS, which a PC/SC reader puts into the ATR */
	public byte[] getHistoricalBytes() {
		return tag.atlHasTech(NfcA.class.getName()) ? tag.atlCard().historicalBytes() : null;
	}

	/** NfcB: the ATTRIB response, which PC/SC does not pass on */
	public byte[] getHiLayerResponse() {
		return tag.atlHasTech(NfcB.class.getName()) ? new byte[0] : null;
	}

	public byte[] transceive(byte[] data) throws IOException {
		return transceive(data, false);
	}

	public boolean isExtendedLengthApduSupported() {
		return true;
	}
}
