package android.atl;

import android.atl.annotation.Export;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;

public class ATLMediaContentProvider extends ContentProvider {

	/* Files the app added with insert(). Android writes them into shared storage; here the user picks
	 * the place in a save dialog, as a sandboxed app cannot write there without asking. */
	private static class Inserted {
		final long id;
		final File file;
		final ContentValues values;

		Inserted(long id, File file, ContentValues values) {
			this.id = id;
			this.file = file;
			this.values = values;
		}
	}
	private final HashMap<Long, Inserted> inserted = new HashMap<>();
	private long nextId = 1000000;

	boolean waitingForFileChooser = false;
	File selectedFile = null;
	long timestamp = 0;

	@Export
	void setSelectedFile(String selectedFile) {
		this.selectedFile = selectedFile == null ? null : new File(selectedFile);
		this.waitingForFileChooser = false;
		this.timestamp = System.currentTimeMillis();
		synchronized (this) {
			notifyAll();
		}
	}

	private void openFileChooser() {
		if (!waitingForFileChooser) {
			waitingForFileChooser = true;
			new Handler(Looper.getMainLooper()).post(new Runnable() {
				@Override
				public void run() {
					native_open_media_folder();
				}
			});
		}
		synchronized (this) {
			try {
				while (waitingForFileChooser) {
					wait();
				}
			} catch (InterruptedException e) {
				e.printStackTrace();
			}
		}
	}

	private Inserted findInserted(Uri uri) {
		try {
			synchronized (inserted) {
				return inserted.get(Long.parseLong(uri.getLastPathSegment()));
			}
		} catch (NumberFormatException | NullPointerException e) {
			return null;
		}
	}

	private static Object column(Inserted entry, String name) {
		switch (name) {
			case "_id":
				return entry.id;
			case "_data":
				return entry.file.getPath();
			case "_display_name":
				return entry.file.getName();
			case "title": {
				String title = entry.file.getName();
				return title.lastIndexOf('.') > 0 ? title.substring(0, title.lastIndexOf('.')) : title;
			}
			case "_size":
				return entry.file.length();
			case "date_modified":
				return entry.file.lastModified() / 1000;
			case "is_pending":
				return entry.values.getAsInteger("is_pending") != null ? entry.values.getAsInteger("is_pending") : 0;
			default:
				return entry.values.get(name);
		}
	}

