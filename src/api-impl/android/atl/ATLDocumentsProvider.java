package android.atl;

import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.Document;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.io.FileNotFoundException;
import java.net.URLConnection;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/* The files the user picks in ATL's file dialog (ACTION_GET_CONTENT, ACTION_OPEN_DOCUMENT,
 * ACTION_CREATE_DOCUMENT, ACTION_OPEN_DOCUMENT_TREE), handed to the app as content:// URIs as
 * DocumentsUI does on Android: apps read name and size through OpenableColumns, the type through
 * getType() and the data through openInputStream()/openFileDescriptor(), and many refuse file://.
 * The document id is the file's absolute path (in a Flatpak the document portal's path), which the
 * app's own process can open anyway, so the URI grants nothing new and stays valid after a restart
 * like a persisted URI permission. */
public class ATLDocumentsProvider extends ContentProvider {
	public static final String AUTHORITY = "android.atl.documents";

	private static final String[] DEFAULT_PROJECTION = {
	    Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE, Document.COLUMN_DISPLAY_NAME,
	    Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS, Document.COLUMN_SIZE};

	public static Uri documentUri(File file) {
		return new Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT).authority(AUTHORITY)
		    .appendPath("document").appendPath(file.getAbsolutePath()).build();
	}

	public static Uri treeUri(File dir) {
		return new Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT).authority(AUTHORITY)
		    .appendPath("tree").appendPath(dir.getAbsolutePath()).build();
	}

	/* document/<id>, tree/<tree id>, tree/<tree id>/document/<id>, each optionally /children */
	private static File fileOf(Uri uri) throws FileNotFoundException {
		List<String> segments = uri.getPathSegments();
		String id = null;
		if (segments.size() >= 2 && "document".equals(segments.get(0)))
			id = segments.get(1);
		else if (segments.size() >= 4 && "tree".equals(segments.get(0)) && "document".equals(segments.get(2)))
			id = segments.get(3);
		else if (segments.size() >= 2 && "tree".equals(segments.get(0)))
			id = segments.get(1);
		if (id == null || !id.startsWith("/"))
			throw new FileNotFoundException("no document in " + uri);
		return new File(id);
	}

	private static boolean isChildren(Uri uri) {
		List<String> segments = uri.getPathSegments();
		return segments.size() >= 3 && "children".equals(segments.get(segments.size() - 1));
	}

	static String typeOf(File file) {
		if (file.isDirectory())
			return Document.MIME_TYPE_DIR;
		String name = file.getName();
		int dot = name.lastIndexOf('.');
		String type = null;
		if (dot >= 0) {
			type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot + 1).toLowerCase(Locale.ROOT));
		}
		if (type == null)
			type = URLConnection.guessContentTypeFromName(name);
		return type != null ? type : "application/octet-stream";
	}

	private static void addRow(MatrixCursor cursor, String[] projection, File file) {
		Object[] row = new Object[projection.length];
		for (int i = 0; i < projection.length; i++) {
			switch (projection[i]) {
				case Document.COLUMN_DOCUMENT_ID:
					row[i] = file.getAbsolutePath();
					break;
				case Document.COLUMN_DISPLAY_NAME:
					row[i] = file.getName();
					break;
				case Document.COLUMN_MIME_TYPE:
					row[i] = typeOf(file);
					break;
				case Document.COLUMN_SIZE:
					row[i] = file.isDirectory() ? null : (Object)file.length();
					break;
				case Document.COLUMN_LAST_MODIFIED:
					row[i] = file.lastModified();
					break;
				case Document.COLUMN_FLAGS: {
					int flags = 0;
					if (file.canWrite() && !file.isDirectory())
						flags |= Document.FLAG_SUPPORTS_WRITE;
					File parent = file.getParentFile();
					if (parent != null && parent.canWrite())
						flags |= Document.FLAG_SUPPORTS_DELETE;
					row[i] = flags;
					break;
				}
				case "_data": /* not offered by DocumentsUI's providers; apps that look for a path still get one */
					row[i] = file.getAbsolutePath();
					break;
				default:
					row[i] = null;
			}
		}
		cursor.addRow(row);
	}

	@Override
	public boolean onCreate() {
		return true;
	}

	@Override
	public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
		if (projection == null)
			projection = DEFAULT_PROJECTION;
		File file;
		try {
			file = fileOf(uri);
		} catch (FileNotFoundException e) {
			return null;
		}
		MatrixCursor cursor = new MatrixCursor(projection);
		if (isChildren(uri)) {
			File[] children = file.listFiles();
			if (children != null) {
				Arrays.sort(children);
				for (File child : children)
					addRow(cursor, projection, child);
			}
		} else if (file.exists()) {
			addRow(cursor, projection, file);
		}
		return cursor;
	}

	@Override
	public String getType(Uri uri) {
		try {
			File file = fileOf(uri);
			return file.exists() ? typeOf(file) : null;
		} catch (FileNotFoundException e) {
			return null;
		}
	}

	@Override
	public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
		File file = fileOf(uri);
		if (file.isDirectory())
			throw new FileNotFoundException("is a directory: " + file);
		return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode));
	}

	@Override
	public Uri insert(Uri uri, ContentValues values) {
		return null;
	}

	@Override
	public int delete(Uri uri, String selection, String[] selectionArgs) {
		try {
			return fileOf(uri).delete() ? 1 : 0;
		} catch (FileNotFoundException e) {
			return 0;
		}
	}

	@Override
	public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
		return 0;
	}
}
