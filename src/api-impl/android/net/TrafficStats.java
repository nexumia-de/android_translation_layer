package android.net;

public class TrafficStats {
	public static final int UNSUPPORTED = -1;

	/* received (column 0) or transmitted (column 8) bytes of all non-loopback interfaces */
	private static long procNetDev(int column) {
		long total = 0;
		try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/net/dev"))) {
			String line;
			while ((line = r.readLine()) != null) {
				int colon = line.indexOf(':');
				if (colon < 0)
					continue;
				if (line.substring(0, colon).trim().equals("lo"))
					continue;
				String[] f = line.substring(colon + 1).trim().split("\\s+");
				if (f.length > column)
					total += Long.parseLong(f[column]);
			}
		} catch (Exception e) {
			return UNSUPPORTED;
		}
		return total;
	}

	public static long getTotalRxBytes() {
		return procNetDev(0);
	}

	public static long getTotalTxBytes() {
		return procNetDev(8);
	}

	public static long getTotalRxPackets() {
		return procNetDev(1);
	}

	public static long getTotalTxPackets() {
		return procNetDev(9);
	}

	public static long getMobileRxBytes() {
		return UNSUPPORTED;
	}

	public static long getMobileTxBytes() {
		return UNSUPPORTED;
	}

	public static long getMobileRxPackets() {
		return UNSUPPORTED;
	}

	public static long getMobileTxPackets() {
		return UNSUPPORTED;
	}

	public static long getUidRxPackets(int uid) {
		return UNSUPPORTED;
	}

	public static long getUidTxPackets(int uid) {
		return UNSUPPORTED;
	}

	public static void tagSocket(java.net.Socket socket) {}

	public static void untagSocket(java.net.Socket socket) {}

	public static void setThreadStatsUid(int uid) {}

	public static void clearThreadStatsUid() {}

	public static void incrementOperationCount(int operationCount) {}

	public static void incrementOperationCount(int tag, int operationCount) {}

	public static void setThreadStatsTag(int dummy) {}

	public static int getThreadStatsTag() {
		return 0;
	}

	public static void clearThreadStatsTag() {}

	public static long getUidRxBytes(int uid) {
		return -1;
	}

	public static long getUidTxBytes(int uid) {
		return -1;
	}
}
