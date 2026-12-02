package android.print;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class PrintDocumentAdapter {
	public void onStart() {}

	public void onFinish() {}
}
