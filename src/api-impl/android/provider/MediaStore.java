package android.provider;

import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.IOException;

public class MediaStore {

	public static final String AUTHORITY = "media";
	public static final String ACTION_PICK_IMAGES = "android.provider.action.PICK_IMAGES";
	public static final String EXTRA_PICK_IMAGES_MAX = "android.provider.extra.PICK_IMAGES_MAX";

	/* API 33: as many as Android's photo picker allows */
	public static int getPickImagesMaxLimit() {
		return 100;
	}

	public static android.net.Uri setRequireOriginal(android.net.Uri uri) {
		return uri;
	}
	public static final String VOLUME_INTERNAL = "internal";
	public static final String VOLUME_EXTERNAL = "external";
	public static final String VOLUME_EXTERNAL_PRIMARY = "external_primary";

	private static Uri contentUri(String volumeName, String path) {
		return Uri.parse("content://media/" + volumeName + "/" + path);
	}

	public interface MediaColumns {
		String _ID = "_id";
		String DATA = "_data";
		String SIZE = "_size";
		String DISPLAY_NAME = "_display_name";
		String TITLE = "title";
		String DATE_ADDED = "date_added";
		String DATE_MODIFIED = "date_modified";
		String DATE_TAKEN = "datetaken";
		String MIME_TYPE = "mime_type";
		String RELATIVE_PATH = "relative_path";
		String IS_PENDING = "is_pending";
		String VOLUME_NAME = "volume_name";
		String BUCKET_ID = "bucket_id";
		String BUCKET_DISPLAY_NAME = "bucket_display_name";
		String ORIENTATION = "orientation";
		String WIDTH = "width";
		String HEIGHT = "height";
		String DURATION = "duration";
	}

	public static class Images {

		public static class Media {

			public static final Uri EXTERNAL_CONTENT_URI = Uri.parse("content://media/external/images/media");
			public static final Uri INTERNAL_CONTENT_URI = Uri.parse("content://media/internal/images/media");

			public static Uri getContentUri(String volumeName) {
				return contentUri(volumeName, "images/media");
			}

			public static Uri getContentUri(String volumeName, long id) {
				return contentUri(volumeName, "images/media/" + id);
			}
		}

		public static class Thumbnails {

			public static final Uri EXTERNAL_CONTENT_URI = Uri.parse("content://media/external/images/media");

			public static Cursor queryMiniThumbnail(ContentResolver contentResolver, long id, int kind, String[] projection) {
				return null;
			}

			public static Bitmap getThumbnail(ContentResolver contentResolver, long imageId, long groupId, int kind, BitmapFactory.Options options) throws IOException {
				Uri uri = Media.EXTERNAL_CONTENT_URI.buildUpon().appendPath(String.valueOf(imageId)).build();
				try (ParcelFileDescriptor fd = contentResolver.openFileDescriptor(uri, "r")) {
					return BitmapFactory.decodeFileDescriptor(fd.getFileDescriptor(), null, options);
				}
			}
		}
	}

	public static class Video {

		public static class Media {

			public static final Uri EXTERNAL_CONTENT_URI = Uri.parse("content://media/external/video/media");
			public static final Uri INTERNAL_CONTENT_URI = Uri.parse("content://media/internal/video/media");

			public static Uri getContentUri(String volumeName) {
				return contentUri(volumeName, "video/media");
			}

			public static Uri getContentUri(String volumeName, long id) {
				return contentUri(volumeName, "video/media/" + id);
			}
		}

		public static class Thumbnails {

			public static final Uri EXTERNAL_CONTENT_URI = Uri.parse("content://media/external/video/media");

			public static Bitmap getThumbnail(ContentResolver contentResolver, long videoId, int kind, BitmapFactory.Options options) throws IOException {
				Uri uri = Media.EXTERNAL_CONTENT_URI.buildUpon().appendPath(String.valueOf(videoId)).build();
				try (ParcelFileDescriptor fd = contentResolver.openFileDescriptor(uri, "r")) {
					return BitmapFactory.decodeFileDescriptor(fd.getFileDescriptor(), null, options);
				}
			}
		}
	}

	public static class Audio {

		public static class Media {

			public static final Uri EXTERNAL_CONTENT_URI = Uri.parse("content://media/external/audio/media");
			public static final Uri INTERNAL_CONTENT_URI = Uri.parse("content://media/internal/audio/media");

			public static Uri getContentUri(String volumeName) {
				return contentUri(volumeName, "audio/media");
			}

			public static Uri getContentUri(String volumeName, long id) {
				return contentUri(volumeName, "audio/media/" + id);
			}
		}

		public static class Artists {
			public static final Uri EXTERNAL_CONTENT_URI = Uri.parse("content://media/external/audio/artists");
		}

		public static class Albums {
			public static final Uri EXTERNAL_CONTENT_URI = Uri.parse("content://media/external/audio/albums");
		}

		public static class Genres {
			public static final Uri EXTERNAL_CONTENT_URI = Uri.parse("content://media/external/audio/genres");
		}
	}

	public static class Files {

		public static Uri getContentUri(String volumeName) {
			return contentUri(volumeName, "file");
		}

		public static Uri getContentUri(String volumeName, long id) {
			return contentUri(volumeName, "file/" + id);
		}
	}

	public static final class Downloads {

		public static final Uri EXTERNAL_CONTENT_URI = Uri.parse("content://media/external/downloads");
		public static final Uri INTERNAL_CONTENT_URI = Uri.parse("content://media/internal/downloads");

		public static Uri getContentUri(String volumeName) {
			return contentUri(volumeName, "downloads");
		}

		public static Uri getContentUri(String volumeName, long id) {
			return contentUri(volumeName, "downloads/" + id);
		}
	}
}
