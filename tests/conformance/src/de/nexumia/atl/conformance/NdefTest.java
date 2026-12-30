package de.nexumia.atl.conformance;

import android.nfc.FormatException;
import android.nfc.NdefMessage;
import android.nfc.NdefRecord;
import android.nfc.tech.MifareUltralight;
import android.nfc.tech.Ndef;
import android.nfc.tech.NfcA;
import android.test.AndroidTestCase;
import java.util.Arrays;

/** NDEF messages as an app reads them from a tag, and the tag technologies an app asks for. */
public class NdefTest extends AndroidTestCase {
	private static byte[] bytes(int... values) {
		byte[] b = new byte[values.length];
		for (int i = 0; i < values.length; i++)
			b[i] = (byte)values[i];
		return b;
	}

	public void testParseMimeRecord() throws Exception {
		// MB ME SR, TNF 2, type "a/b", payload "hi"
		NdefMessage message = new NdefMessage(bytes(0xd2, 3, 2, 'a', '/', 'b', 'h', 'i'));
		NdefRecord[] records = message.getRecords();
		assertEquals(1, records.length);
		assertEquals(NdefRecord.TNF_MIME_MEDIA, records[0].getTnf());
		assertEquals("a/b", new String(records[0].getType(), "US-ASCII"));
		assertEquals("hi", new String(records[0].getPayload(), "US-ASCII"));
		assertEquals(0, records[0].getId().length);
		assertEquals("a/b", records[0].toMimeType());
	}

	public void testParseTwoRecordsWithId() throws Exception {
		// first: MB SR IL, well-known "U", id "x", payload 04 "a.de"; second: ME SR, TNF empty
		byte[] data = bytes(0x99, 1, 5, 1, 'U', 'x', 4, 'a', '.', 'd', 'e', 0x58, 0, 0, 0);
		NdefRecord[] records = new NdefMessage(data).getRecords();
		assertEquals(2, records.length);
		assertEquals("x", new String(records[0].getId(), "US-ASCII"));
		assertEquals("https://a.de", records[0].toUri().toString());
		assertEquals(NdefRecord.TNF_EMPTY, records[1].getTnf());
	}

	public void testParseErrors() {
		int[][] broken = {
			{0x52, 3, 2, 'a', '/', 'b', 'h', 'i'}, // no MB
			{0xd2, 3, 9, 'a', '/', 'b', 'h', 'i'}, // payload longer than the data
			{0xd2, 3, 2, 'a', '/', 'b', 'h', 'i', 0}, // trailing data
			{0xd6, 0, 0}, // TNF unchanged without a chunk
			{},
		};
		for (int[] data : broken) {
			try {
				new NdefMessage(bytes(data));
				fail("no FormatException for " + Arrays.toString(data));
			} catch (FormatException expected) {
			}
		}
	}

	public void testChunkedRecord() throws Exception {
		// MB CF SR type "T" payload "ab"; then ME SR TNF unchanged payload "cd"
		byte[] data = bytes(0xb1, 1, 2, 'T', 'a', 'b', 0x56, 0, 2, 'c', 'd');
		NdefRecord[] records = new NdefMessage(data).getRecords();
		assertEquals(1, records.length);
		assertEquals(NdefRecord.TNF_WELL_KNOWN, records[0].getTnf());
		assertEquals("abcd", new String(records[0].getPayload(), "US-ASCII"));
	}

	public void testBuildAndSerialize() throws Exception {
		NdefRecord mime = NdefRecord.createMime("Text/Plain", bytes('x'));
		assertEquals("text/plain", new String(mime.getType(), "US-ASCII"));
		NdefRecord uri = NdefRecord.createUri("https://www.example.org/a");
		assertTrue(Arrays.equals(NdefRecord.RTD_URI, uri.getType()));
		assertEquals(2, uri.getPayload()[0]); // "https://www."
		NdefRecord external = NdefRecord.createExternal("Example.org", "Card", null);
		assertEquals("example.org:card", new String(external.getType(), "US-ASCII"));
		NdefRecord text = NdefRecord.createTextRecord("en", "hi");
		assertTrue(Arrays.equals(bytes(2, 'e', 'n', 'h', 'i'), text.getPayload()));
		NdefRecord aar = NdefRecord.createApplicationRecord("org.example");
		assertEquals(NdefRecord.TNF_EXTERNAL_TYPE, aar.getTnf());

		NdefMessage message = new NdefMessage(mime, uri);
		byte[] data = message.toByteArray();
		assertEquals(message.getByteArrayLength(), data.length);
		assertEquals((byte)0x92, data[0]); // MB SR, TNF 2
		assertEquals(message, new NdefMessage(data));
		assertEquals(message.hashCode(), new NdefMessage(data).hashCode());

		// a payload of 256 bytes takes the long form
		NdefRecord big = new NdefRecord(NdefRecord.TNF_UNKNOWN, null, null, new byte[256]);
		byte[] long_form = new NdefMessage(new NdefRecord[] {big}).toByteArray();
		assertEquals(6 + 256, long_form.length);
		assertEquals((byte)0xc5, long_form[0]);
	}

	public void testRecordArguments() {
		try {
			new NdefRecord(NdefRecord.TNF_EMPTY, bytes('T'), null, null);
			fail();
		} catch (IllegalArgumentException expected) {
		}
		try {
			new NdefRecord(NdefRecord.TNF_UNCHANGED, null, null, null);
			fail();
		} catch (IllegalArgumentException expected) {
		}
		try {
			new NdefMessage(new NdefRecord[0]);
			fail();
		} catch (IllegalArgumentException expected) {
		}
		assertEquals(0, new NdefRecord(NdefRecord.TNF_UNKNOWN, null, null, null).getPayload().length);
	}

	public void testNormalizeMimeType() {
		assertEquals("text/plain", android.content.Intent.normalizeMimeType(" Text/Plain; charset=UTF-8"));
		assertNull(android.content.Intent.normalizeMimeType(null));
	}

	public void testTechnologyConstants() {
		assertEquals("org.nfcforum.ndef.type2", Ndef.NFC_FORUM_TYPE_2);
		assertEquals(4, MifareUltralight.PAGE_SIZE);
		assertEquals(1, MifareUltralight.TYPE_ULTRALIGHT);
		assertEquals("android.nfc.tech.NfcA", NfcA.class.getName());
	}
}
