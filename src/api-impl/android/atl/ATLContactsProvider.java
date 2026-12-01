package android.atl;

import android.content.ContentProvider;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.util.Slog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/* content://com.android.contacts in an app's own Flatpak: Contact Scopes (GrapheneOS' model,
 * docs/hardening-roadmap.md phase 4). With READ_CONTACTS the app sees only the contacts the user
 * picked for it in App info; the host's permission service reads them from evolution-data-server
 * (ATLPermissions.scopedContacts). They are loaded into an in-memory SQLite database shaped like
 * ContactsProvider2's tables, so the app's own selections, projections and sort orders work as on
 * Android. Writing is never saved: with WRITE_CONTACTS it is accepted and dropped, without it
 * refused as on Android. Photos and accounts are never shown. */
public class ATLContactsProvider extends ContentProvider {
	private static final String TAG = "ATLContactsProvider";
	public static final String AUTHORITY = "com.android.contacts";
	private static final String READ = "android.permission.READ_CONTACTS";
	private static final String WRITE = "android.permission.WRITE_CONTACTS";
	private static final String PHONE = "vnd.android.cursor.item/phone_v2";
	private static final String EMAIL = "vnd.android.cursor.item/email_v2";
	private static final String NAME = "vnd.android.cursor.item/name";
	private static final long CACHE_MS = 3000;

	static final class Value {
		int type;
		String value;
		String label;
	}

	static final class Contact {
		long id;
		String displayName, given, family;
		List<Value> phones = new ArrayList<>();
		List<Value> emails = new ArrayList<>();
	}

	private List<Contact> cached;
	private long cachedAt;

	@Override
	public boolean onCreate() {
		return true;
	}

	/* the picked contacts, null when READ_CONTACTS is not granted */
	private synchronized List<Contact> contacts() {
		long now = System.currentTimeMillis();
		if (cached != null && now - cachedAt < CACHE_MS)
			return cached;
		if (!ATLPermissions.check(READ))
			return null;
		cached = parse(ATLPermissions.scopedContacts());
		cachedAt = now;
		return cached;
	}

	/* the flat list from the service: "C", id, display, given, family, then "P"/"E", type, value, label */
	static List<Contact> parse(String[] flat) {
		List<Contact> list = new ArrayList<>();
		Contact c = null;
		for (int i = 0; flat != null && i < flat.length;) {
			String kind = flat[i];
			if ("C".equals(kind) && i + 4 < flat.length) {
				c = new Contact();
				c.id = Long.parseLong(flat[i + 1]);
				c.displayName = flat[i + 2];
				c.given = flat[i + 3];
				c.family = flat[i + 4];
				list.add(c);
				i += 5;
			} else if (("P".equals(kind) || "E".equals(kind)) && c != null && i + 3 < flat.length) {
				Value v = new Value();
				v.type = Integer.parseInt(flat[i + 1]);
				v.value = flat[i + 2];
				v.label = flat[i + 3].isEmpty() ? null : flat[i + 3];
				("P".equals(kind) ? c.phones : c.emails).add(v);
				i += 4;
			} else {
				break;
			}
		}
		return list;
	}

	/* -------- the database -------- */

