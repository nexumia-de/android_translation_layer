package android.content.pm;

public final class SigningInfo {
	private final Signature[] signers;

	public SigningInfo() {
		this(null);
	}

	/* signers: the package's current signers, null if unknown */
	SigningInfo(Signature[] signers) {
		this.signers = signers != null ? signers.clone() : new Signature[0];
	}

	public Signature[] getApkContentsSigners() {
		return signers.clone();
	}

	public boolean hasMultipleSigners() {
		return signers.length > 1;
	}

	/* null with several signers, as on Android. The package parser keeps only the current signer,
	 * so signers from before a key rotation are missing. */
	public Signature[] getSigningCertificateHistory() {
		return hasMultipleSigners() ? null : signers.clone();
	}

	public boolean hasPastSigningCertificates() {
		return false;
	}
}
