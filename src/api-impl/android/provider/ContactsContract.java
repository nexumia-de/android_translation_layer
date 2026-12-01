package android.provider;

import android.content.ContentResolver;
import android.content.res.Resources;
import android.net.Uri;
import java.io.InputStream;

/* The contacts provider's contract. Column names are compile-time constants inlined into apps, so
 * only what apps read at runtime matters here: the Uris and the helper methods. ATL's provider
 * (android.atl.ATLContactsProvider) serves the Contact Scopes of the app's Flatpak. */
public final class ContactsContract {

	public static final String AUTHORITY = "com.android.contacts";
	public static final Uri AUTHORITY_URI = Uri.parse("content://com.android.contacts");
	public static final String CALLER_IS_SYNCADAPTER = "caller_is_syncadapter";
	public static final String DIRECTORY_PARAM_KEY = "directory";
	public static final String LIMIT_PARAM_KEY = "limit";
	public static final String PRIMARY_ACCOUNT_NAME = "name_for_primary_account";
	public static final String PRIMARY_ACCOUNT_TYPE = "type_for_primary_account";

	public static final class Contacts {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "contacts");
		public static final Uri CONTENT_LOOKUP_URI = Uri.withAppendedPath(CONTENT_URI, "lookup");
		public static final Uri CONTENT_VCARD_URI = Uri.withAppendedPath(CONTENT_URI, "as_vcard");
		public static final Uri CONTENT_MULTI_VCARD_URI = Uri.withAppendedPath(CONTENT_URI, "as_multi_vcard");
		public static final Uri CONTENT_FILTER_URI = Uri.withAppendedPath(CONTENT_URI, "filter");
		public static final Uri CONTENT_STREQUENT_URI = Uri.withAppendedPath(CONTENT_URI, "strequent");
		public static final Uri CONTENT_FREQUENT_URI = Uri.withAppendedPath(CONTENT_URI, "frequent");
		public static final Uri CONTENT_STREQUENT_FILTER_URI = Uri.withAppendedPath(CONTENT_STREQUENT_URI, "filter");
		public static final Uri CONTENT_GROUP_URI = Uri.withAppendedPath(CONTENT_URI, "group");
		public static final Uri ENTERPRISE_CONTENT_FILTER_URI = Uri.withAppendedPath(CONTENT_URI, "filter_enterprise");
		public static final String CONTENT_TYPE = "vnd.android.cursor.dir/contact";
		public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/contact";
		public static final String CONTENT_VCARD_TYPE = "text/x-vcard";

		public static Uri getLookupUri(ContentResolver resolver, Uri contactUri) {
			return null;
		}

		public static Uri getLookupUri(long contactId, String lookupKey) {
			if (lookupKey == null)
				return null;
			return Uri.withAppendedPath(Uri.withAppendedPath(CONTENT_LOOKUP_URI, Uri.encode(lookupKey)), String.valueOf(contactId));
		}

		public static Uri lookupContact(ContentResolver resolver, Uri lookupUri) {
			return null;
		}

		public static InputStream openContactPhotoInputStream(ContentResolver cr, Uri contactUri) {
			return null; // Contact Scopes never hand out photos
		}

		public static InputStream openContactPhotoInputStream(ContentResolver cr, Uri contactUri, boolean preferHighres) {
			return null;
		}

		public static final class Photo {
			public static final String CONTENT_DIRECTORY = "photo";
			public static final String DISPLAY_PHOTO = "display_photo";
		}

		public static final class Data {
			public static final String CONTENT_DIRECTORY = "data";
		}

