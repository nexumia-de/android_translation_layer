package android.net;

import java.net.InetAddress;

public class LinkAddress {
	private final InetAddress address;
	private final int prefixLength;
	private final int flags;
	private final int scope;

	public LinkAddress(InetAddress address, int prefixLength, int flags, int scope) {
		this.address = address;
		this.prefixLength = prefixLength;
		this.flags = flags;
		this.scope = scope;
	}

	public InetAddress getAddress() {
		return address;
	}

	public int getPrefixLength() {
		return prefixLength;
	}

	public int getFlags() {
		return flags;
	}

	public int getScope() {
		return scope;
	}

	@Override
	public String toString() {
		return address.getHostAddress() + "/" + prefixLength;
	}
}
