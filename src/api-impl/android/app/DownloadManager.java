package android.app;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.util.Slog;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/* Downloads run in the app's own process, one thread each, and are forgotten when it ends.
 * There is no system download service, no notification and no resuming. */
public class DownloadManager {
	private static final String TAG = "DownloadManager";

	public static final String COLUMN_ID = "_id";
	public static final String COLUMN_TITLE = "title";
	public static final String COLUMN_DESCRIPTION = "description";
	public static final String COLUMN_URI = "uri";
	public static final String COLUMN_MEDIA_TYPE = "media_type";
	public static final String COLUMN_TOTAL_SIZE_BYTES = "total_size";
	public static final String COLUMN_LOCAL_URI = "local_uri";
	public static final String COLUMN_LOCAL_FILENAME = "local_filename";
	public static final String COLUMN_STATUS = "status";
	public static final String COLUMN_REASON = "reason";
	public static final String COLUMN_BYTES_DOWNLOADED_SO_FAR = "bytes_so_far";
	public static final String COLUMN_LAST_MODIFIED_TIMESTAMP = "last_modified_timestamp";
	public static final String COLUMN_MEDIAPROVIDER_URI = "mediaprovider_uri";

	public static final int STATUS_PENDING = 1 << 0;
	public static final int STATUS_RUNNING = 1 << 1;
	public static final int STATUS_PAUSED = 1 << 2;
	public static final int STATUS_SUCCESSFUL = 1 << 3;
	public static final int STATUS_FAILED = 1 << 4;

	public static final int ERROR_UNKNOWN = 1000;
	public static final int ERROR_FILE_ERROR = 1001;
	public static final int ERROR_UNHANDLED_HTTP_CODE = 1002;
	public static final int ERROR_HTTP_DATA_ERROR = 1004;
	public static final int ERROR_TOO_MANY_REDIRECTS = 1005;
	public static final int ERROR_INSUFFICIENT_SPACE = 1006;
	public static final int ERROR_DEVICE_NOT_FOUND = 1007;
	public static final int ERROR_CANNOT_RESUME = 1008;
	public static final int ERROR_FILE_ALREADY_EXISTS = 1009;

	public static final int PAUSED_WAITING_TO_RETRY = 1;
	public static final int PAUSED_WAITING_FOR_NETWORK = 2;
	public static final int PAUSED_QUEUED_FOR_WIFI = 3;
	public static final int PAUSED_UNKNOWN = 4;

	public static final String ACTION_DOWNLOAD_COMPLETE = "android.intent.action.DOWNLOAD_COMPLETE";
	public static final String ACTION_NOTIFICATION_CLICKED = "android.intent.action.DOWNLOAD_NOTIFICATION_CLICKED";
	public static final String ACTION_VIEW_DOWNLOADS = "android.intent.action.VIEW_DOWNLOADS";
	public static final String EXTRA_DOWNLOAD_ID = "extra_download_id";
	public static final String EXTRA_NOTIFICATION_CLICK_DOWNLOAD_IDS = "extra_click_download_ids";

	private static final String[] COLUMNS = {
	    COLUMN_ID, COLUMN_TITLE, COLUMN_DESCRIPTION, COLUMN_URI, COLUMN_MEDIA_TYPE, COLUMN_TOTAL_SIZE_BYTES,
	    COLUMN_LOCAL_URI, COLUMN_LOCAL_FILENAME, COLUMN_STATUS, COLUMN_REASON, COLUMN_BYTES_DOWNLOADED_SO_FAR,
	    COLUMN_LAST_MODIFIED_TIMESTAMP, COLUMN_MEDIAPROVIDER_URI};

	public static class Request {
		public static final int NETWORK_MOBILE = 1 << 0;
		public static final int NETWORK_WIFI = 1 << 1;
		public static final int VISIBILITY_VISIBLE = 0;
		public static final int VISIBILITY_VISIBLE_NOTIFY_COMPLETED = 1;
		public static final int VISIBILITY_HIDDEN = 2;
		public static final int VISIBILITY_VISIBLE_NOTIFY_ONLY_COMPLETION = 3;

