import android.nfc.Type2Tag;
import java.io.IOException;
import java.util.Arrays;

/** android.nfc.Type2Tag against tag memory images, on a plain JVM. */
public class Type2TagTest {
	/* a tag whose memory is the given pages from page 3 (the capability container) on */
	static class Image implements Type2Tag.Io {
		final byte[] memory;
		int reads;

		Image(int size, int... from_cc) {
			memory = new byte[16 + size];
			for (int i = 0; i < from_cc.length; i++)
				memory[12 + i] = (byte)from_cc[i];
		}

		@Override
		public byte[] transceive(byte[] command) throws IOException {
			if (command.length != 2 || command[0] != 0x30)
				throw new IOException("unexpected command");
			reads++;
			byte[] out = new byte[16];
			for (int i = 0; i < 16; i++) // a READ past the end goes on at page 0
				out[i] = memory[((command[1] & 0xff) * 4 + i) % memory.length];
			return out;
		}
	}

	static void check(boolean ok, String what) {
		if (!ok)
			throw new AssertionError(what);
	}

	public static void main(String[] args) throws Exception {
		// NTAG215: lock control TLV, then an NDEF message of 3 bytes, terminator
		Image tag = new Image(496, 0xe1, 0x10, 0x3e, 0x00, 0x01, 0x03, 0xa0, 0x0c, 0x34, 0x03, 0x03, 0xd0, 0x00, 0x00, 0xfe);
		Type2Tag.Ndef ndef = Type2Tag.readNdef(tag);
		check(ndef != null && ndef.maxSize == 496 && ndef.writable, "capability container");
		check(Arrays.equals(new byte[] {(byte)0xd0, 0, 0}, ndef.message), "message after a lock control TLV");
		check(tag.reads == 1, "one READ is enough for a short message, was " + tag.reads);

		// read-only tag, NULL TLVs, a message with the three byte length that crosses READs
		int[] long_message = new int[4 + 2 + 4 + 300];
		long_message[0] = 0xe1;
		long_message[1] = 0x11;
		long_message[2] = 0x3e;
		long_message[3] = 0x0f;
		long_message[6] = 0x03;
		long_message[7] = 0xff;
		long_message[8] = 300 >> 8;
		long_message[9] = 300 & 0xff;
		for (int i = 0; i < 300; i++)
			long_message[10 + i] = i & 0xff;
		tag = new Image(496, long_message);
		ndef = Type2Tag.readNdef(tag);
		check(ndef != null && !ndef.writable, "read-only");
		check(ndef.message != null && ndef.message.length == 300 && ndef.message[299] == (byte)(299 & 0xff), "long message");

		// no capability container, or another major version
		check(Type2Tag.readNdef(new Image(48, 0x00, 0x00, 0x00, 0x00)) == null, "blank tag");
		check(Type2Tag.readNdef(new Image(48, 0xe1, 0x20, 0x06, 0x00, 0x03, 0x00, 0xfe)) == null, "version 2.0");

		// formatted but empty: an empty NDEF TLV, or only a terminator
		ndef = Type2Tag.readNdef(new Image(48, 0xe1, 0x10, 0x06, 0x00, 0x03, 0x00, 0xfe));
		check(ndef != null && ndef.message == null && ndef.maxSize == 48, "empty NDEF TLV");
		ndef = Type2Tag.readNdef(new Image(48, 0xe1, 0x10, 0x06, 0x00, 0xfe));
		check(ndef != null && ndef.message == null, "terminator only");

		// a length that runs past the data area, and a data area of NULL TLVs only
		ndef = Type2Tag.readNdef(new Image(48, 0xe1, 0x10, 0x06, 0x00, 0x03, 0x40, 0xd0));
		check(ndef != null && ndef.message == null, "message longer than the data area");
		tag = new Image(48, 0xe1, 0x10, 0x06, 0x00);
		ndef = Type2Tag.readNdef(tag);
		check(ndef != null && ndef.message == null && tag.reads <= 4, "NULL TLVs to the end, reads " + tag.reads);

		// a tag that stops answering
		try {
			Type2Tag.readNdef(new Type2Tag.Io() {
				@Override
				public byte[] transceive(byte[] command) throws IOException {
					throw new IOException("Transceive failed");
				}
			});
			check(false, "IOException expected");
		} catch (IOException expected) {
		}
		System.out.println("type 2 tag test ok");
	}
}
