package android.security;

/* API 33 (API 1 had a hidden one) */
public class KeyStoreException extends Exception {
	public static final int ERROR_OTHER = 1;
	public static final int ERROR_USER_AUTHENTICATION_REQUIRED = 2;
	public static final int ERROR_KEYSTORE_UNINITIALIZED = 3;
	public static final int ERROR_INTERNAL_SYSTEM_ERROR = 4;
	public static final int ERROR_PERMISSION_DENIED = 5;
	public static final int ERROR_KEY_DOES_NOT_EXIST = 7;
	public static final int ERROR_KEY_CORRUPTED = 8;
	public static final int ERROR_ATTESTATION_CHALLENGE_TOO_LARGE = 9;
	public static final int ERROR_INCORRECT_USAGE = 13;
	public static final int ERROR_KEY_NOT_TEMPORALLY_VALID = 14;
	public static final int ERROR_KEY_OPERATION_EXPIRED = 15;
	public static final int ERROR_ATTESTATION_KEYS_UNAVAILABLE = 16;
	public static final int ERROR_ID_ATTESTATION_FAILURE = 17;
	public static final int RETRY_NEVER = 1;
	public static final int RETRY_WITH_EXPONENTIAL_BACKOFF = 2;
	public static final int RETRY_WHEN_CONNECTIVITY_AVAILABLE = 3;
	public static final int RETRY_AFTER_NEXT_REBOOT = 4;

	private final int errorCode;

	public KeyStoreException(int errorCode, String message) {
		super(message);
		this.errorCode = errorCode;
	}

	public int getNumericErrorCode() { return errorCode; }

	public boolean isTransientFailure() { return false; }

	public boolean requiresUserAuthentication() { return errorCode == ERROR_USER_AUTHENTICATION_REQUIRED; }

	public boolean isSystemError() { return errorCode == ERROR_INTERNAL_SYSTEM_ERROR; }

	public int getRetryPolicy() { return RETRY_NEVER; }
}
