package android.accounts;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class AbstractAccountAuthenticator {
	public AbstractAccountAuthenticator(android.content.Context context) {}

	public final android.os.IBinder getIBinder() {
		return null;
	}
}