	private static final String CONTACT_COLUMNS =
	    "display_name TEXT, display_name_primary TEXT, display_name_alt TEXT, display_name_source INTEGER, " +
	    "display_name_reverse TEXT, phonetic_name TEXT, phonetic_name_style INTEGER, " +
	    "lookup TEXT, photo_id INTEGER, photo_file_id INTEGER, photo_uri TEXT, photo_thumb_uri TEXT, " +
	    "starred INTEGER, pinned INTEGER, in_visible_group INTEGER, in_default_directory INTEGER, " +
	    "has_phone_number INTEGER, is_user_profile INTEGER, times_contacted INTEGER, last_time_contacted INTEGER, " +
	    "contact_last_updated_timestamp INTEGER, custom_ringtone TEXT, send_to_voicemail INTEGER, " +
	    "phonebook_label TEXT, phonebook_bucket INTEGER, phonebook_label_alt TEXT, phonebook_bucket_alt INTEGER, " +
	    "sort_key TEXT, sort_key_alt TEXT, name_raw_contact_id INTEGER, contact_presence INTEGER, " +
	    "contact_chat_capability INTEGER, contact_status TEXT, contact_status_ts INTEGER, contact_status_res_package TEXT, " +
	    "contact_status_label INTEGER, contact_status_icon INTEGER";
	private static final String RAW_COLUMNS =
	    "account_name TEXT, account_type TEXT, account_type_and_data_set TEXT, data_set TEXT, sourceid TEXT, " +
	    "version INTEGER, dirty INTEGER, deleted INTEGER, aggregation_mode INTEGER, raw_contact_is_read_only INTEGER, " +
	    "raw_contact_is_user_profile INTEGER, backup_id TEXT, metadata_dirty INTEGER, " +
	    "sync1 TEXT, sync2 TEXT, sync3 TEXT, sync4 TEXT";

	private static SQLiteDatabase build(List<Contact> contacts) {
		SQLiteDatabase db = SQLiteDatabase.create(null);
		db.execSQL("CREATE TABLE contacts (_id INTEGER PRIMARY KEY, " + CONTACT_COLUMNS + ")");
		db.execSQL("CREATE TABLE raw_contacts (_id INTEGER PRIMARY KEY, contact_id INTEGER, " + CONTACT_COLUMNS + ", " + RAW_COLUMNS + ")");
		StringBuilder dataColumns = new StringBuilder();
		for (int i = 1; i <= 15; i++)
			dataColumns.append("data").append(i).append(i == 15 ? " BLOB, " : " TEXT, ");
		db.execSQL("CREATE TABLE data (_id INTEGER PRIMARY KEY, raw_contact_id INTEGER, contact_id INTEGER, mimetype TEXT, " +
		           dataColumns + "is_primary INTEGER, is_super_primary INTEGER, is_read_only INTEGER, data_version INTEGER, " +
		           "res_package TEXT, data_sync1 TEXT, data_sync2 TEXT, data_sync3 TEXT, data_sync4 TEXT, " +
		           "carrier_presence INTEGER, preferred_phone_account_component_name TEXT, preferred_phone_account_id TEXT, " +
		           "mode INTEGER, chat_capability INTEGER, status TEXT, status_res_package TEXT, status_label INTEGER, " +
		           "status_icon INTEGER, status_ts INTEGER, group_sourceid TEXT, " +
		           CONTACT_COLUMNS + ", " + RAW_COLUMNS + ")");
		// RawContactsEntity: one row per data row, _id is the raw contact's
		db.execSQL("CREATE VIEW raw_contact_entities AS SELECT *, _id AS data_id, raw_contact_id AS _id FROM data");
		db.beginTransaction();
		try {
			for (Contact c : contacts)
				insert(db, c);
			db.setTransactionSuccessful();
		} finally {
			db.endTransaction();
		}
		return db;
	}

