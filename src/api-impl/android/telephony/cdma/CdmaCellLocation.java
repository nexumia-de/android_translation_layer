package android.telephony.cdma;

import android.os.Bundle;
import android.telephony.CellLocation;

public class CdmaCellLocation extends CellLocation {
	public static final int INVALID_LAT_LONG = Integer.MAX_VALUE;

	public CdmaCellLocation() {}

	public CdmaCellLocation(Bundle bundle) {}

	public int getBaseStationId() {
		return -1;
	}

	public int getBaseStationLatitude() {
		return INVALID_LAT_LONG;
	}

	public int getBaseStationLongitude() {
		return INVALID_LAT_LONG;
	}

	public int getSystemId() {
		return -1;
	}

	public int getNetworkId() {
		return -1;
	}

	public void setStateInvalid() {}

	public void setCellLocationData(int baseStationId, int baseStationLatitude, int baseStationLongitude) {}

	public void setCellLocationData(int baseStationId, int baseStationLatitude, int baseStationLongitude, int systemId, int networkId) {}

	public void fillInNotifierBundle(Bundle bundleToFill) {}

	/* quarter seconds (0.25 arc seconds) to decimal degrees, as in AOSP */
	public static double convertQuartSecToDecDegrees(int quartSec) {
		if (Double.isNaN(quartSec) || quartSec < -2592000 || quartSec > 2592000)
			throw new IllegalArgumentException("Invalid coordiante value:" + quartSec);
		return ((double)quartSec) / (3600 * 4);
	}
}
