package de.nexumia.atl.conformance;

import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import junit.framework.TestCase;

public class BundleParcelTest extends TestCase {
	public void testBundle() {
		Bundle b = new Bundle();
		b.putInt("i", 7);
		b.putString("s", "text");
		b.putStringArray("a", new String[] {"x", "y"});
		assertEquals(3, b.size());
		assertEquals(7, b.getInt("i"));
		assertEquals(0, b.getInt("missing"));
		assertEquals(5, b.getInt("missing", 5));
		assertEquals("text", b.getString("s"));
		assertEquals("def", b.getString("missing", "def"));
		assertEquals(2, b.getStringArray("a").length);
		assertTrue(b.containsKey("i"));
		b.remove("i");
		assertFalse(b.containsKey("i"));
	}

	public void testParcelPrimitives() {
		Parcel p = Parcel.obtain();
		p.writeInt(42);
		p.writeLong(1L << 40);
		p.writeString("häß");
		p.writeString(null);
		p.writeByteArray(new byte[] {1, 2, 3});
		p.setDataPosition(0);
		assertEquals(42, p.readInt());
		assertEquals(1L << 40, p.readLong());
		assertEquals("häß", p.readString());
		assertNull(p.readString());
		assertEquals(3, p.createByteArray().length);
		p.recycle();
	}

	/* what aidl's generated code does: a stub answers with writeStrongInterface, the proxy reads
	 * with readStrongBinder */
	public void testStrongInterface() {
		final Binder binder = new Binder();
		IInterface iface = new IInterface() {
			@Override
			public IBinder asBinder() {
				return binder;
			}
		};
		Parcel p = Parcel.obtain();
		p.writeStrongInterface(iface);
		p.writeStrongInterface(null);
		p.writeStrongBinder(binder);
		p.setDataPosition(0);
		assertSame(binder, p.readStrongBinder());
		assertNull(p.readStrongBinder());
		assertSame(binder, p.readStrongBinder());
		/* past the end */
		assertNull(p.readStrongBinder());
		p.recycle();
		Parcel empty = Parcel.obtain();
		assertNull(empty.readStrongBinder());
		empty.recycle();
	}

	public void testBundleThroughParcel() throws Exception {
		Bundle b = new Bundle();
		b.putString("k", "v");
		b.putInt("n", 3);
		Parcel p = Parcel.obtain();
		p.writeBundle(b);
		p.setDataPosition(0);
		Bundle copy = p.readBundle();
		p.recycle();
		assertEquals("v", copy.getString("k"));
		assertEquals(3, copy.getInt("n"));
	}

	public void testIntentCategories() {
		Intent intent = new Intent(Intent.ACTION_MAIN);
		assertNull(intent.getCategories());
		intent.addCategory(Intent.CATEGORY_BROWSABLE);
		assertTrue(intent.hasCategory("android.intent.category.BROWSABLE"));
		assertEquals(1, intent.getCategories().size());
		assertFalse(intent.filterEquals(new Intent(Intent.ACTION_MAIN)));
		intent.removeCategory(Intent.CATEGORY_BROWSABLE);
		assertFalse(intent.hasCategory(Intent.CATEGORY_BROWSABLE));
	}

	public void testIntent() {
		Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/x"));
		intent.putExtra("flag", true);
		assertEquals("android.intent.action.VIEW", intent.getAction());
		assertEquals("https", intent.getScheme());
		assertTrue(intent.getBooleanExtra("flag", false));
		assertTrue(intent.filterEquals(new Intent(intent)));
		ComponentName name = new ComponentName("a.b", "a.b.C");
		assertEquals("a.b/a.b.C", name.flattenToString());
		assertEquals("a.b/.C", name.flattenToShortString());
		assertEquals(name, ComponentName.unflattenFromString("a.b/.C"));
	}
}
