package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/** MIFARE Ultralight and compatible tags (NTAG): pages of four bytes, read and written with raw NFC-A frames. */
public final class MifareUltralight extends BasicTagTechnology {
	public static final int TYPE_UNKNOWN = -1;
	public static final int TYPE_ULTRALIGHT = 1;
	public static final int TYPE_ULTRALIGHT_C = 2;
	public static final int PAGE_SIZE = 4;

	private static final int NXP_MANUFACTURER_ID = 0x04;
	private static final int MAX_PAGE_COUNT = 256;

	public static MifareUltralight get(Tag tag) {
		return tag != null && tag.atlHasTech(MifareUltralight.class.getName()) ? new MifareUltralight(tag) : null;
	}

	private MifareUltralight(Tag tag) {
		super(tag);
	}

	public int getType() {
		if (tag.getId()[0] != NXP_MANUFACTURER_ID)
			return TYPE_UNKNOWN;
		return tag.atlCard().atlIsUltralightC() ? TYPE_ULTRALIGHT_C : TYPE_ULTRALIGHT;
	}

	public byte[] readPages(int pageOffset) throws IOException {
		validatePageIndex(pageOffset);
		return transceive(new byte[] {0x30, (byte)pageOffset}, true);
	}

	public void writePage(int pageOffset, byte[] data) throws IOException {
		validatePageIndex(pageOffset);
		byte[] cmd = new byte[data.length + 2];
		cmd[0] = (byte)0xa2;
		cmd[1] = (byte)pageOffset;
		System.arraycopy(data, 0, cmd, 2, data.length);
		transceive(cmd, true);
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

	private static void validatePageIndex(int pageIndex) {
		// Do not be too strict on upper bounds checking, since some cards may have more addressable memory than they report.
		if (pageIndex < 0 || pageIndex >= MAX_PAGE_COUNT)
			throw new IndexOutOfBoundsException("page out of bounds: " + pageIndex);
	}
}
