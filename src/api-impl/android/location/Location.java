package android.location;

import android.os.Bundle;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.SystemClock;
import android.annotation.FloatRange;

public class Location implements Parcelable {

	private static final int HAS_ALTITUDE = 1 << 0;
	private static final int HAS_SPEED = 1 << 1;
	private static final int HAS_BEARING = 1 << 2;
	private static final int HAS_ACCURACY = 1 << 3;
	private static final int HAS_VERTICAL_ACCURACY = 1 << 4;
	private static final int HAS_SPEED_ACCURACY = 1 << 5;
	private static final int HAS_BEARING_ACCURACY = 1 << 6;
	private static final int HAS_ELAPSED_REALTIME_UNCERTAINTY = 1 << 7;
	private static final int HAS_MSL_ALTITUDE = 1 << 8;
	private static final int HAS_MSL_ALTITUDE_ACCURACY = 1 << 9;
	private static final int IS_MOCK = 1 << 10;

	private String provider;
	private long time;
	private long elapsedRealtimeNanos;
	private double elapsedRealtimeUncertaintyNanos;
	private int fields;
	private double latitude;
	private double longitude;
	private double altitude;
	private float speed;
	private float bearing;
	private float accuracy;
	private float verticalAccuracy;
	private float speedAccuracy;
	private float bearingAccuracy;
	private double mslAltitude;
	private float mslAltitudeAccuracy;
	private Bundle extras;

	public Location(String provider) {
		this.provider = provider;
	}

	public Location(Location l) {
		set(l);
	}

	public void set(Location l) {
		provider = l.provider;
		time = l.time;
		elapsedRealtimeNanos = l.elapsedRealtimeNanos;
		elapsedRealtimeUncertaintyNanos = l.elapsedRealtimeUncertaintyNanos;
		fields = l.fields;
		latitude = l.latitude;
		longitude = l.longitude;
		altitude = l.altitude;
		speed = l.speed;
		bearing = l.bearing;
		accuracy = l.accuracy;
		verticalAccuracy = l.verticalAccuracy;
		speedAccuracy = l.speedAccuracy;
		bearingAccuracy = l.bearingAccuracy;
		mslAltitude = l.mslAltitude;
		mslAltitudeAccuracy = l.mslAltitudeAccuracy;
		extras = (l.extras == null) ? null : new Bundle(l.extras);
	}

	public void reset() {
		provider = null;
		time = 0;
		elapsedRealtimeNanos = 0;
		elapsedRealtimeUncertaintyNanos = 0;
		fields = 0;
		latitude = longitude = altitude = mslAltitude = 0;
		speed = bearing = accuracy = verticalAccuracy = speedAccuracy = bearingAccuracy = mslAltitudeAccuracy = 0;
		extras = null;
	}

	public String getProvider() {
		return provider;
	}

	public void setProvider(String provider) {
		this.provider = provider;
	}

	public long getTime() {
		return time;
	}

	public void setTime(long time) {
		this.time = time;
	}

	public long getElapsedRealtimeNanos() {
		return elapsedRealtimeNanos;
	}

	public long getElapsedRealtimeMillis() {
		return elapsedRealtimeNanos / 1000000;
	}

	public long getElapsedRealtimeAgeMillis() {
		return getElapsedRealtimeAgeMillis(SystemClock.elapsedRealtime());
	}

	public long getElapsedRealtimeAgeMillis(long referenceRealtimeMs) {
		return referenceRealtimeMs - getElapsedRealtimeMillis();
	}

	public void setElapsedRealtimeNanos(long nanos) {
		elapsedRealtimeNanos = nanos;
	}

	public boolean hasElapsedRealtimeUncertaintyNanos() {
		return (fields & HAS_ELAPSED_REALTIME_UNCERTAINTY) != 0;
	}

	public double getElapsedRealtimeUncertaintyNanos() {
		return elapsedRealtimeUncertaintyNanos;
	}

	public void setElapsedRealtimeUncertaintyNanos(double nanos) {
		elapsedRealtimeUncertaintyNanos = nanos;
		fields |= HAS_ELAPSED_REALTIME_UNCERTAINTY;
	}

	public void removeElapsedRealtimeUncertaintyNanos() {
		fields &= ~HAS_ELAPSED_REALTIME_UNCERTAINTY;
	}

	public double getLatitude() {
		return latitude;
	}

	public void setLatitude(double latitude) {
		this.latitude = latitude;
	}

	public double getLongitude() {
		return longitude;
	}

	public void setLongitude(double longitude) {
		this.longitude = longitude;
	}

	public boolean hasAltitude() {
		return (fields & HAS_ALTITUDE) != 0;
	}

	public double getAltitude() {
		return altitude;
	}

	public void setAltitude(double altitude) {
		this.altitude = altitude;
		fields |= HAS_ALTITUDE;
	}

