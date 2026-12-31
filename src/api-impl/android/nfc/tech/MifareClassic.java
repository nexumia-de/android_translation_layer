package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/**
 * ATL-STUB: MIFARE Classic (NXP's own cipher on top of NFC-A). No tag has this technology here (the PC/SC mapping finds ISO-DEP cards and
 * Type 2 tags), so get() returns null as it does on Android for a tag of another kind.
 */
public final class MifareClassic extends BasicTagTechnology {
	public static MifareClassic get(Tag tag) {
		return null;
	}

	private MifareClassic(Tag tag) {
		super(tag);
	}

	public static final byte[] KEY_DEFAULT = {(byte)0xFF, (byte)0xFF, (byte)0xFF, (byte)0xFF, (byte)0xFF, (byte)0xFF};
	public static final byte[] KEY_MIFARE_APPLICATION_DIRECTORY = {(byte)0xA0, (byte)0xA1, (byte)0xA2, (byte)0xA3, (byte)0xA4, (byte)0xA5};
	public static final byte[] KEY_NFC_FORUM = {(byte)0xD3, (byte)0xF7, (byte)0xD3, (byte)0xF7, (byte)0xD3, (byte)0xF7};
	public static final int TYPE_UNKNOWN = -1;
	public static final int TYPE_CLASSIC = 0;
	public static final int TYPE_PLUS = 1;
	public static final int TYPE_PRO = 2;
	public static final int SIZE_1K = 1024;
	public static final int SIZE_2K = 2048;
	public static final int SIZE_4K = 4096;
	public static final int SIZE_MINI = 320;
	public static final int BLOCK_SIZE = 16;

	public int getType() {
		return TYPE_UNKNOWN;
	}

	public int getSize() {
		return 0;
	}

	public int getSectorCount() {
		return 0;
	}

	public int getBlockCount() {
		return 0;
	}

	public int getBlockCountInSector(int sectorIndex) {
		return sectorIndex < 32 ? 4 : 16;
	}

	public int blockToSector(int blockIndex) {
		return blockIndex < 32 * 4 ? blockIndex / 4 : 32 + (blockIndex - 32 * 4) / 16;
	}

	public int sectorToBlock(int sectorIndex) {
		return sectorIndex < 32 ? sectorIndex * 4 : 32 * 4 + (sectorIndex - 32) * 16;
	}

	public boolean authenticateSectorWithKeyA(int sectorIndex, byte[] key) throws IOException {
		throw new IOException("MIFARE Classic is not implemented");
	}

	public boolean authenticateSectorWithKeyB(int sectorIndex, byte[] key) throws IOException {
		throw new IOException("MIFARE Classic is not implemented");
	}

	public byte[] readBlock(int blockIndex) throws IOException {
		throw new IOException("MIFARE Classic is not implemented");
	}

	public void writeBlock(int blockIndex, byte[] data) throws IOException {
		throw new IOException("MIFARE Classic is not implemented");
	}

	public void increment(int blockIndex, int value) throws IOException {
		throw new IOException("MIFARE Classic is not implemented");
	}

	public void decrement(int blockIndex, int value) throws IOException {
		throw new IOException("MIFARE Classic is not implemented");
	}

	public void transfer(int blockIndex) throws IOException {
		throw new IOException("MIFARE Classic is not implemented");
	}

	public void restore(int blockIndex) throws IOException {
		throw new IOException("MIFARE Classic is not implemented");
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
