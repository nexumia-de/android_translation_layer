package de.nexumia.atl.conformance;

import android.provider.MediaStore;
import junit.framework.TestCase;

public class MediaStoreTest extends TestCase {
	public void testContentUris() {
		assertEquals("content://media/external_primary/images/media", MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY).toString());
		assertEquals(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL));
		assertEquals(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaStore.Video.Media.getContentUri("external"));
		assertEquals(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, MediaStore.Audio.Media.getContentUri("external"));
		assertEquals("content://media/external/file", MediaStore.Files.getContentUri("external").toString());
		assertEquals("content://media/external/downloads", MediaStore.Downloads.EXTERNAL_CONTENT_URI.toString());
		assertEquals("content://media/external_primary/video/media/42", MediaStore.Video.Media.getContentUri("external_primary", 42).toString());
	}
}
