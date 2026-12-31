package android.nfc;

import java.io.IOException;

/**
 * NFC tags through PC/SC (pcscd), the Linux way to reach contactless cards.
 * See src/api-impl-jni/nfc/android_nfc_PcscBackend.c.
 *
 * @hide
 */
public class PcscBackend {
	/** a context for this process, or 0 when there is no libpcsclite or no pcscd */
	static native long nativeEstablishContext();
	static native void nativeReleaseContext(long context);
	static native String[] nativeListReaders(long context);
	static native byte[] nativeCardAtr(long context, String reader);
	static native long[] nativeConnect(long context, String reader) throws IOException;
	static native void nativeDisconnect(long card);
	public static native byte[] nativeTransmit(long card, long protocol, byte[] command) throws IOException;

	/** an open connection to the card under one reader */
	public static class Card {
		final String reader;
		final byte[] atr;
		final long handle;
		final long protocol;
		volatile boolean lost;

		Card(String reader, byte[] atr, long handle, long protocol) {
			this.reader = reader;
			this.atr = atr;
			this.handle = handle;
			this.protocol = protocol;
		}

		public boolean atlLost() {
			return lost;
		}

		public byte[] transmit(byte[] command) throws IOException {
			if (lost)
				throw new TagLostException("Tag was lost.");
			try {
				return nativeTransmit(handle, protocol, command);
			} catch (TagLostException e) {
				lost = true;
				throw e;
			}
		}

		/** historical bytes from a PC/SC part 3 contactless ATR (3B 8n 80 01 <n bytes> TCK) */
		public byte[] historicalBytes() {
			if (atr == null || atr.length < 5 || (atr[1] & 0xf0) != 0x80)
				return new byte[0];
			int n = atr[1] & 0x0f;
			if (atr.length < 4 + n)
				return new byte[0];
			byte[] hb = new byte[n];
			System.arraycopy(atr, 4, hb, 0, n);
			return hb;
		}

		/* PC/SC part 3 ATR of a storage card: 3B 8F 80 01 80 4F 0C A0 00 00 03 06 <standard>
		 * <card name, 2 bytes> 00 00 00 00 TCK */
		private int storageCardName() {
			final int[] head = {0x3b, 0x8f, 0x80, 0x01, 0x80, 0x4f, 0x0c, 0xa0, 0x00, 0x00, 0x03, 0x06};
			if (atr == null || atr.length < 15)
				return -1;
			for (int i = 0; i < head.length; i++) {
				if ((atr[i] & 0xff) != head[i])
					return -1;
			}
			if (atr[12] != 0x03) // ISO 14443 A, part 3
				return -1;
			return (atr[13] & 0xff) << 8 | (atr[14] & 0xff);
		}

		/** an NFC-A storage card that is not MIFARE Classic: MIFARE Ultralight, NTAG (Type 2) */
		public boolean atlIsType2() {
			int name = storageCardName();
			return name != -1 && name != 0x0001 && name != 0x0002 && name != 0x0026;
		}

		public boolean atlIsUltralightC() {
			return storageCardName() == 0x003a;
		}

		private boolean transparent_session;
		private volatile long last_raw_io;
		private static final long PRESENCE_CHECK_NS = 500 * 1000000L;

		/**
		 * One raw frame to the card and its answer, with the reader's transparent exchange
		 * (PC/SC part 3, supplemental document: FF C2 00 01, data object 95; the answer
		 * comes in data object 97). A 4-bit NAK or no answer is an IOException, as on Android.
		 */
		public synchronized byte[] transceiveRaw(byte[] data) throws IOException {
			if (data.length > 253)
				throw new IOException("Transceive length exceeds supported maximum");
			if (!transparent_session) {
				/* start transparent session; readers that need none answer with an error */
				transmit(new byte[] {(byte)0xff, (byte)0xc2, 0x00, 0x00, 0x02, (byte)0x81, 0x00, 0x00});
				transparent_session = true;
			}
			byte[] command = new byte[8 + data.length];
			command[0] = (byte)0xff;
			command[1] = (byte)0xc2;
			command[3] = 0x01;
			command[4] = (byte)(2 + data.length);
			command[5] = (byte)0x95;
			command[6] = (byte)data.length;
			System.arraycopy(data, 0, command, 7, data.length);
			last_raw_io = System.nanoTime();
			byte[] response = transmit(command);
			last_raw_io = System.nanoTime();
			int n = response.length;
			if (n < 2 || response[n - 2] != (byte)0x90 || response[n - 1] != 0x00)
				throw new IOException("Transceive failed");
			byte[] answer = null;
			for (int i = 0; i + 1 < n - 2;) {
				int tag = response[i++] & 0xff;
				if ((tag & 0x1f) == 0x1f && i < n - 2)
					tag = tag << 8 | (response[i++] & 0xff);
				int length = response[i++] & 0xff;
				if (length == 0x81 && i < n - 2)
					length = response[i++] & 0xff;
				if (i + length > n - 2)
					throw new IOException("Transceive failed");
				if (tag == 0xc0 && length == 3 && response[i + 1] != (byte)0x90)
					throw new IOException("Transceive failed");
				if (tag == 0x97)
					answer = java.util.Arrays.copyOfRange(response, i, i + length);
				i += length;
			}
			if (answer == null || answer.length == 0 || (answer.length == 1 && (answer[0] & 0x0f) != 0x0a))
				throw new IOException("Transceive failed");
			return answer;
		}

		boolean isPresent(long context) {
			if (lost || nativeCardAtr(context, reader) == null)
				return false;
			/* A reader notices that a storage card has left only when it talks to it, so
			 * an idle one is read (READ of page 0), as Android's presence check does. */
			if (atlIsType2() && System.nanoTime() - last_raw_io > PRESENCE_CHECK_NS) {
				try {
					transceiveRaw(new byte[] {0x30, 0x00});
				} catch (IOException e) {
					return false;
				}
			}
			return true;
		}

		void disconnect() {
			nativeDisconnect(handle);
		}
	}

	static Card connect(long context, String reader, byte[] atr) throws IOException {
		long[] card = nativeConnect(context, reader);
		return new Card(reader, atr, card[0], card[1]);
	}
}
