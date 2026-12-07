package android.nfc;

import android.os.Parcel;
import android.os.Parcelable;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A tag found by NfcAdapter. Here it is a card under a PC/SC reader: every tag is ISO-DEP
 * (ISO 14443-4), as PC/SC hands out only cards that speak APDUs.
 */
public final class Tag implements Parcelable {
	final byte[] id;
	final String[] techList;
	final PcscBackend.Card card;

	/* Android parcels a Tag into the intent it delivers; the card stays in this process */
	private static final ConcurrentHashMap<Integer, Tag> parceled = new ConcurrentHashMap<>();
	private static int next_key = 1;

	Tag(byte[] id, String[] techList, PcscBackend.Card card) {
		this.id = id;
		this.techList = techList;
		this.card = card;
	}

	public byte[] getId() {
		return id.clone();
	}

	public String[] getTechList() {
		return techList.clone();
	}

	/** @hide */
	public PcscBackend.Card atlCard() {
		return card;
	}

	/** @hide */
	public boolean atlHasTech(String tech) {
		return Arrays.asList(techList).contains(tech);
	}

	@Override
	public String toString() {
		return "TAG: Tech " + Arrays.toString(techList);
	}

	@Override
	public int describeContents() {
		return 0;
	}

	@Override
	public void writeToParcel(Parcel dest, int flags) {
		int key;
		synchronized (parceled) {
			key = next_key++;
		}
		parceled.put(key, this);
		dest.writeInt(key);
	}

	public static final Parcelable.Creator<Tag> CREATOR = new Parcelable.Creator<Tag>() {
		@Override
		public Tag createFromParcel(Parcel in) {
			return parceled.get(in.readInt());
		}

		@Override
		public Tag[] newArray(int size) {
			return new Tag[size];
		}
	};
}
