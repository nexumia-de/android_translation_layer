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

		boolean isPresent(long context) {
			return !lost && nativeCardAtr(context, reader) != null;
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
