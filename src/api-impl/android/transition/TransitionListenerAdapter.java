package android.transition;

/* the listener TransitionManager calls when a transition starts and ends */
public abstract class TransitionListenerAdapter implements Transition.TransitionListener {
	public void onTransitionStart(Transition transition) {}

	public void onTransitionEnd(Transition transition) {}

	public void onTransitionCancel(Transition transition) {}

	public void onTransitionPause(Transition transition) {}

	public void onTransitionResume(Transition transition) {}
}
