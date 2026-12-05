package android.content.pm;

import android.os.Parcel;
import android.os.Parcelable;

/* ATL knows only the store that installed the package (see PackageManager.getInstallerPackageName) */
public final class InstallSourceInfo implements Parcelable {
	private final String installer;

	InstallSourceInfo(String installer) {
		this.installer = installer;
	}

	public String getInstallingPackageName() {
		return installer;
	}

	public String getInitiatingPackageName() {
		return installer;
	}

	public String getOriginatingPackageName() {
		return null;
	}

	public String getUpdateOwnerPackageName() {
		return installer;
	}

	public SigningInfo getInitiatingPackageSigningInfo() {
		return null;
	}

	public int getPackageSource() {
		return 0; // PACKAGE_SOURCE_UNSPECIFIED
	}

	@Override
	public int describeContents() {
		return 0;
	}

	@Override
	public void writeToParcel(Parcel dest, int flags) {
		dest.writeString(installer);
	}

	public static final Parcelable.Creator<InstallSourceInfo> CREATOR = new Parcelable.Creator<InstallSourceInfo>() {
		public InstallSourceInfo createFromParcel(Parcel in) {
			return new InstallSourceInfo(in.readString());
		}

		public InstallSourceInfo[] newArray(int size) {
			return new InstallSourceInfo[size];
		}
	};
}
