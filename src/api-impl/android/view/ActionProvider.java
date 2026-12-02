package android.view;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class ActionProvider {
	public interface VisibilityListener {
		void onActionProviderVisibilityChanged(boolean isVisible);
	}

	public ActionProvider(android.content.Context context) {}

	public abstract View onCreateActionView();
}
