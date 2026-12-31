package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/**
 * ATL-STUB: Formatting a tag as NDEF. No tag has this technology here (the PC/SC mapping finds ISO-DEP cards and
 * Type 2 tags), so get() returns null as it does on Android for a tag of another kind.
 */
public final class NdefFormatable extends BasicTagTechnology {
	public static NdefFormatable get(Tag tag) {
		return null;
	}

	private NdefFormatable(Tag tag) {
		super(tag);
	}

	public void format(android.nfc.NdefMessage firstMessage) throws IOException, android.nfc.FormatException {
		throw new IOException("formatting is not implemented");
	}

	public void formatReadOnly(android.nfc.NdefMessage firstMessage) throws IOException, android.nfc.FormatException {
		throw new IOException("formatting is not implemented");
	}
}
