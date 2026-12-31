package android.media.metrics;

/* API 31. ATL reports no media metrics: getSystemService(Context.MEDIA_METRICS_SERVICE) gives
 * null, which apps handle; the class exists so that their casts of that null do not fail */
public final class MediaMetricsManager {
	private MediaMetricsManager() {}
}
