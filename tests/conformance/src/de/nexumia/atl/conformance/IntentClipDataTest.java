package de.nexumia.atl.conformance;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import junit.framework.TestCase;

/* a picker's result with several files: the URIs are in the Intent's ClipData
 * (androidx GetMultipleContents and OpenMultipleDocuments read them from there) */
public class IntentClipDataTest extends TestCase {
	public void testClipDataKeepsUris() {
		Uri a = Uri.parse("content://x.documents/document/a");
		Uri b = Uri.parse("content://x.documents/document/b");
		ClipData clip = new ClipData(null, new String[] {"text/plain"}, new ClipData.Item(a));
		clip.addItem(new ClipData.Item(b));
		Intent intent = new Intent();
		assertNull(intent.getClipData());
		intent.setClipData(clip);
		assertNull(intent.getData());
		assertEquals(2, intent.getClipData().getItemCount());
		assertEquals(a, intent.getClipData().getItemAt(0).getUri());
		assertEquals(b, intent.getClipData().getItemAt(1).getUri());
		assertEquals("text/plain", intent.getClipData().getDescription().getMimeType(0));
	}

	public void testCopyKeepsClipData() {
		Intent intent = new Intent();
		intent.setClipData(ClipData.newRawUri(null, Uri.parse("content://x.documents/document/a")));
		Intent copy = new Intent(intent);
		assertNotNull(copy.getClipData());
		assertEquals(Uri.parse("content://x.documents/document/a"), copy.getClipData().getItemAt(0).getUri());
	}

	public void testGrantFlags() {
		assertEquals(0x1, Intent.FLAG_GRANT_READ_URI_PERMISSION);
		assertEquals(0x2, Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
		assertEquals(0x40, Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
		assertEquals(0x80, Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
	}
}