		Uri uri;
		File destination;
		CharSequence title = "";
		CharSequence description = "";
		String mimeType;
		final Map<String, String> headers = new LinkedHashMap<String, String>();

		public Request(Uri uri) {
			if (uri == null)
				throw new NullPointerException();
			String scheme = uri.getScheme();
			if (scheme == null || (!scheme.equals("http") && !scheme.equals("https")))
				throw new IllegalArgumentException("Can only download HTTP/HTTPS URIs: " + uri);
			this.uri = uri;
		}

		public Request setAllowedNetworkTypes(int allowedNetworkTypes) { return this; }

		public Request setTitle(CharSequence title) {
			this.title = title;
			return this;
		}

		public Request setDescription(CharSequence description) {
			this.description = description;
			return this;
		}

		public Request setDestinationInExternalFilesDir(Context context, String dirType, String subPath) {
			destination = new File(context.getExternalFilesDir(dirType), subPath);
			return this;
		}

		/* ING's Wero pages save a PDF with it; the method was missing and the app ended */
		public Request setDestinationInExternalPublicDir(String dirType, String subPath) {
			destination = new File(Environment.getExternalStoragePublicDirectory(dirType), subPath);
			return this;
		}

		public Request setDestinationUri(Uri uri) {
			if (uri != null && "file".equals(uri.getScheme()))
				destination = new File(uri.getPath());
			return this;
		}

		public Request setMimeType(String mimeType) {
			this.mimeType = mimeType;
			return this;
		}

		public Request addRequestHeader(String header, String value) {
			if (header != null)
				headers.put(header, value == null ? "" : value);
			return this;
		}

		public Request setNotificationVisibility(int visibility) { return this; }

		public Request setAllowedOverMetered(boolean allow) { return this; }

		public Request setAllowedOverRoaming(boolean allow) { return this; }

		public Request setRequiresCharging(boolean requiresCharging) { return this; }

		public Request setRequiresDeviceIdle(boolean requiresDeviceIdle) { return this; }

		public Request setVisibleInDownloadsUi(boolean isVisible) { return this; }

		public Request setShowRunningNotification(boolean show) { return this; }

		public void allowScanningByMediaScanner() {}
	}

	public static class Query {
		long[] ids;
		int status;

		public Query setFilterByStatus(int status) {
			this.status = status;
			return this;
		}

		public Query setFilterById(long... ids) {
			this.ids = ids;
			return this;
		}
	}

	private static class Download {
		long id;
		Request request;
		File file;
		volatile int status = STATUS_PENDING;
		volatile int reason;
		volatile long total = -1;
		volatile long soFar;
		volatile long modified = System.currentTimeMillis();
		volatile String mimeType;
		volatile boolean removed;
	}

	private static final Map<Long, Download> downloads = new LinkedHashMap<Long, Download>();
	private static long nextId = 1;

	private final Context context;

	public DownloadManager() {
		this(null);
	}

	public DownloadManager(Context context) {
		this.context = context;
	}

