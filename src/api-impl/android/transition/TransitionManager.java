package android.transition;

import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.WeakHashMap;

/* Layout changes are applied at once, without animation. A transition still starts and
 * ends, on the next turn of the main loop (Android starts it before the next frame), so
 * that code waiting for onTransitionEnd goes on - AndroidX fragments complete an operation
 * there, apps show the next part of a screen. */
public class TransitionManager {
	private static final WeakHashMap<ViewGroup, ArrayList<Transition>> pending = new WeakHashMap<>();
	private static Handler handler;

	public static void beginDelayedTransition(ViewGroup sceneRoot) {
		beginDelayedTransition(sceneRoot, null);
	}

	public static void beginDelayedTransition(final ViewGroup sceneRoot, Transition transition) {
		if (sceneRoot == null || transition == null)
			return;
		final Transition clone = transition.clone();
		synchronized (pending) {
			ArrayList<Transition> list = pending.get(sceneRoot);
			if (list == null) {
				list = new ArrayList<>();
				pending.put(sceneRoot, list);
			}
			list.add(clone);
			if (handler == null)
				handler = new Handler(Looper.getMainLooper());
		}
		handler.post(new Runnable() {
			@Override
			public void run() {
				if (takePending(sceneRoot, clone))
					clone.runToEnd();
			}
		});
	}

	public static void endTransitions(ViewGroup sceneRoot) {
		ArrayList<Transition> list;
		synchronized (pending) {
			list = pending.remove(sceneRoot);
		}
		if (list != null)
			for (Transition transition : list)
				transition.runToEnd();
	}

	private static boolean takePending(ViewGroup sceneRoot, Transition transition) {
		synchronized (pending) {
			ArrayList<Transition> list = pending.get(sceneRoot);
			if (list == null || !list.remove(transition))
				return false;
			if (list.isEmpty())
				pending.remove(sceneRoot);
			return true;
		}
	}
}
