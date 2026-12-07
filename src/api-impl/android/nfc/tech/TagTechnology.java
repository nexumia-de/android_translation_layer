package android.nfc.tech;

import android.nfc.Tag;
import java.io.Closeable;
import java.io.IOException;

public interface TagTechnology extends Closeable {
	public Tag getTag();

	public void connect() throws IOException;

	public void close() throws IOException;

	public boolean isConnected();
}
