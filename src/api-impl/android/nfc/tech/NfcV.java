package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/**
 * ATL-STUB: NFC-V (ISO 15693). No tag has this technology here (the PC/SC mapping finds ISO-DEP cards and
 * Type 2 tags), so get() returns null as it does on Android for a tag of another kind.
 */
public final class NfcV extends BasicTagTechnology {
	public static NfcV get(Tag tag) {
		return null;
	}

	private NfcV(Tag tag) {
		super(tag);
	}

	public byte getResponseFlags() {
		return 0;
	}

	public byte getDsfId() {
		return 0;
	}

	public byte[] transceive(byte[] data) throws IOException {
		return transceive(data, true);
	}

	@Override
	public int getMaxTransceiveLength() {
		return 253;
	}
}
