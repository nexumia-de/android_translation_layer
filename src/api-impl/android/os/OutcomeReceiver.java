package android.os;

/* ATL never calls this; it exists so that app classes extending it load */
public interface OutcomeReceiver<R, E extends Throwable> {
	void onResult(R result);
	default void onError(E error) {}
}
