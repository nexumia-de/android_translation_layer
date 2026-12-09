package de.nexumia.atl.conformance;

import android.animation.Keyframe;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.os.Handler;
import android.os.Looper;
import android.test.AndroidTestCase;
import android.view.View;
import android.view.animation.LinearInterpolator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Keyframes: their accessors and the values of an animator built from them. */
public class KeyframeTest extends AndroidTestCase {
	private static final TimeInterpolator SQUARE = new TimeInterpolator() {
		@Override
		public float getInterpolation(float input) {
			return input * input;
		}
	};

	private void onMain(final Runnable test) throws Exception {
		final CountDownLatch done = new CountDownLatch(1);
		final Object[] error = new Object[1];
		new Handler(Looper.getMainLooper()).post(new Runnable() {
			@Override
			public void run() {
				try {
					test.run();
				} catch (Throwable t) {
					error[0] = t;
				}
				done.countDown();
			}
		});
		assertTrue("main thread did not run the test", done.await(10, TimeUnit.SECONDS));
		if (error[0] instanceof Error)
			throw (Error)error[0];
		if (error[0] instanceof RuntimeException)
			throw (RuntimeException)error[0];
	}

	public void testAccessors() {
		Keyframe kf = Keyframe.ofFloat(0.25f, 3f);
		assertEquals(0.25f, kf.getFraction());
		assertEquals(3f, kf.getValue());
		assertTrue(kf.hasValue());
		assertEquals(float.class, kf.getType());
		assertNull(kf.getInterpolator());
		kf.setInterpolator(SQUARE);
		assertSame(SQUARE, kf.getInterpolator());
		Keyframe copy = kf.clone();
		assertSame(SQUARE, copy.getInterpolator());
		assertEquals(3f, copy.getValue());

		assertFalse(Keyframe.ofFloat(0f).hasValue());
		assertEquals(int.class, Keyframe.ofInt(0f, 1).getType());
		assertEquals(5, Keyframe.ofInt(1f, 5).getValue());
		assertFalse(Keyframe.ofInt(1f).hasValue());
		assertEquals("a", Keyframe.ofObject(0f, "a").getValue());
	}

	public void testValueAnimatorFollowsKeyframes() throws Exception {
		onMain(new Runnable() {
			@Override
			public void run() {
				Keyframe middle = Keyframe.ofFloat(0.5f, 10f);
				middle.setInterpolator(SQUARE);
				PropertyValuesHolder pvh = PropertyValuesHolder.ofKeyframe("x",
				    Keyframe.ofFloat(0f, 0f), middle, Keyframe.ofFloat(1f, 0f));
				ValueAnimator animator = ValueAnimator.ofPropertyValuesHolder(pvh);
				animator.setInterpolator(new LinearInterpolator());
				animator.setDuration(1000);
				animator.setCurrentFraction(0.25f);
				// half of the first interval, squared: 10 * 0.25
				assertEquals(2.5f, (Float)animator.getAnimatedValue(), 0.001f);
				animator.setCurrentFraction(0.75f);
				// second interval has no interpolator: linear from 10 to 0
				assertEquals(5f, (Float)animator.getAnimatedValue(), 0.001f);
			}
		});
	}

	public void testIntKeyframes() throws Exception {
		onMain(new Runnable() {
			@Override
			public void run() {
				ValueAnimator animator = ValueAnimator.ofPropertyValuesHolder(
				    PropertyValuesHolder.ofKeyframe("n", Keyframe.ofInt(0f, 0), Keyframe.ofInt(1f, 100)));
				animator.setInterpolator(new LinearInterpolator());
				animator.setCurrentFraction(0.5f);
				assertEquals(50, animator.getAnimatedValue());
			}
		});
	}

	public void testKeyframeWithoutValueTakesTargetValue() throws Exception {
		onMain(new Runnable() {
			@Override
			public void run() {
				View view = new View(getContext());
				view.setTranslationX(4f);
				ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder(view,
				    PropertyValuesHolder.ofKeyframe("translationX", Keyframe.ofFloat(0f), Keyframe.ofFloat(1f, 8f)));
				animator.setInterpolator(new LinearInterpolator());
				animator.setCurrentFraction(0.5f);
				assertEquals(6f, view.getTranslationX(), 0.001f);
			}
		});
	}
}
