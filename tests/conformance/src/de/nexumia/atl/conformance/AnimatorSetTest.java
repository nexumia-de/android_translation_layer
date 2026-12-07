package de.nexumia.atl.conformance;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.View;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Animator sets nested in sets, with a start delay: the end listener must run (screens wait for it). */
public class AnimatorSetTest extends AndroidTestCase {
	private void runAndWait(final boolean nested, final long startDelay) throws Exception {
		final CountDownLatch ended = new CountDownLatch(1);
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				View view = new View(getContext());
				Animator move;
				if (nested) {
					AnimatorSet path = new AnimatorSet();
					path.playTogether(ObjectAnimator.ofFloat(view, "translationX", 0f, 10f),
					                  ObjectAnimator.ofFloat(view, "translationY", 0f, 10f));
					move = path;
				} else {
					move = ObjectAnimator.ofFloat(view, "translationX", 0f, 10f);
				}
				ObjectAnimator fade = ObjectAnimator.ofFloat(view, "alpha", 0f, 1f);
				fade.setDuration(150);
				AnimatorSet inner = new AnimatorSet();
				inner.setDuration(200);
				inner.playTogether(move, fade);
				AnimatorSet outer = new AnimatorSet();
				outer.addListener(new AnimatorListenerAdapter() {
					@Override
					public void onAnimationEnd(Animator animation) {
						ended.countDown();
					}
				});
				outer.playTogether(inner);
				outer.setStartDelay(startDelay);
				outer.start();
			}
		});
		assertTrue("onAnimationEnd not called", ended.await(10, TimeUnit.SECONDS));
	}

	public void testSetEnds() throws Exception {
		runAndWait(false, 0);
	}

	public void testNestedSetWithStartDelayEnds() throws Exception {
		runAndWait(true, 300);
	}
}
