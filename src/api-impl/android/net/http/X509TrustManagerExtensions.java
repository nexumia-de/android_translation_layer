package android.net.http;

import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.net.ssl.X509TrustManager;

/*
 * Like Android, checkServerTrusted returns the trusted chain from the server's certificate up to a
 * trust anchor, and fails if there is none. Apps pin against that list; servers usually do not
 * send their root (Instagram pins the root's key and rejected the bare server chain).
 *
 * The path is built like Android's TrustManagerImpl: from the server's certificate, each step
 * stops at the first trust anchor that issued it, else takes the issuer from the certificates
 * the server sent. Certificates after that are not part of the path. Servers often send one more
 * (Cloudflare and Google Trust Services send GTS Root R4 cross-signed by GlobalSign Root CA after
 * the anchor's intermediate); wolfSSL's trust manager checks every certificate it is given and
 * rejected that one, so only the path up to the anchor goes to the wrapped trust manager.
 * Crunchyroll checks every connection this way and could not connect at all.
 */
public class X509TrustManagerExtensions {
	private static final int MAX_PATH = 10;

	private final X509TrustManager tm;

	public X509TrustManagerExtensions(X509TrustManager tm) {
		this.tm = tm;
	}

	public List<X509Certificate> checkServerTrusted(X509Certificate[] chain,
	                                                String authType, String host) throws CertificateException {
		List<X509Certificate> r;
		try {
			r = checkServerTrustedImpl(chain, authType, host);
		} catch (CertificateException | RuntimeException e) {
			StringBuilder sb = new StringBuilder("ATLXTM THROW host=" + host + " authType=" + authType + " in=" + (chain == null ? -1 : chain.length));
			if (chain != null) for (X509Certificate c : chain) sb.append(" | ").append(c == null ? "null" : c.getSubjectX500Principal().getName() + " <- " + c.getIssuerX500Principal().getName() + " " + c.getPublicKey().getAlgorithm());
			System.err.println(sb);
			e.printStackTrace();
			throw e;
		}
		StringBuilder sb = new StringBuilder("ATLXTM host=" + host + " in=" + (chain == null ? -1 : chain.length) + " tm=" + tm + " anchors=" + (tm == null || tm.getAcceptedIssuers() == null ? -1 : tm.getAcceptedIssuers().length) + " out=" + r.size());
		if (chain != null) for (X509Certificate c : chain) sb.append(" | ").append(c == null ? "null" : c.getSubjectX500Principal().getName());
		System.err.println(sb);
		return r;
	}

	private List<X509Certificate> checkServerTrustedImpl(X509Certificate[] chain,
	                                                String authType, String host) throws CertificateException {
		if (tm == null || chain == null || chain.length == 0)
			return chain == null ? new ArrayList<X509Certificate>() : Arrays.asList(chain);
		X509Certificate[] anchors = tm.getAcceptedIssuers();
		if (anchors == null || anchors.length == 0) {
			tm.checkServerTrusted(chain, authType);
			return new ArrayList<>(Arrays.asList(chain));
		}

		List<X509Certificate> path = new ArrayList<>();
		path.add(chain[0]);
		X509Certificate anchor = null;
		for (int depth = 0; depth < MAX_PATH; depth++) {
			X509Certificate last = path.get(path.size() - 1);
			if (isAnchor(last, anchors)) {
				// the server sent the anchor itself
				anchor = last;
				path.remove(path.size() - 1);
				break;
			}
			anchor = findIssuer(last, anchors);
			if (anchor != null)
				break;
			X509Certificate next = findIssuer(last, chain);
			if (next == null || next == last || path.contains(next))
				break;
			path.add(next);
		}
		if (anchor == null)
			throw new CertificateException("No trust anchor for the server's certificate chain");

		/* the path without its anchor, as servers send it; the trust manager knows the anchor */
		tm.checkServerTrusted(path.isEmpty() ? new X509Certificate[] {anchor} : path.toArray(new X509Certificate[0]), authType);
		path.add(anchor);
		return path;
	}

	private static boolean isAnchor(X509Certificate cert, X509Certificate[] anchors) {
		for (X509Certificate anchor : anchors) {
			if (anchor.equals(cert))
				return true;
		}
		return false;
	}

	private static X509Certificate findIssuer(X509Certificate cert, X509Certificate[] candidates) {
		for (X509Certificate candidate : candidates) {
			if (candidate == null || !candidate.getSubjectX500Principal().equals(cert.getIssuerX500Principal()))
				continue;
			try {
				cert.verify(candidate.getPublicKey());
				return candidate;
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
