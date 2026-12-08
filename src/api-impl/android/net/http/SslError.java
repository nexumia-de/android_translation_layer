package android.net.http;


/**
 * A TLS certificate error of a WebView load.
 */
public class SslError {
	public static final int SSL_NOTYETVALID = 0;
	public static final int SSL_EXPIRED = 1;
	public static final int SSL_IDMISMATCH = 2;
	public static final int SSL_UNTRUSTED = 3;
	public static final int SSL_DATE_INVALID = 4;
	public static final int SSL_INVALID = 5;
	public static final int SSL_MAX_ERROR = 6;

	private int errors;
	private final String url;

	public SslError(int error, java.security.cert.X509Certificate certificate, String url) {
		addError(error);
		this.url = url;
	}

	public String getUrl() {
		return url;
	}

	public boolean addError(int error) {
		boolean rval = error >= 0 && error < SSL_MAX_ERROR;
		if (rval)
			errors |= 1 << error;
		return rval;
	}

	public boolean hasError(int error) {
		return error >= 0 && error < SSL_MAX_ERROR && (errors & (1 << error)) != 0;
	}

	public int getPrimaryError() {
		for (int error = SSL_MAX_ERROR - 1; error >= 0; error--) {
			if ((errors & (1 << error)) != 0)
				return error;
		}
		return -1;
	}
}