	public long enqueue(Request request) {
		final Download download = new Download();
		download.request = request;
		download.mimeType = request.mimeType;
		File file = request.destination;
		if (file == null) {
			String name = request.uri.getLastPathSegment();
			File dir = context != null ? context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) : Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
			file = new File(dir, name == null || name.isEmpty() ? "download" : name);
		}
		download.file = file;
		synchronized (downloads) {
			download.id = nextId++;
			downloads.put(download.id, download);
		}
		Slog.i(TAG, "enqueue: download " + download.id + " to " + file);
		Thread thread = new Thread("DownloadManager-" + download.id) {
			@Override
			public void run() {
				fetch(download);
				if (!download.removed && context != null) {
					Intent intent = new Intent(ACTION_DOWNLOAD_COMPLETE);
					intent.setPackage(context.getPackageName());
					intent.putExtra(EXTRA_DOWNLOAD_ID, download.id);
					context.sendBroadcast(intent);
				}
			}
		};
		thread.setDaemon(true);
		thread.start();
		return download.id;
	}

	private static void fetch(Download download) {
		HttpURLConnection connection = null;
		File file = download.file;
		try {
			File dir = file.getParentFile();
			if (dir != null)
				dir.mkdirs();
			connection = (HttpURLConnection) new URL(download.request.uri.toString()).openConnection();
			for (Map.Entry<String, String> header : download.request.headers.entrySet())
				connection.addRequestProperty(header.getKey(), header.getValue());
			connection.setConnectTimeout(30000);
			connection.setReadTimeout(60000);
			download.status = STATUS_RUNNING;
			int code = connection.getResponseCode();
			if (code < 200 || code >= 300) {
				Slog.w(TAG, "download " + download.id + ": HTTP status " + code);
				download.reason = code;
				download.status = STATUS_FAILED;
				return;
			}
			download.total = connection.getContentLengthLong();
			if (download.mimeType == null && connection.getContentType() != null)
				download.mimeType = connection.getContentType().split(";")[0].trim();
			try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(file)) {
				byte[] buffer = new byte[65536];
				int n;
				while ((n = in.read(buffer)) > 0) {
					if (download.removed)
						break;
					out.write(buffer, 0, n);
					download.soFar += n;
				}
			}
			if (download.removed) {
				file.delete();
				return;
			}
			if (download.total < 0)
				download.total = download.soFar;
			download.modified = System.currentTimeMillis();
			download.status = STATUS_SUCCESSFUL;
		} catch (java.io.FileNotFoundException e) {
			Slog.w(TAG, "download " + download.id + " failed: " + e);
			download.reason = ERROR_FILE_ERROR;
			download.status = STATUS_FAILED;
		} catch (Exception e) {
			Slog.w(TAG, "download " + download.id + " failed: " + e);
			file.delete();
			download.reason = ERROR_HTTP_DATA_ERROR;
			download.status = STATUS_FAILED;
		} finally {
			if (connection != null)
				connection.disconnect();
		}
	}

	public Cursor query(Query query) {
		MatrixCursor cursor = new MatrixCursor(COLUMNS);
		List<Download> list;
		synchronized (downloads) {
			list = new ArrayList<Download>(downloads.values());
		}
		for (Download download : list) {
			int status = download.status;
			if (query != null && query.status != 0 && (query.status & status) == 0)
				continue;
			if (query != null && query.ids != null) {
				boolean wanted = false;
				for (long id : query.ids)
					wanted |= id == download.id;
				if (!wanted)
					continue;
			}
			cursor.addRow(new Object[] {
			    download.id, download.request.title.toString(), download.request.description.toString(),
			    download.request.uri.toString(), download.mimeType, download.total,
			    Uri.fromFile(download.file).toString(), download.file.getPath(), status, download.reason,
			    download.soFar, download.modified, null});
		}
		return cursor;
	}

	public int remove(long... ids) {
		int count = 0;
		synchronized (downloads) {
			for (long id : ids) {
				Download download = downloads.remove(id);
				if (download == null)
					continue;
				download.removed = true;
				if (download.status == STATUS_SUCCESSFUL || download.status == STATUS_FAILED)
					download.file.delete();
				count++;
			}
		}
		return count;
	}

	public Uri getUriForDownloadedFile(long id) {
		Download download;
		synchronized (downloads) {
			download = downloads.get(id);
		}
		return download != null && download.status == STATUS_SUCCESSFUL ? Uri.fromFile(download.file) : null;
	}

	public String getMimeTypeForDownloadedFile(long id) {
		Download download;
		synchronized (downloads) {
			download = downloads.get(id);
		}
		return download != null && download.status == STATUS_SUCCESSFUL ? download.mimeType : null;
	}
}
