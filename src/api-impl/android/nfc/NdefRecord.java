package android.nfc;

import android.content.Intent;
import android.net.Uri;
import android.os.Parcel;
import android.os.Parcelable;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** One record of an NDEF message (NFC Forum NDEF 1.0). As in AOSP. */
public final class NdefRecord implements Parcelable {
	public static final short TNF_EMPTY = 0x00;
	public static final short TNF_WELL_KNOWN = 0x01;
	public static final short TNF_MIME_MEDIA = 0x02;
	public static final short TNF_ABSOLUTE_URI = 0x03;
	public static final short TNF_EXTERNAL_TYPE = 0x04;
	public static final short TNF_UNKNOWN = 0x05;
	public static final short TNF_UNCHANGED = 0x06;
	/** @hide */
	public static final short TNF_RESERVED = 0x07;

	public static final byte[] RTD_TEXT = {0x54}; // "T"
	public static final byte[] RTD_URI = {0x55}; // "U"
	public static final byte[] RTD_SMART_POSTER = {0x53, 0x70}; // "Sp"
	public static final byte[] RTD_ALTERNATIVE_CARRIER = {0x61, 0x63}; // "ac"
	public static final byte[] RTD_HANDOVER_CARRIER = {0x48, 0x63}; // "Hc"
	public static final byte[] RTD_HANDOVER_REQUEST = {0x48, 0x72}; // "Hr"
	public static final byte[] RTD_HANDOVER_SELECT = {0x48, 0x73}; // "Hs"
	/** @hide */
	public static final byte[] RTD_ANDROID_APP = "android.com:pkg".getBytes();

	private static final byte FLAG_MB = (byte)0x80;
	private static final byte FLAG_ME = (byte)0x40;
	private static final byte FLAG_CF = (byte)0x20;
	private static final byte FLAG_SR = (byte)0x10;
	private static final byte FLAG_IL = (byte)0x08;

	private static final String[] URI_PREFIX_MAP = new String[] {
		"", "http://www.", "https://www.", "http://", "https://", "tel:", "mailto:",
		"ftp://anonymous:anonymous@", "ftp://ftp.", "ftps://", "sftp://", "smb://", "nfs://",
		"ftp://", "dav://", "news:", "telnet://", "imap:", "rtsp://", "urn:", "pop:", "sip:",
		"sips:", "tftp:", "btspp://", "btl2cap://", "btgoep://", "tcpobex://", "irdaobex://",
		"file://", "urn:epc:id:", "urn:epc:tag:", "urn:epc:pat:", "urn:epc:raw:", "urn:epc:",
		"urn:nfc:",
	};

	private static final int MAX_PAYLOAD_SIZE = 10 * (1 << 20); // 10 MB

	private static final byte[] EMPTY_BYTE_ARRAY = new byte[0];

	private final short mTnf;
	private final byte[] mType;
	private final byte[] mId;
	private final byte[] mPayload;

	public static NdefRecord createApplicationRecord(String packageName) {
		if (packageName == null)
			throw new NullPointerException("packageName is null");
		if (packageName.length() == 0)
			throw new IllegalArgumentException("packageName is empty");
		return new NdefRecord(TNF_EXTERNAL_TYPE, RTD_ANDROID_APP, null, packageName.getBytes(StandardCharsets.UTF_8));
	}

	public static NdefRecord createUri(Uri uri) {
		if (uri == null)
			throw new NullPointerException("uri is null");
		uri = uri.normalizeScheme();
		String uriString = uri.toString();
		if (uriString.length() == 0)
			throw new IllegalArgumentException("uri is empty");
		byte prefix = 0;
		for (int i = 1; i < URI_PREFIX_MAP.length; i++) {
			if (uriString.startsWith(URI_PREFIX_MAP[i])) {
				prefix = (byte)i;
				uriString = uriString.substring(URI_PREFIX_MAP[i].length());
				break;
			}
		}
		byte[] uriBytes = uriString.getBytes(StandardCharsets.UTF_8);
		byte[] recordBytes = new byte[uriBytes.length + 1];
		recordBytes[0] = prefix;
		System.arraycopy(uriBytes, 0, recordBytes, 1, uriBytes.length);
		return new NdefRecord(TNF_WELL_KNOWN, RTD_URI, null, recordBytes);
	}

	public static NdefRecord createUri(String uriString) {
		return createUri(Uri.parse(uriString));
	}

