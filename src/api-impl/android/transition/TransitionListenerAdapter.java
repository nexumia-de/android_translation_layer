package android.transition;

/* ATL never calls this; it exists so that app classes extending it load */
public abstract class TransitionListenerAdapter implements Transition.TransitionListener {
	public void onTransitionStart(Transition transition) {}

	public void onTransitionEnd(Transition transition) {}

	public void onTransitionCancel(Transition transition) {}

	public void onTransitionPause(Transition transition) {}

	public void onTransitionResume(Transition transition) {}
}
