package de.nexumia.atl.conformance;

import android.content.Context;
import android.provider.ContactsContract;
import junit.framework.TestCase;

/** Constants apps and their native code read by value. */
public class ConstantsTest extends TestCase {
	public void testServiceNames() {
		assertEquals("input_method", Context.INPUT_METHOD_SERVICE);
		assertEquals("sensor", Context.SENSOR_SERVICE);
		assertEquals("notification", Context.NOTIFICATION_SERVICE);
		assertEquals("connectivity", Context.CONNECTIVITY_SERVICE);
		assertEquals("layout_inflater", Context.LAYOUT_INFLATER_SERVICE);
	}

	public void testContactsUris() {
		assertEquals("content://com.android.contacts/contacts", ContactsContract.Contacts.CONTENT_URI.toString());
		assertEquals("content://com.android.contacts/data/phones", ContactsContract.CommonDataKinds.Phone.CONTENT_URI.toString());
	}
}
