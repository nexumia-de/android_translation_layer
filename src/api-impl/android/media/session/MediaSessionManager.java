package android.media.session;

import java.util.Objects;

public class MediaSessionManager {

	public static final class RemoteUserInfo {
		public static final String LEGACY_CONTROLLER = "android.media.session.MediaController";

		private final String packageName;
		private final int pid;
		private final int uid;

		public RemoteUserInfo(String packageName, int pid, int uid) {
			this.packageName = packageName;
			this.pid = pid;
			this.uid = uid;
		}

		public String getPackageName() {
			return packageName;
		}

		public int getPid() {
			return pid;
		}

		public int getUid() {
			return uid;
		}

		@Override
		public boolean equals(Object obj) {
			if (!(obj instanceof RemoteUserInfo))
				return false;
			RemoteUserInfo other = (RemoteUserInfo)obj;
			return Objects.equals(packageName, other.packageName) && pid == other.pid && uid == other.uid;
		}

		@Override
		public int hashCode() {
			return Objects.hash(packageName, pid, uid);
		}
	}
}