	public static NdefRecord createMime(String mimeType, byte[] mimeData) {
		if (mimeType == null)
			throw new NullPointerException("mimeType is null");
		mimeType = Intent.normalizeMimeType(mimeType);
		if (mimeType.length() == 0)
			throw new IllegalArgumentException("mimeType is empty");
		int slashIndex = mimeType.indexOf('/');
		if (slashIndex == 0)
			throw new IllegalArgumentException("mimeType must have major type");
		if (slashIndex == mimeType.length() - 1)
			throw new IllegalArgumentException("mimeType must have minor type");
		// missing '/' is allowed
		return new NdefRecord(TNF_MIME_MEDIA, mimeType.getBytes(StandardCharsets.US_ASCII), null, mimeData);
	}

	public static NdefRecord createExternal(String domain, String type, byte[] data) {
		if (domain == null)
			throw new NullPointerException("domain is null");
		if (type == null)
			throw new NullPointerException("type is null");
		domain = domain.trim().toLowerCase(Locale.ROOT);
		type = type.trim().toLowerCase(Locale.ROOT);
		if (domain.length() == 0)
			throw new IllegalArgumentException("domain is empty");
		if (type.length() == 0)
			throw new IllegalArgumentException("type is empty");
		byte[] byteDomain = domain.getBytes(StandardCharsets.UTF_8);
		byte[] byteType = type.getBytes(StandardCharsets.UTF_8);
		byte[] b = new byte[byteDomain.length + 1 + byteType.length];
		System.arraycopy(byteDomain, 0, b, 0, byteDomain.length);
		b[byteDomain.length] = ':';
		System.arraycopy(byteType, 0, b, byteDomain.length + 1, byteType.length);
		return new NdefRecord(TNF_EXTERNAL_TYPE, b, null, data);
	}

	public static NdefRecord createTextRecord(String languageCode, String text) {
		if (text == null)
			throw new NullPointerException("text is null");
		byte[] textBytes = text.getBytes(StandardCharsets.UTF_8);
		byte[] languageCodeBytes;
		if (languageCode != null && !languageCode.isEmpty())
			languageCodeBytes = languageCode.getBytes(StandardCharsets.US_ASCII);
		else
			languageCodeBytes = Locale.getDefault().getLanguage().getBytes(StandardCharsets.US_ASCII);
		// We only have 6 bits to indicate ISO/IANA language code.
		if (languageCodeBytes.length >= 64)
			throw new IllegalArgumentException("language code is too long, must be <64 bytes.");
		ByteBuffer buffer = ByteBuffer.allocate(1 + languageCodeBytes.length + textBytes.length);
		byte status = (byte)(languageCodeBytes.length & 0xFF);
		buffer.put(status);
		buffer.put(languageCodeBytes);
		buffer.put(textBytes);
		return new NdefRecord(TNF_WELL_KNOWN, RTD_TEXT, null, buffer.array());
	}

	public NdefRecord(short tnf, byte[] type, byte[] id, byte[] payload) {
		/* convert nulls */
		if (type == null)
			type = EMPTY_BYTE_ARRAY;
		if (id == null)
			id = EMPTY_BYTE_ARRAY;
		if (payload == null)
			payload = EMPTY_BYTE_ARRAY;
		String message = validateTnf(tnf, type, id, payload);
		if (message != null)
			throw new IllegalArgumentException(message);
		mTnf = tnf;
		mType = type;
		mId = id;
		mPayload = payload;
	}

	@Deprecated
	public NdefRecord(byte[] data) throws FormatException {
		ByteBuffer buffer = ByteBuffer.wrap(data);
		NdefRecord[] rs = parse(buffer, true);
		if (buffer.remaining() > 0)
			throw new FormatException("data too long");
		mTnf = rs[0].mTnf;
		mType = rs[0].mType;
		mId = rs[0].mId;
		mPayload = rs[0].mPayload;
	}

	public short getTnf() {
		return mTnf;
	}

	public byte[] getType() {
		return mType.clone();
	}

	public byte[] getId() {
		return mId.clone();
	}

	public byte[] getPayload() {
		return mPayload.clone();
	}

	@Deprecated
	public byte[] toByteArray() {
		ByteBuffer buffer = ByteBuffer.allocate(getByteLength());
		writeToByteBuffer(buffer, true, true);
		return buffer.array();
	}

	public String toMimeType() {
		switch (mTnf) {
			case TNF_WELL_KNOWN:
				if (Arrays.equals(mType, RTD_TEXT))
					return "text/plain";
				break;
			case TNF_MIME_MEDIA:
				return Intent.normalizeMimeType(new String(mType, StandardCharsets.US_ASCII));
		}
		return null;
	}

	public Uri toUri() {
		return toUri(false);
	}