	public void removeAltitude() {
		altitude = 0;
		fields &= ~HAS_ALTITUDE;
	}

	public boolean hasMslAltitude() {
		return (fields & HAS_MSL_ALTITUDE) != 0;
	}

	public double getMslAltitudeMeters() {
		return mslAltitude;
	}

	public void setMslAltitudeMeters(double altitude) {
		mslAltitude = altitude;
		fields |= HAS_MSL_ALTITUDE;
	}

	public void removeMslAltitude() {
		fields &= ~HAS_MSL_ALTITUDE;
	}

	public boolean hasMslAltitudeAccuracy() {
		return (fields & HAS_MSL_ALTITUDE_ACCURACY) != 0;
	}

	public float getMslAltitudeAccuracyMeters() {
		return mslAltitudeAccuracy;
	}

	public void setMslAltitudeAccuracyMeters(float accuracy) {
		mslAltitudeAccuracy = accuracy;
		fields |= HAS_MSL_ALTITUDE_ACCURACY;
	}

	public void removeMslAltitudeAccuracy() {
		fields &= ~HAS_MSL_ALTITUDE_ACCURACY;
	}

	public boolean hasSpeed() {
		return (fields & HAS_SPEED) != 0;
	}

	public float getSpeed() {
		return speed;
	}

	public void setSpeed(float speed) {
		this.speed = speed;
		fields |= HAS_SPEED;
	}

	public void removeSpeed() {
		speed = 0;
		fields &= ~HAS_SPEED;
	}

	public boolean hasBearing() {
		return (fields & HAS_BEARING) != 0;
	}

	public float getBearing() {
		return bearing;
	}

	public void setBearing(float bearing) {
		while (bearing < 0.0f)
			bearing += 360.0f;
		while (bearing >= 360.0f)
			bearing -= 360.0f;
		this.bearing = bearing;
		fields |= HAS_BEARING;
	}

	public void removeBearing() {
		bearing = 0;
		fields &= ~HAS_BEARING;
	}

	public boolean hasAccuracy() {
		return (fields & HAS_ACCURACY) != 0;
	}

	public float getAccuracy() {
		return accuracy;
	}

	public void setAccuracy(float accuracy) {
		this.accuracy = accuracy;
		fields |= HAS_ACCURACY;
	}

	public void removeAccuracy() {
		accuracy = 0;
		fields &= ~HAS_ACCURACY;
	}

	public boolean hasVerticalAccuracy() {
		return (fields & HAS_VERTICAL_ACCURACY) != 0;
	}

	public float getVerticalAccuracyMeters() {
		return verticalAccuracy;
	}

	public void setVerticalAccuracyMeters(float accuracy) {
		verticalAccuracy = accuracy;
		fields |= HAS_VERTICAL_ACCURACY;
	}

	public void removeVerticalAccuracy() {
		fields &= ~HAS_VERTICAL_ACCURACY;
	}

	public boolean hasSpeedAccuracy() {
		return (fields & HAS_SPEED_ACCURACY) != 0;
	}

	public float getSpeedAccuracyMetersPerSecond() {
		return speedAccuracy;
	}

	public void setSpeedAccuracyMetersPerSecond(float accuracy) {
		speedAccuracy = accuracy;
		fields |= HAS_SPEED_ACCURACY;
	}

	public void removeSpeedAccuracy() {
		fields &= ~HAS_SPEED_ACCURACY;
	}

	public boolean hasBearingAccuracy() {
		return (fields & HAS_BEARING_ACCURACY) != 0;
	}

	public float getBearingAccuracyDegrees() {
		return bearingAccuracy;
	}

	public void setBearingAccuracyDegrees(float accuracy) {
		bearingAccuracy = accuracy;
		fields |= HAS_BEARING_ACCURACY;
	}

	public void removeBearingAccuracy() {
		fields &= ~HAS_BEARING_ACCURACY;
	}

	public boolean isMock() {
		return (fields & IS_MOCK) != 0;
	}

	public boolean isFromMockProvider() {
		return isMock();
	}

	public void setMock(boolean mock) {
		if (mock)
			fields |= IS_MOCK;
		else
			fields &= ~IS_MOCK;
	}

	public void setIsFromMockProvider(boolean mock) {
		setMock(mock);
	}

	public Bundle getExtras() {
		return extras;
	}

	public void setExtras(Bundle extras) {
		this.extras = (extras == null) ? null : new Bundle(extras);
	}

	public boolean isComplete() {
		return provider != null && hasAccuracy() && time != 0 && elapsedRealtimeNanos != 0;
	}

	public void makeComplete() {
		if (provider == null)
			provider = "";
		if (!hasAccuracy())
			setAccuracy(100.0f);
		if (time == 0)
			time = System.currentTimeMillis();
		if (elapsedRealtimeNanos == 0)
			elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos();
	}