	private static void contactValues(ContentValues v, Contact c) {
		String alt = c.family != null && !c.family.isEmpty() && c.given != null && !c.given.isEmpty() ? c.family + ", " + c.given : c.displayName;
		String label = c.displayName.isEmpty() ? "#" : c.displayName.substring(0, c.displayName.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
		v.put("display_name", c.displayName);
		v.put("display_name_primary", c.displayName);
		v.put("display_name_alt", alt);
		v.put("display_name_reverse", alt);
		v.put("display_name_source", c.given.isEmpty() && c.family.isEmpty() ? 10 : 40); // NICKNAME-ish, STRUCTURED_NAME
		v.put("lookup", lookupKey(c.id));
		v.put("starred", 0);
		v.put("pinned", 0);
		v.put("in_visible_group", 1);
		v.put("in_default_directory", 1);
		v.put("has_phone_number", c.phones.isEmpty() ? 0 : 1);
		v.put("is_user_profile", 0);
		v.put("times_contacted", 0);
		v.put("last_time_contacted", 0);
		v.put("contact_last_updated_timestamp", 0);
		v.put("send_to_voicemail", 0);
		v.put("phonebook_label", label);
		v.put("phonebook_label_alt", label);
		v.put("phonebook_bucket", 0);
		v.put("phonebook_bucket_alt", 0);
		v.put("sort_key", c.displayName);
		v.put("sort_key_alt", alt);
		v.put("name_raw_contact_id", c.id);
	}

	private static void rawValues(ContentValues v) {
		v.put("version", 1);
		v.put("dirty", 0);
		v.put("deleted", 0);
		v.put("aggregation_mode", 0);
		v.put("raw_contact_is_read_only", 1);
		v.put("raw_contact_is_user_profile", 0);
		v.put("metadata_dirty", 0);
	}

	private static void insert(SQLiteDatabase db, Contact c) {
		ContentValues v = new ContentValues();
		v.put("_id", c.id);
		contactValues(v, c);
		db.insertOrThrow("contacts", null, v);
		v.put("contact_id", c.id);
		rawValues(v);
		db.insertOrThrow("raw_contacts", null, v);
		v.remove("_id");
		v.put("raw_contact_id", c.id);
		v.put("is_read_only", 1);
		v.put("data_version", 1);
		long n = 0;
		/* data ids: contact id * 256 + n (contact ids are below 2^40) */
		ContentValues name = new ContentValues(v);
		name.put("_id", c.id * 256 + n++);
		name.put("mimetype", NAME);
		name.put("data1", c.displayName);
		name.put("data2", c.given.isEmpty() ? null : c.given);
		name.put("data3", c.family.isEmpty() ? null : c.family);
		name.put("is_primary", 0);
		name.put("is_super_primary", 0);
		db.insertOrThrow("data", null, name);
		boolean first = true;
		for (Value p : c.phones) {
			ContentValues row = new ContentValues(v);
			row.put("_id", c.id * 256 + n++);
			row.put("mimetype", PHONE);
			row.put("data1", p.value);
			row.put("data2", p.type);
			row.put("data3", p.label);
			row.put("data4", normalize(p.value));
			row.put("is_primary", first ? 1 : 0);
			row.put("is_super_primary", first ? 1 : 0);
			first = false;
			db.insertOrThrow("data", null, row);
		}
		first = true;
		for (Value e : c.emails) {
			ContentValues row = new ContentValues(v);
			row.put("_id", c.id * 256 + n++);
			row.put("mimetype", EMAIL);
			row.put("data1", e.value);
			row.put("data2", e.type);
			row.put("data3", e.label);
			row.put("is_primary", first ? 1 : 0);
			row.put("is_super_primary", first ? 1 : 0);
			first = false;
			db.insertOrThrow("data", null, row);
		}
	}

	static String lookupKey(long id) {
		return "atl" + id;
	}

	/* digits and a leading + */
	static String normalize(String number) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < number.length(); i++) {
			char ch = number.charAt(i);
			if (Character.isDigit(ch) || (ch == '+' && sb.length() == 0))
				sb.append(ch);
		}
		return sb.toString();
	}

	/* PhoneNumberUtils.compare-like: equal digits, or equal last 7+ digits (country and trunk prefixes) */
	static boolean sameNumber(String a, String b) {
		String da = normalize(a).replace("+", ""), db = normalize(b).replace("+", "");
		if (da.isEmpty() || db.isEmpty())
			return false;
		if (da.equals(db))
			return true;
		int n = Math.min(da.length(), db.length());
		if (n < 7)
			return false;
		return da.endsWith(db.substring(db.length() - Math.min(n, 9))) || db.endsWith(da.substring(da.length() - Math.min(n, 9)));
	}

	/* -------- queries -------- */

	/* what the Uri selects: a table, a fixed condition and its arguments */
	private static final class Target {
		String table;
		StringBuilder where = new StringBuilder();
		List<String> args = new ArrayList<>();

		Target(String table) {
			this.table = table;
		}

		Target and(String condition, Object... a) {
			if (where.length() > 0)
				where.append(" AND ");
			where.append('(').append(condition).append(')');
			for (Object o : a)
				args.add(String.valueOf(o));
			return this;
		}

		Target idIn(String column, Set<Long> ids) {
			StringBuilder sb = new StringBuilder(column).append(" IN (");
			boolean first = true;
			for (Long id : ids) {
				sb.append(first ? "" : ",").append(id);
				first = false;
			}
			return and(sb.append(")").toString());
		}
	}

	private static String segment(List<String> s, int i) {
		return i < s.size() ? s.get(i) : null;
	}

	private static boolean isNumber(String s) {
		if (s == null || s.isEmpty())
			return false;
		for (int i = 0; i < s.length(); i++)
			if (!Character.isDigit(s.charAt(i)))
				return false;
		return true;
	}

	/* the contacts whose name, number or address contains the filter text */
	private static Set<Long> filter(List<Contact> contacts, String text, boolean names, boolean phones, boolean emails) {
		Set<Long> ids = new HashSet<>();
		String q = text == null ? "" : text.toLowerCase(Locale.ROOT).trim();
		String digits = normalize(q).replace("+", "");
		for (Contact c : contacts) {
			boolean match = q.isEmpty();
			if (names && c.displayName.toLowerCase(Locale.ROOT).contains(q))
				match = true;
			for (Value p : phones ? c.phones : new ArrayList<Value>())
				if (!digits.isEmpty() && normalize(p.value).contains(digits))
					match = true;
			for (Value e : emails ? c.emails : new ArrayList<Value>())
				if (e.value.toLowerCase(Locale.ROOT).contains(q))
					match = true;
			if (match)
				ids.add(c.id);
		}
		return ids;
	}

	/* the data rows of these kinds whose own value or contact name contains the filter text */
	private static Set<Long> filterData(SQLiteDatabase db, String text, String mimetype) {
		Set<Long> ids = new HashSet<>();
		String q = text == null ? "" : text.toLowerCase(Locale.ROOT).trim();
		String digits = normalize(q).replace("+", "");
		Cursor c = db.rawQuery("SELECT _id, mimetype, data1, display_name FROM data", null);
		while (c.moveToNext()) {
			String type = c.getString(1);
			if (!(mimetype == null ? PHONE.equals(type) || EMAIL.equals(type) : mimetype.equals(type)))
				continue;
			String value = c.getString(2), name = c.getString(3);
			boolean match = q.isEmpty() || (name != null && name.toLowerCase(Locale.ROOT).contains(q)) ||
			                (value != null && value.toLowerCase(Locale.ROOT).contains(q)) ||
			                (PHONE.equals(type) && !digits.isEmpty() && value != null && normalize(value).contains(digits));
			if (match)
				ids.add(c.getLong(0));
		}
		c.close();
		return ids;
	}

	/* null: nothing behind this Uri (an empty cursor) */
	private static Target target(Uri uri, SQLiteDatabase db, List<Contact> contacts) {
		List<String> s = uri.getPathSegments();
		String first = segment(s, 0), second = segment(s, 1), third = segment(s, 2);
		if ("contacts".equals(first)) {
			if (second == null)
				return new Target("contacts");
			if (isNumber(second)) {
				if (third == null)
					return new Target("contacts").and("_id=?", second);
				if ("data".equals(third) || "entities".equals(third))
					return new Target("data").and("contact_id=?", second);
				return null; // photo, display_photo, suggestions
			}
			if ("lookup".equals(second) && third != null) {
				String id = segment(s, 3);
				if (id != null && isNumber(id) && !"data".equals(id))
					return new Target("contacts").and("_id=?", id);
				Target t = new Target("data".equals(segment(s, 4)) || "data".equals(id) ? "data" : "contacts");
				return t.and("lookup=?", third);
			}
			if ("filter".equals(second) || "filter_enterprise".equals(second))
				return new Target("contacts").idIn("_id", filter(contacts, third, true, true, true));
			if ("strequent".equals(second) || "frequent".equals(second) || "group".equals(second))
				return new Target("contacts").and("starred=1");
			return null;
		}
		if ("raw_contacts".equals(first)) {
			if (second == null)
				return new Target("raw_contacts");
			if (isNumber(second))
				return third == null ? new Target("raw_contacts").and("_id=?", second)
				                     : new Target("data".equals(third) ? "data" : "raw_contact_entities").and("raw_contact_id=?", second);
			return null;
		}
		if ("raw_contact_entities".equals(first))
			return new Target("raw_contact_entities");
		if ("data".equals(first)) {
			if (second == null)
				return new Target("data");
			if (isNumber(second))
				return new Target("data").and("_id=?", second);
			String mimetype = "phones".equals(second) || "callables".equals(second) ? PHONE : "emails".equals(second) ? EMAIL : null;
			if (mimetype == null && !"contactables".equals(second))
				return null; // postals and others: none
			Target t = new Target("data");
			if (mimetype != null)
				t.and("mimetype=?", mimetype);
			else
				t.and("mimetype IN (?,?)", PHONE, EMAIL);
			if (isNumber(third))
				return t.and("_id=?", third);
			if ("filter".equals(third) || "filter_enterprise".equals(third))
				return t.idIn("_id", filterData(db, segment(s, 3), mimetype));
			if ("lookup".equals(third) || "lookup_enterprise".equals(third))
				return t.and("data1=? COLLATE NOCASE", segment(s, 3) == null ? "" : segment(s, 3));
			return third == null ? t : null;
		}
		if ("phone_lookup".equals(first) || "phone_lookup_enterprise".equals(first)) {
			Set<Long> ids = new HashSet<>();
			if (second != null)
				for (Contact c : contacts)
					for (Value p : c.phones)
						if (sameNumber(p.value, second))
							ids.add(c.id);
			db.execSQL("CREATE TEMP VIEW phone_lookup AS SELECT contact_id AS _id, contact_id, _id AS data_id, lookup, display_name, " +
			           "display_name_alt, has_phone_number, in_visible_group, in_default_directory, starred, photo_id, " +
			           "photo_file_id, photo_uri, photo_thumb_uri, custom_ringtone, send_to_voicemail, times_contacted, " +
			           "last_time_contacted, contact_presence, contact_status, data1 AS number, data2 AS type, data3 AS label, " +
			           "data4 AS normalized_number FROM data WHERE mimetype='" + PHONE + "' GROUP BY contact_id");
			return new Target("phone_lookup").idIn("_id", ids);
		}
		return null; // groups, settings, profile, directories, sync state: none
	}

	private static Set<String> columns(SQLiteDatabase db, String table) {
		Set<String> names = new HashSet<>();
		Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null);
		while (c.moveToNext())
			names.add(c.getString(1));
		c.close();
		return names;
	}

	private static boolean isIdentifier(String s) {
		if (s.isEmpty() || !(Character.isLetter(s.charAt(0)) || s.charAt(0) == '_'))
			return false;
		for (int i = 0; i < s.length(); i++)
			if (!(Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_'))
				return false;
		return true;
	}

	@Override
	public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
		List<Contact> contacts = contacts();
		if (contacts == null)
			throw new SecurityException("Permission Denial: reading com.android.contacts requires " + READ);
		SQLiteDatabase db = build(contacts);
		try {
			Target t = target(uri, db, contacts);
			if (t == null)
				return new MatrixCursor(projection != null ? projection : new String[] {"_id"});
			/* columns an app asks for that this table lacks read as NULL, as on Android for most
			 * vendor columns; expressions pass through */
			Set<String> known = columns(db, t.table);
			StringBuilder sql = new StringBuilder("SELECT ");
			if (projection == null || projection.length == 0) {
				sql.append('*');
			} else {
				for (int i = 0; i < projection.length; i++) {
					String col = projection[i];
					if (i > 0)
						sql.append(", ");
					if (isIdentifier(col) && !known.contains(col))
						sql.append("NULL AS \"").append(col).append('"');
					else
						sql.append(col);
				}
			}
			sql.append(" FROM ").append(t.table);
			List<String> args = new ArrayList<>(t.args);
			String where = t.where.toString();
			if (selection != null && !selection.trim().isEmpty()) {
				where = where.isEmpty() ? "(" + selection + ")" : where + " AND (" + selection + ")";
				if (selectionArgs != null)
					for (String a : selectionArgs)
						args.add(a);
			}
			if (!where.isEmpty())
				sql.append(" WHERE ").append(where);
			if (sortOrder != null && !sortOrder.trim().isEmpty())
				sql.append(" ORDER BY ").append(sortOrder);
			String limit = uri.getQueryParameter("limit");
			if (isNumber(limit))
				sql.append(" LIMIT ").append(limit);
			Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]));
			try {
				return copy(c);
			} finally {
				c.close();
			}
		} catch (RuntimeException e) {
			/* a selection naming something ContactsProvider2 has and this does not */
			Slog.w(TAG, "query " + uri + ": " + e);
			return new MatrixCursor(projection != null ? projection : new String[] {"_id"});
		} finally {
			db.close();
		}
	}

	private static Cursor copy(Cursor c) {
		MatrixCursor out = new MatrixCursor(c.getColumnNames(), c.getCount());
		int n = c.getColumnCount();
		while (c.moveToNext()) {
			Object[] row = new Object[n];
			for (int i = 0; i < n; i++) {
				switch (c.getType(i)) {
					case Cursor.FIELD_TYPE_INTEGER:
						row[i] = c.getLong(i);
						break;
					case Cursor.FIELD_TYPE_FLOAT:
						row[i] = c.getDouble(i);
						break;
					case Cursor.FIELD_TYPE_BLOB:
						row[i] = c.getBlob(i);
						break;
					case Cursor.FIELD_TYPE_NULL:
						row[i] = null;
						break;
					default:
						row[i] = c.getString(i);
				}
			}
			out.addRow(row);
		}
		return out;
	}

	@Override
	public String getType(Uri uri) {
		List<String> s = uri.getPathSegments();
		String first = segment(s, 0), second = segment(s, 1);
		if ("contacts".equals(first))
			return second == null ? "vnd.android.cursor.dir/contact" : "vnd.android.cursor.item/contact";
		if ("raw_contacts".equals(first))
			return second == null ? "vnd.android.cursor.dir/raw_contact" : "vnd.android.cursor.item/raw_contact";
		if ("data".equals(first) && "phones".equals(second))
			return segment(s, 2) == null ? "vnd.android.cursor.dir/phone_v2" : PHONE;
		if ("data".equals(first) && "emails".equals(second))
			return segment(s, 2) == null ? "vnd.android.cursor.dir/email_v2" : EMAIL;
		if ("data".equals(first))
			return "vnd.android.cursor.dir/data";
		return null;
	}

	/* -------- writing: never saved -------- */

	private static void checkWrite() {
		if (!ATLPermissions.check(WRITE))
			throw new SecurityException("Permission Denial: writing com.android.contacts requires " + WRITE);
	}

	@Override
	public Uri insert(Uri uri, ContentValues values) {
		checkWrite();
		Slog.i(TAG, "not saved: insert into " + uri);
		return ContentUris.withAppendedId(uri, 0);
	}

	@Override
	public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
		checkWrite();
		return 0;
	}

	@Override
	public int delete(Uri uri, String selection, String[] selectionArgs) {
		checkWrite();
		return 0;
	}
}