		public static final class Entity {
			public static final String CONTENT_DIRECTORY = "entities";
		}
	}

	public static final class RawContacts {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "raw_contacts");
		public static final String CONTENT_TYPE = "vnd.android.cursor.dir/raw_contact";
		public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/raw_contact";

		public static Uri getContactLookupUri(ContentResolver resolver, Uri rawContactUri) {
			return null;
		}

		public static final class Data {
			public static final String CONTENT_DIRECTORY = "data";
		}

		public static final class Entity {
			public static final String CONTENT_DIRECTORY = "entity";
		}
	}

	public static final class RawContactsEntity {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "raw_contact_entities");
	}

	public static final class Data {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "data");
		public static final String CONTENT_TYPE = "vnd.android.cursor.dir/data";

		public static Uri getContactLookupUri(ContentResolver resolver, Uri dataUri) {
			return null;
		}
	}

	public static final class PhoneLookup {
		public static final Uri CONTENT_FILTER_URI = Uri.withAppendedPath(AUTHORITY_URI, "phone_lookup");
		public static final Uri ENTERPRISE_CONTENT_FILTER_URI = Uri.withAppendedPath(AUTHORITY_URI, "phone_lookup_enterprise");
		public static final String CONTENT_TYPE = "vnd.android.cursor.dir/phone_lookup";
		public static final String QUERY_PARAMETER_SIP_ADDRESS = "sip";
	}

	public static final class Groups {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "groups");
		public static final Uri CONTENT_SUMMARY_URI = Uri.withAppendedPath(AUTHORITY_URI, "groups_summary");
		public static final String CONTENT_TYPE = "vnd.android.cursor.dir/group";
		public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/group";
	}

	public static final class Settings {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "settings");
	}

	public static final class Directory {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "directories");
		public static final Uri ENTERPRISE_CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "directories_enterprise");
		public static final long DEFAULT = 0;
		public static final long LOCAL_INVISIBLE = 1;
	}

	public static final class Profile {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "profile");
		public static final Uri CONTENT_VCARD_URI = Uri.withAppendedPath(CONTENT_URI, "as_vcard");
		public static final Uri CONTENT_RAW_CONTACTS_URI = Uri.withAppendedPath(CONTENT_URI, "raw_contacts");
		public static final long MIN_ID = Long.MAX_VALUE - (long)Integer.MAX_VALUE;
	}

	public static final class DeletedContacts {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "deleted_contacts");
	}

	public static final class ProviderStatus {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "provider_status");
		public static final String STATUS = "status";
		public static final int STATUS_NORMAL = 0;
		public static final int STATUS_EMPTY = 2;
	}

	public static final class SyncState {
		public static final Uri CONTENT_URI = Uri.withAppendedPath(AUTHORITY_URI, "syncstate");
	}

	public static boolean isProfileId(long id) {
		return id >= Profile.MIN_ID;
	}

	public static final class CommonDataKinds {

		public static final class StructuredName {
			public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/name";
		}

		public static final class Nickname {
			public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/nickname";
		}

		public static final class Organization {
			public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/organization";
		}

		public static final class Photo {
			public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/photo";
		}

		public static final class GroupMembership {
			public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/group_membership";
		}

		public static final class Phone {
			public static final Uri CONTENT_URI = Uri.withAppendedPath(Data.CONTENT_URI, "phones");
			public static final Uri CONTENT_FILTER_URI = Uri.withAppendedPath(CONTENT_URI, "filter");
			public static final Uri ENTERPRISE_CONTENT_FILTER_URI = Uri.withAppendedPath(CONTENT_URI, "filter_enterprise");
			public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/phone_v2";
			public static final String CONTENT_TYPE = "vnd.android.cursor.dir/phone_v2";
			public static final String SEARCH_DISPLAY_NAME_KEY = "search_display_name";
			public static final String SEARCH_PHONE_NUMBER_KEY = "search_phone_number";

			private static final String[] LABELS = {"Custom", "Home", "Mobile", "Work", "Work Fax", "Home Fax", "Pager",
			                                        "Other", "Callback", "Car", "Company Main", "ISDN", "Main", "Other Fax",
			                                        "Radio", "Telex", "TTY TDD", "Work Mobile", "Work Pager", "Assistant", "MMS"};

			public static int getTypeLabelResource(int type) {
				return android.R.string.unknownName;
			}

			public static CharSequence getTypeLabel(Resources res, int type, CharSequence label) {
				if (type == 0 && label != null && label.length() > 0)
					return label;
				return type > 0 && type < LABELS.length ? LABELS[type] : LABELS[7];
			}
		}

		public static final class Email {
			public static final Uri CONTENT_URI = Uri.withAppendedPath(Data.CONTENT_URI, "emails");
			public static final Uri CONTENT_LOOKUP_URI = Uri.withAppendedPath(CONTENT_URI, "lookup");
			public static final Uri CONTENT_FILTER_URI = Uri.withAppendedPath(CONTENT_URI, "filter");
			public static final Uri ENTERPRISE_CONTENT_LOOKUP_URI = Uri.withAppendedPath(CONTENT_URI, "lookup_enterprise");
			public static final Uri ENTERPRISE_CONTENT_FILTER_URI = Uri.withAppendedPath(CONTENT_URI, "filter_enterprise");
			public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/email_v2";
			public static final String CONTENT_TYPE = "vnd.android.cursor.dir/email_v2";

			private static final String[] LABELS = {"Custom", "Home", "Work", "Other", "Mobile"};

			public static int getTypeLabelResource(int type) {
				return android.R.string.unknownName;
			}

			public static CharSequence getTypeLabel(Resources res, int type, CharSequence label) {
				if (type == 0 && label != null && label.length() > 0)
					return label;
				return type > 0 && type < LABELS.length ? LABELS[type] : LABELS[3];
			}
		}

		public static final class StructuredPostal {
			public static final Uri CONTENT_URI = Uri.withAppendedPath(Data.CONTENT_URI, "postals");
			public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/postal-address_v2";
		}

		public static final class Callable {
			public static final Uri CONTENT_URI = Uri.withAppendedPath(Data.CONTENT_URI, "callables");
			public static final Uri CONTENT_FILTER_URI = Uri.withAppendedPath(CONTENT_URI, "filter");
		}

		public static final class Contactables {
			public static final Uri CONTENT_URI = Uri.withAppendedPath(Data.CONTENT_URI, "contactables");
			public static final Uri CONTENT_FILTER_URI = Uri.withAppendedPath(CONTENT_URI, "filter");
		}
	}
}