	private Uri toUri(boolean inSmartPoster) {
		switch (mTnf) {
			case TNF_WELL_KNOWN:
				if (Arrays.equals(mType, RTD_SMART_POSTER) && !inSmartPoster) {
					try {
						// check payload for a nested NDEF Message containing a URI
						NdefMessage nestedMessage = new NdefMessage(mPayload);
						for (NdefRecord nestedRecord : nestedMessage.getRecords()) {
							Uri uri = nestedRecord.toUri(true);
							if (uri != null)
								return uri;
						}
					} catch (FormatException e) {
					}
				} else if (Arrays.equals(mType, RTD_URI)) {
					Uri wktUri = parseWktUri();
					return (wktUri != null ? wktUri.normalizeScheme() : null);
				}
				break;
			case TNF_ABSOLUTE_URI:
				return Uri.parse(new String(mType, StandardCharsets.UTF_8)).normalizeScheme();
			case TNF_EXTERNAL_TYPE:
				if (inSmartPoster)
					break;
				return Uri.parse("vnd.android.nfc://ext/" + new String(mType, StandardCharsets.US_ASCII));
		}
		return null;
	}

	private Uri parseWktUri() {
		if (mPayload.length < 2)
			return null;
		// payload[0] contains the URI Identifier Code, as per NFC Forum "URI Record Type Definition" section 3.2.2.
		int prefixIndex = (mPayload[0] & (byte)0xFF);
		if (prefixIndex < 0 || prefixIndex >= URI_PREFIX_MAP.length)
			return null;
		String prefix = URI_PREFIX_MAP[prefixIndex];
		String suffix = new String(Arrays.copyOfRange(mPayload, 1, mPayload.length), StandardCharsets.UTF_8);
		return Uri.parse(prefix + suffix);
	}

	static NdefRecord[] parse(ByteBuffer buffer, boolean ignoreMbMe) throws FormatException {
		List<NdefRecord> records = new ArrayList<NdefRecord>();

		try {
			byte[] type = null;
			byte[] id = null;
			byte[] payload = null;
			ArrayList<byte[]> chunks = new ArrayList<byte[]>();
			boolean inChunk = false;
			short chunkTnf = -1;
			boolean me = false;

			while (!me) {
				byte flag = buffer.get();

				boolean mb = (flag & FLAG_MB) != 0;
				me = (flag & FLAG_ME) != 0;
				boolean cf = (flag & FLAG_CF) != 0;
				boolean sr = (flag & FLAG_SR) != 0;
				boolean il = (flag & FLAG_IL) != 0;
				short tnf = (short)(flag & 0x07);

				if (!mb && records.size() == 0 && !inChunk && !ignoreMbMe) {
					throw new FormatException("expected MB flag");
				} else if (mb && (records.size() != 0 || inChunk) && !ignoreMbMe) {
					throw new FormatException("unexpected MB flag");
				} else if (inChunk && il) {
					throw new FormatException("unexpected IL flag in non-leading chunk");
				} else if (cf && me) {
					throw new FormatException("unexpected ME flag in non-trailing chunk");
				} else if (inChunk && tnf != TNF_UNCHANGED) {
					throw new FormatException("expected TNF_UNCHANGED in non-leading chunk");
				} else if (!inChunk && tnf == TNF_UNCHANGED) {
					throw new FormatException("unexpected TNF_UNCHANGED in first chunk or unchunked record");
				}

				int typeLength = buffer.get() & 0xFF;
				long payloadLength = sr ? (buffer.get() & 0xFF) : (buffer.getInt() & 0xFFFFFFFFL);
				int idLength = il ? (buffer.get() & 0xFF) : 0;

				if (inChunk && typeLength != 0)
					throw new FormatException("expected zero-length type in non-leading chunk");

				if (!inChunk) {
					type = (typeLength > 0 ? new byte[typeLength] : EMPTY_BYTE_ARRAY);
					id = (idLength > 0 ? new byte[idLength] : EMPTY_BYTE_ARRAY);
					buffer.get(type);
					buffer.get(id);
				}

				ensureSanePayloadSize(payloadLength);
				payload = (payloadLength > 0 ? new byte[(int)payloadLength] : EMPTY_BYTE_ARRAY);
				buffer.get(payload);

				if (cf && !inChunk) {
					// first chunk
					if (typeLength == 0 && tnf != NdefRecord.TNF_UNKNOWN)
						throw new FormatException("expected non-zero type length in first chunk");
					chunks.clear();
					chunkTnf = tnf;
				}
				if (cf || inChunk) {
					// any chunk
					chunks.add(payload);
				}
				if (!cf && inChunk) {
					// last chunk, flatten the payload
					payloadLength = 0;
					for (byte[] p : chunks)
						payloadLength += p.length;
					ensureSanePayloadSize(payloadLength);
					payload = new byte[(int)payloadLength];
					int i = 0;
					for (byte[] p : chunks) {
						System.arraycopy(p, 0, payload, i, p.length);
						i += p.length;
					}
					tnf = chunkTnf;
				}
				if (cf) {
					// more chunks to come
					inChunk = true;
					continue;
				} else {
					inChunk = false;
				}

				String error = validateTnf(tnf, type, id, payload);
				if (error != null)
					throw new FormatException(error);
				records.add(new NdefRecord(tnf, type, id, payload));
				if (ignoreMbMe) // for parsing a single NdefRecord
					break;
			}
		} catch (BufferUnderflowException e) {
			throw new FormatException("expected more data", e);
		}
		return records.toArray(new NdefRecord[records.size()]);
	}

