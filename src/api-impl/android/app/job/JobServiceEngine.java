package android.app.job;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class JobServiceEngine {
	public JobServiceEngine(android.app.Service service) {}

	public final android.os.IBinder getBinder() {
		return null;
	}

	public abstract boolean onStartJob(JobParameters params);

	public abstract boolean onStopJob(JobParameters params);

	public void jobFinished(JobParameters params, boolean needsReschedule) {}
}
