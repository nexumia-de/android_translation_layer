package android.nfc.tech;

import android.nfc.FormatException;
import android.nfc.NdefMessage;
import android.nfc.Tag;
import android.nfc.Type2Tag;
import java.io.IOException;

/**
 * NDEF on a tag. Here: NFC Forum Type 2 tags, read only. Writing and making a tag read-only
 * are not implemented, so a tag is reported as not writable.
 */
public final class Ndef extends BasicTagTechnology {
	public static final String NFC_FORUM_TYPE_1 = "org.nfcforum.ndef.type1";
	public static final String NFC_FORUM_TYPE_2 = "org.nfcforum.ndef.type2";
	public static final String NFC_FORUM_TYPE_3 = "org.nfcforum.ndef.type3";
	public static final String NFC_FORUM_TYPE_4 = "org.nfcforum.ndef.type4";
	public static final String MIFARE_CLASSIC = "com.nxp.ndef.mifareclassic";

	private final int max_size;
	private final NdefMessage cached;

	public static Ndef get(Tag tag) {
		return tag != null && tag.atlHasTech(Ndef.class.getName()) && tag.atlNdef() != null ? new Ndef(tag) : null;
	}

	private Ndef(Tag tag) {
		super(tag);
		max_size = tag.atlNdef().maxSize;
		cached = parse(tag.atlNdef().message);
	}

	private static NdefMessage parse(byte[] message) {
		if (message == null)
			return null;
		try {
			return new NdefMessage(message);
		} catch (FormatException e) {
			return null;
		}
	}

	/** the message that was on the tag when it was discovered */
	public NdefMessage getCachedNdefMessage() {
		return cached;
	}

	public String getType() {
		return NFC_FORUM_TYPE_2;
	}

	public int getMaxSize() {
		return max_size;
	}

	public boolean isWritable() {
		return false;
	}

	/** reads the message from the tag again */
	public NdefMessage getNdefMessage() throws IOException, FormatException {
		checkConnected();
		Type2Tag.Ndef ndef = Type2Tag.readNdef(new Type2Tag.Io() {
			@Override
			public byte[] transceive(byte[] command) throws IOException {
				return tag.atlCard().transceiveRaw(command);
			}
		});
		if (ndef == null)
			throw new FormatException();
		return ndef.message == null ? null : new NdefMessage(ndef.message);
	}

	public void writeNdefMessage(NdefMessage msg) throws IOException, FormatException {
		checkConnected();
		throw new IOException("Tag is not writable");
	}

	public boolean canMakeReadOnly() {
		return false;
	}

	public boolean makeReadOnly() throws IOException {
		checkConnected();
		return false;
	}
}
