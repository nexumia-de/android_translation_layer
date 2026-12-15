package de.nexumia.atl.conformance;

import android.R;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.test.AndroidTestCase;
import android.view.View;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Layouts are inflated on worker threads without a Looper (Discord builds MaterialButtons
 * that way); giving such a view a state list animator must not throw.
 */
public class StateListAnimatorThreadTest extends AndroidTestCase {
	public void testSetOnWorkerThread() throws Exception {
		final AtomicReference<Throwable> error = new AtomicReference<Throwable>();
		Thread worker = new Thread() {
			@Override
			public void run() {
				try {
					View view = new View(getContext());
					StateListAnimator animator = new StateListAnimator();
					animator.addState(new int[] {R.attr.state_enabled},
					                  ObjectAnimator.ofFloat(null, "translationZ", 0f, 2f));
					view.setStateListAnimator(animator);
				} catch (Throwable t) {
					error.set(t);
				}
			}
		};
		worker.start();
		worker.join(10000);
		assertFalse(worker.isAlive());
		assertNull(String.valueOf(error.get()), error.get());
	}
}
