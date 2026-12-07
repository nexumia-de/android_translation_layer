package android.nfc.tech;

import android.nfc.Tag;
import java.io.IOException;

/* what all tag technologies share; the I/O goes to the PC/SC card behind the Tag */
abstract class BasicTagTechnology implements TagTechnology {
	final Tag tag;
	boolean connected;
	int timeout = 618; // Android's default for ISO-DEP, in ms; PC/SC readers time out on their own

	BasicTagTechnology(Tag tag) {
		this.tag = tag;
	}

	@Override
	public Tag getTag() {
		return tag;
	}

	@Override
	public void connect() throws IOException {
		if (tag.atlCard() == null || tag.atlCard().atlLost())
			throw new android.nfc.TagLostException();
		connected = true;
	}

	@Override
	public void close() throws IOException {
		connected = false;
	}

	@Override
	public boolean isConnected() {
		return connected;
	}

	void checkConnected() {
		if (!connected)
			throw new IllegalStateException("Call connect() first!");
	}

	byte[] transceive(byte[] data, boolean raw) throws IOException {
		checkConnected();
		if (raw)
			throw new IOException("raw frames are not available through PC/SC");
		return tag.atlCard().transmit(data);
	}

	public int getMaxTransceiveLength() {
		return 65279; // extended length APDUs, as on Android devices that support them
	}
}