	public float distanceTo(Location dest) {
		float[] results = new float[1];
		distanceBetween(latitude, longitude, dest.latitude, dest.longitude, results);
		return results[0];
	}

	public float bearingTo(Location dest) {
		float[] results = new float[2];
		distanceBetween(latitude, longitude, dest.latitude, dest.longitude, results);
		return results[1];
	}

	/* Copyright (C) 2007 The Android Open Source Project */
	private static void computeDistanceAndBearing(double lat1, double lon1,
	                                              double lat2, double lon2, BearingDistanceCache results) {
		// Based on http://www.ngs.noaa.gov/PUBS_LIB/inverse.pdf
		// using the "Inverse Formula" (section 4)

		// Convert lat/long to radians
		lat1 *= Math.PI / 180.0;
		lat2 *= Math.PI / 180.0;
		lon1 *= Math.PI / 180.0;
		lon2 *= Math.PI / 180.0;

		double a = 6378137.0;    // WGS84 major axis
		double b = 6356752.3142; // WGS84 semi-major axis
		double f = (a - b) / a;
		double aSqMinusBSqOverBSq = (a * a - b * b) / (b * b);

		double l = lon2 - lon1;
		double aA = 0.0;
		double u1 = Math.atan((1.0 - f) * Math.tan(lat1));
		double u2 = Math.atan((1.0 - f) * Math.tan(lat2));

		double cosU1 = Math.cos(u1);
		double cosU2 = Math.cos(u2);
		double sinU1 = Math.sin(u1);
		double sinU2 = Math.sin(u2);
		double cosU1cosU2 = cosU1 * cosU2;
		double sinU1sinU2 = sinU1 * sinU2;

		double sigma = 0.0;
		double deltaSigma = 0.0;
		double cosSqAlpha;
		double cos2SM;
		double cosSigma;
		double sinSigma;
		double cosLambda = 0.0;
		double sinLambda = 0.0;

		double lambda = l; // initial guess
		for (int iter = 0; iter < 20; iter++) {
			double lambdaOrig = lambda;
			cosLambda = Math.cos(lambda);
			sinLambda = Math.sin(lambda);
			double t1 = cosU2 * sinLambda;
			double t2 = cosU1 * sinU2 - sinU1 * cosU2 * cosLambda;
			double sinSqSigma = t1 * t1 + t2 * t2;
			sinSigma = Math.sqrt(sinSqSigma);
			cosSigma = sinU1sinU2 + cosU1cosU2 * cosLambda;
			sigma = Math.atan2(sinSigma, cosSigma);
			double sinAlpha = (sinSigma == 0) ? 0.0 : cosU1cosU2 * sinLambda / sinSigma;
			cosSqAlpha = 1.0 - sinAlpha * sinAlpha;
			cos2SM = (cosSqAlpha == 0) ? 0.0 : cosSigma - 2.0 * sinU1sinU2 / cosSqAlpha;

			double uSquared = cosSqAlpha * aSqMinusBSqOverBSq;
			aA = 1 + (uSquared / 16384.0) * (4096.0 + uSquared * (-768 + uSquared * (320.0 - 175.0 * uSquared)));
			double bB = (uSquared / 1024.0) * (256.0 + uSquared * (-128.0 + uSquared * (74.0 - 47.0 * uSquared)));
			double cC = (f / 16.0) * cosSqAlpha * (4.0 + f * (4.0 - 3.0 * cosSqAlpha));
			double cos2SMSq = cos2SM * cos2SM;
			deltaSigma = bB * sinSigma * (cos2SM + (bB / 4.0) * (cosSigma * (-1.0 + 2.0 * cos2SMSq) - (bB / 6.0) * cos2SM * (-3.0 + 4.0 * sinSigma * sinSigma) * (-3.0 + 4.0 * cos2SMSq)));

			lambda = l + (1.0 - cC) * f * sinAlpha * (sigma + cC * sinSigma * (cos2SM + cC * cosSigma * (-1.0 + 2.0 * cos2SM * cos2SM)));

			double delta = (lambda - lambdaOrig) / lambda;
			if (Math.abs(delta) < 1.0e-12) {
				break;
			}
		}

		results.mDistance = (float)(b * aA * (sigma - deltaSigma));
		float initialBearing = (float)Math.atan2(cosU2 * sinLambda,
		                                         cosU1 * sinU2 - sinU1 * cosU2 * cosLambda);
		initialBearing = (float)(initialBearing * (180.0 / Math.PI));
		results.mInitialBearing = initialBearing;
		float finalBearing = (float)Math.atan2(cosU1 * sinLambda,
		                                       -sinU1 * cosU2 + cosU1 * sinU2 * cosLambda);
		finalBearing = (float)(finalBearing * (180.0 / Math.PI));
		results.mFinalBearing = finalBearing;
		results.mLat1 = lat1;
		results.mLat2 = lat2;
		results.mLon1 = lon1;
		results.mLon2 = lon2;
	}