	@Override
	public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
		Inserted entry = findInserted(uri);
		if (entry != null) {
			if (projection == null)
				projection = new String[] {"_id", "_data", "_display_name", "_size", "mime_type", "relative_path", "is_pending"};
			MatrixCursor cursor = new MatrixCursor(projection);
			Object[] row = new Object[projection.length];
			for (int i = 0; i < projection.length; i++)
				row[i] = column(entry, projection[i]);
			cursor.addRow(row);
			return cursor;
		}
		if (selectionArgs != null && selectionArgs.length > 0 && selectedFile != null) {
			// The app probably wants to query info about the specific file. Don't show a new file chooser
			timestamp = System.currentTimeMillis();
		}
		// if we haven't selected a file, open the file chooser
		if (!"0".equals(uri.getLastPathSegment()) && timestamp + 1000 < System.currentTimeMillis()) {
			openFileChooser();
		}
		MatrixCursor cursor = new MatrixCursor(projection);
		Object[] row = new Object[projection.length];
		if (uri.getQueryParameter("distinct") != null) {
			for (int i = 0; i < projection.length; i++) {
				switch (projection[i]) {
					case "bucket_display_name":
						row[i] = "files";
						break;
					case "bucket_id":
						row[i] = 0;
						break;
				}
			}
		} else {
			for (int i = 0; i < projection.length; i++) {
				switch (projection[i]) {
					case "_id":
						row[i] = 0;
						break;
					case "_data":
					case "title":
						row[i] = selectedFile.getName();
						break;
					case "mime_type":
						row[i] = getType(uri);
						break;
					case "media_type":
						if (getType(uri).startsWith("image/"))
							row[i] = 1;
						else if (getType(uri).startsWith("audio/"))
							row[i] = 2;
						else if (getType(uri).startsWith("video/"))
							row[i] = 3;
						else
							row[i] = 0;
						break;
					case "date_modified":
					case "datetaken":
						row[i] = selectedFile.lastModified();
						break;
					case "orientation":
						row[i] = 0;
						break;
					case "_size":
						row[i] = selectedFile.length();
						break;
				}
			}
		}
		cursor.addRow(row);
		return cursor;
	}

	@Override
	public String getType(Uri uri) {
		Inserted entry = findInserted(uri);
		if (entry != null)
			return entry.values.getAsString("mime_type");
		try {
			return Files.probeContentType(selectedFile.toPath());
		} catch (IOException e) {
			e.printStackTrace();
			return "application/octet-stream";
		}
	}

	@Override
	public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
		Inserted entry = findInserted(uri);
		if (entry != null)
			return ParcelFileDescriptor.open(entry.file, ParcelFileDescriptor.parseMode(mode));
		return ParcelFileDescriptor.open(selectedFile, ParcelFileDescriptor.parseMode(mode));
	}

	/* the top folder of the collection when the app gives no RELATIVE_PATH, as MediaProvider does */
	private static String defaultFolder(Uri uri, String mimeType) {
		String path = uri.getPath() != null ? uri.getPath() : "";
		if (path.contains("/images/") || (path.contains("/file") && mimeType != null && mimeType.startsWith("image/")))
			return "Pictures";
		if (path.contains("/video/") || (path.contains("/file") && mimeType != null && mimeType.startsWith("video/")))
			return "Movies";
		if (path.contains("/audio/") || (path.contains("/file") && mimeType != null && mimeType.startsWith("audio/")))
			return "Music";
		return "Download";
	}

	@Override
	public Uri insert(Uri uri, ContentValues values) {
		ContentValues copy = values != null ? new ContentValues(values) : new ContentValues();
		String mimeType = copy.getAsString("mime_type");
		String name = copy.getAsString("_display_name");
		if (name == null || name.isEmpty())
			name = copy.getAsString("title");
		if (name == null || name.isEmpty())
			name = String.valueOf(System.currentTimeMillis() / 1000);
		// like MediaProvider: the extension of the MIME type is added when the name has none that fits
		String extension = mimeType != null ? MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) : null;
		if (extension != null) {
			String current = name.lastIndexOf('.') > 0 ? name.substring(name.lastIndexOf('.') + 1) : null;
			if (current == null || !mimeType.equals(MimeTypeMap.getSingleton().getMimeTypeFromExtension(current.toLowerCase())))
				name = name + "." + extension;
		}
		String folder = copy.getAsString("relative_path");
		if (folder == null || folder.isEmpty())
			folder = defaultFolder(uri, mimeType);
		String path = ATLSaveDialog.choosePath(name, mimeType, folder);
		if (path == null) // cancelled: Android's insert returns null when it cannot add the row
			return null;
		File file = new File(path);
		try {
			file.createNewFile();
		} catch (IOException e) {
			e.printStackTrace();
		}
		long id;
		synchronized (inserted) {
			id = nextId++;
			inserted.put(id, new Inserted(id, file, copy));
		}
		return uri.buildUpon().appendPath(String.valueOf(id)).build();
	}

	@Override
	public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
		Inserted entry = findInserted(uri);
		if (entry == null)
			return 0;
		// IS_PENDING and other columns; renaming or moving the chosen file is not done
		if (values != null)
			entry.values.putAll(values);
		return 1;
	}

	@Override
	public int delete(Uri uri, String selection, String[] selectionArgs) {
		Inserted entry = findInserted(uri);
		if (entry == null)
			return 0;
		synchronized (inserted) {
			inserted.remove(entry.id);
		}
		return entry.file.delete() ? 1 : 0;
	}

	private native void native_open_media_folder();
}
