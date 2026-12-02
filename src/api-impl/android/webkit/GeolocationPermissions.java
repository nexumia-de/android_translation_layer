package android.webkit;

/* ATL never calls this; it exists so that app classes extending it load */
public class GeolocationPermissions {
	public interface Callback {
		void invoke(String origin, boolean allow, boolean retain);
	}
}
