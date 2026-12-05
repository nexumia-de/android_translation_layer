package android.net;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

public class LinkProperties {
	public String getInterfaceName() {
		return null;
	}

	public List<LinkAddress> getLinkAddresses() {
		return new ArrayList<>();
	}

	public List<InetAddress> getDnsServers() {
		return new ArrayList<>();
	}

	public String getDomains() {
		return null;
	}

	public boolean isPrivateDnsActive() {
		return false;
	}

	public String getPrivateDnsServerName() {
		return null;
	}

	public int getMtu() {
		return 0;
	}
}
