package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/**
 * ATL-STUB: NFC barcode tags (Kovio). No tag has this technology here (the PC/SC mapping finds ISO-DEP cards and
 * Type 2 tags), so get() returns null as it does on Android for a tag of another kind.
 */
public final class NfcBarcode extends BasicTagTechnology {
	public static NfcBarcode get(Tag tag) {
		return null;
	}

	private NfcBarcode(Tag tag) {
		super(tag);
	}

	public static final int TYPE_KOVIO = 1;
	public static final int TYPE_UNKNOWN = -1;

	public int getType() {
		return TYPE_UNKNOWN;
	}

	public byte[] getBarcode() {
		return null;
	}
}