	/**
	 * Copyright (C) 2007 The Android Open Source Project
	 *
	 * Computes the approximate distance in meters between two
	 * locations, and optionally the initial and final bearings of the
	 * shortest path between them.  Distance and bearing are defined using the
	 * WGS84 ellipsoid.
	 *
	 * <p> The computed distance is stored in results[0].  If results has length
	 * 2 or greater, the initial bearing is stored in results[1]. If results has
	 * length 3 or greater, the final bearing is stored in results[2].
	 *
	 * @param startLatitude the starting latitude
	 * @param startLongitude the starting longitude
	 * @param endLatitude the ending latitude
	 * @param endLongitude the ending longitude
	 * @param results an array of floats to hold the results
	 *
	 * @throws IllegalArgumentException if results is null or has length < 1
	 */
	public static void distanceBetween(
	    @FloatRange(from = -90.0, to = 90.0) double startLatitude,
	    @FloatRange(from = -180.0, to = 180.0) double startLongitude,
	    @FloatRange(from = -90.0, to = 90.0) double endLatitude,
	    @FloatRange(from = -180.0, to = 180.0) double endLongitude,
	    float[] results) {
		if (results == null || results.length < 1) {
			throw new IllegalArgumentException("results is null or has length < 1");
		}
		BearingDistanceCache cache = new BearingDistanceCache();
		computeDistanceAndBearing(startLatitude, startLongitude,
		                          endLatitude, endLongitude, cache);
		results[0] = cache.mDistance;
		if (results.length > 1) {
			results[1] = cache.mInitialBearing;
			if (results.length > 2) {
				results[2] = cache.mFinalBearing;
			}
		}
	}

	@Override
	public String toString() {
		StringBuilder s = new StringBuilder("Location[");
		s.append(provider).append(' ').append(String.format("%.6f,%.6f", latitude, longitude));
		if (hasAccuracy())
			s.append(" hAcc=").append(accuracy);
		s.append(" et=").append(elapsedRealtimeNanos / 1000000).append("ms");
		if (hasAltitude())
			s.append(" alt=").append(altitude);
		if (hasSpeed())
			s.append(" vel=").append(speed);
		if (hasBearing())
			s.append(" bear=").append(bearing);
		if (isMock())
			s.append(" mock");
		return s.append(']').toString();
	}

	@Override
	public int describeContents() {
		return 0;
	}

	@Override
	public void writeToParcel(Parcel dest, int flags) {
		dest.writeString(provider);
		dest.writeInt(fields);
		dest.writeLong(time);
		dest.writeLong(elapsedRealtimeNanos);
		dest.writeDouble(elapsedRealtimeUncertaintyNanos);
		dest.writeDouble(latitude);
		dest.writeDouble(longitude);
		dest.writeDouble(altitude);
		dest.writeFloat(speed);
		dest.writeFloat(bearing);
		dest.writeFloat(accuracy);
		dest.writeFloat(verticalAccuracy);
		dest.writeFloat(speedAccuracy);
		dest.writeFloat(bearingAccuracy);
		dest.writeDouble(mslAltitude);
		dest.writeFloat(mslAltitudeAccuracy);
		dest.writeBundle(extras);
	}

	public static final Parcelable.Creator<Location> CREATOR = new Parcelable.Creator<Location>() {
		@Override
		public Location createFromParcel(Parcel in) {
			Location l = new Location(in.readString());
			l.fields = in.readInt();
			l.time = in.readLong();
			l.elapsedRealtimeNanos = in.readLong();
			l.elapsedRealtimeUncertaintyNanos = in.readDouble();
			l.latitude = in.readDouble();
			l.longitude = in.readDouble();
			l.altitude = in.readDouble();
			l.speed = in.readFloat();
			l.bearing = in.readFloat();
			l.accuracy = in.readFloat();
			l.verticalAccuracy = in.readFloat();
			l.speedAccuracy = in.readFloat();
			l.bearingAccuracy = in.readFloat();
			l.mslAltitude = in.readDouble();
			l.mslAltitudeAccuracy = in.readFloat();
			try {
				l.extras = in.readBundle();
			} catch (ReflectiveOperationException e) {
				l.extras = null;
			}
			return l;
		}

		@Override
		public Location[] newArray(int size) {
			return new Location[size];
		}
	};

	/* Copyright (C) 2007 The Android Open Source Project */
	private static class BearingDistanceCache {
		double mLat1 = 0.0;
		double mLon1 = 0.0;
		double mLat2 = 0.0;
		double mLon2 = 0.0;
		float mDistance = 0.0f;
		float mInitialBearing = 0.0f;
		float mFinalBearing = 0.0f;
	}
}
