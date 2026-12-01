package android.security;

/* ATL never calls this; it exists so that app classes extending it load */
public interface KeyChainAliasCallback {
	void alias(String alias);
}
