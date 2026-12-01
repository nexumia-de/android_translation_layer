package android.adservices.common;

/* ATL never calls this; it exists so that app classes extending it load */
public interface AdServicesOutcomeReceiver<R, E extends Throwable> {
	void onResult(R result);
	default void onError(E error) {}
}
