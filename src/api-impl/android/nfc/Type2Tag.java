package android.nfc;

import java.io.IOException;
import java.util.Arrays;

/**
 * Reads the NDEF message of an NFC Forum Type 2 tag (MIFARE Ultralight, NTAG) with READ
 * commands, as Android's NFC service does when it finds such a tag. No Android classes, so
 * that it can be tested on a plain JVM.
 *
 * @hide
 */
public final class Type2Tag {
	/** sends one NFC-A frame to the tag and returns its answer */
	public interface Io {
		byte[] transceive(byte[] command) throws IOException;
	}

	/** the NDEF state of a tag with a capability container */
	public static final class Ndef {
		/** size of the data area in bytes, from the capability container */
		public int maxSize;
		/** the capability container allows writing */
		public boolean writable;
		/** the bytes of the NDEF message, or null when the tag has none or an empty one */
		public byte[] message;
	}

	private static final int CMD_READ = 0x30;
	private static final int CC_PAGE = 3;

	private Type2Tag() {
	}

	/** four pages (16 bytes) from page on */
	private static byte[] read(Io io, int page) throws IOException {
		byte[] data = io.transceive(new byte[] {(byte)CMD_READ, (byte)page});
		if (data == null || data.length < 16)
			throw new IOException("READ of page " + page + " failed");
		return data;
	}

	/** @return null when the tag is not NDEF formatted (no capability container) */
	public static Ndef readNdef(Io io) throws IOException {
		byte[] first = read(io, CC_PAGE);
		/* capability container: magic, version (major.minor), size / 8, access */
		if (first[0] != (byte)0xe1 || (first[1] & 0xf0) != 0x10)
			return null;
		Ndef ndef = new Ndef();
		ndef.maxSize = (first[2] & 0xff) * 8;
		ndef.writable = (first[3] & 0x0f) == 0;

		Memory memory = new Memory(io, Arrays.copyOfRange(first, 4, 16), ndef.maxSize);
		int pos = 0;
		while (true) {
			/* a TLV block: type, length (one byte, or ff and two bytes), value */
			if (!memory.has(pos + 1))
				return ndef;
			int type = memory.data[pos] & 0xff;
			if (type == 0x00) { // NULL TLV
				pos++;
				continue;
			}
			if (type == 0xfe) // terminator
				return ndef;
			if (!memory.has(pos + 2))
				return ndef;
			int header = 2;
			int length = memory.data[pos + 1] & 0xff;
			if (length == 0xff) {
				if (!memory.has(pos + 4))
					return ndef;
				header = 4;
				length = (memory.data[pos + 2] & 0xff) << 8 | (memory.data[pos + 3] & 0xff);
			}
			if (type == 0x03) { // NDEF message
				if (length > 0 && memory.has(pos + header + length))
					ndef.message = Arrays.copyOfRange(memory.data, pos + header, pos + header + length);
				return ndef;
			}
			pos += header + length; // lock control, memory control, proprietary
		}
	}

	/* the data area (from page 4 on), read as far as it is needed */
	private static final class Memory {
		final Io io;
		final int size;
		byte[] data;
		int next_page = CC_PAGE + 4;

		Memory(Io io, byte[] data, int size) {
			this.io = io;
			this.data = data;
			this.size = size;
		}

		/** false when the data area has fewer than n bytes */
		boolean has(int n) throws IOException {
			if (n > size)
				return false;
			while (data.length < n) {
				byte[] more = read(io, next_page);
				next_page += 4;
				data = Arrays.copyOf(data, data.length + 16);
				System.arraycopy(more, 0, data, data.length - 16, 16);
			}
			return true;
		}
	}
}
