package android.net.http;

import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.net.ssl.X509TrustManager;

/*
 * Like Android, checkServerTrusted verifies the chain with the wrapped trust manager and returns
 * the trusted chain up to the trust anchor. Apps pin against that list; servers usually do not
 * send their root (Instagram pins the root's key and rejected the bare server chain).
 */
public class X509TrustManagerExtensions {
	private final X509TrustManager tm;

	public X509TrustManagerExtensions(X509TrustManager tm) {
		this.tm = tm;
	}

	public List<X509Certificate> checkServerTrusted(X509Certificate[] chain,
	                                                String authType, String host) throws CertificateException {
		if (tm == null)
			return Arrays.asList(chain);
		tm.checkServerTrusted(chain, authType);
		return trustedChain(chain);
	}

	private List<X509Certificate> trustedChain(X509Certificate[] chain) {
		List<X509Certificate> result = new ArrayList<>(Arrays.asList(chain));
		if (result.isEmpty())
			return result;
		X509Certificate[] anchors = tm.getAcceptedIssuers();
		if (anchors == null)
			return result;
		for (int depth = 0; depth < 10; depth++) {
			X509Certificate last = result.get(result.size() - 1);
			if (last.getSubjectX500Principal().equals(last.getIssuerX500Principal()))
				break; // self-signed: the anchor is already in the chain
			X509Certificate issuer = findIssuer(last, anchors);
			if (issuer == null || result.contains(issuer))
				break;
			result.add(issuer);
		}
		return result;
	}

	private static X509Certificate findIssuer(X509Certificate cert, X509Certificate[] anchors) {
		for (X509Certificate anchor : anchors) {
			if (!anchor.getSubjectX500Principal().equals(cert.getIssuerX500Principal()))
				continue;
			try {
				cert.verify(anchor.getPublicKey());
				return anchor;
			} catch (Exception e) {
				// same name, different key
			}
		}
		return null;
	}

	public boolean isUserAddedCertificate(X509Certificate cert) {
		return false;
	}

	public boolean isSameTrustConfiguration(String hostname1, String hostname2) {
		return true;
	}
}