	private static void ensureSanePayloadSize(long size) throws FormatException {
		if (size > MAX_PAYLOAD_SIZE)
			throw new FormatException("payload above max limit: " + size + " > " + MAX_PAYLOAD_SIZE);
	}

	static String validateTnf(short tnf, byte[] type, byte[] id, byte[] payload) {
		switch (tnf) {
			case TNF_EMPTY:
				if (type.length != 0 || id.length != 0 || payload.length != 0)
					return "unexpected data in TNF_EMPTY record";
				return null;
			case TNF_WELL_KNOWN:
			case TNF_MIME_MEDIA:
			case TNF_ABSOLUTE_URI:
			case TNF_EXTERNAL_TYPE:
				return null;
			case TNF_UNKNOWN:
			case TNF_RESERVED:
				if (type.length != 0)
					return "unexpected type field in TNF_UNKNOWN or TNF_RESERVEd record";
				return null;
			case TNF_UNCHANGED:
				return "unexpected TNF_UNCHANGED in first chunk or logical record";
			default:
				return String.format("unexpected tnf value: 0x%02x", tnf);
		}
	}

	void writeToByteBuffer(ByteBuffer buffer, boolean mb, boolean me) {
		boolean sr = mPayload.length < 256;
		boolean il = mTnf == TNF_EMPTY ? true : mId.length > 0;

		byte flags = (byte)((mb ? FLAG_MB : 0) | (me ? FLAG_ME : 0) | (sr ? FLAG_SR : 0) | (il ? FLAG_IL : 0) | mTnf);
		buffer.put(flags);

		buffer.put((byte)mType.length);
		if (sr)
			buffer.put((byte)mPayload.length);
		else
			buffer.putInt(mPayload.length);
		if (il)
			buffer.put((byte)mId.length);

		buffer.put(mType);
		buffer.put(mId);
		buffer.put(mPayload);
	}

	int getByteLength() {
		int length = 3 + mType.length + mId.length + mPayload.length;

		boolean sr = mPayload.length < 256;
		boolean il = mTnf == TNF_EMPTY ? true : mId.length > 0;

		if (!sr)
			length += 3;
		if (il)
			length += 1;

		return length;
	}

	@Override
	public int describeContents() {
		return 0;
	}

	@Override
	public void writeToParcel(Parcel dest, int flags) {
		dest.writeInt(mTnf);
		dest.writeByteArray(mType);
		dest.writeByteArray(mId);
		dest.writeByteArray(mPayload);
	}

	public static final Parcelable.Creator<NdefRecord> CREATOR = new Parcelable.Creator<NdefRecord>() {
		@Override
		public NdefRecord createFromParcel(Parcel in) {
			short tnf = (short)in.readInt();
			byte[] type = in.createByteArray();
			byte[] id = in.createByteArray();
			byte[] payload = in.createByteArray();
			return new NdefRecord(tnf, type, id, payload);
		}

		@Override
		public NdefRecord[] newArray(int size) {
			return new NdefRecord[size];
		}
	};

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = 1;
		result = prime * result + Arrays.hashCode(mId);
		result = prime * result + Arrays.hashCode(mPayload);
		result = prime * result + mTnf;
		result = prime * result + Arrays.hashCode(mType);
		return result;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null || getClass() != obj.getClass())
			return false;
		NdefRecord other = (NdefRecord)obj;
		if (!Arrays.equals(mId, other.mId))
			return false;
		if (!Arrays.equals(mPayload, other.mPayload))
			return false;
		if (mTnf != other.mTnf)
			return false;
		return Arrays.equals(mType, other.mType);
	}

	@Override
	public String toString() {
		StringBuilder b = new StringBuilder(String.format("NdefRecord tnf=%X", mTnf));
		if (mType.length > 0)
			b.append(" type=").append(bytesToString(mType));
		if (mId.length > 0)
			b.append(" id=").append(bytesToString(mId));
		if (mPayload.length > 0)
			b.append(" payload=").append(bytesToString(mPayload));
		return b.toString();
	}

	private static StringBuilder bytesToString(byte[] bs) {
		StringBuilder s = new StringBuilder();
		for (byte b : bs)
			s.append(String.format("%02X", b));
		return s;
	}
}
