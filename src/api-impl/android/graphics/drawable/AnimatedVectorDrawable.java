package android.graphics.drawable;

import android.animation.Animator;
import android.animation.AnimatorInflater;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.content.res.Resources.Theme;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.util.Log;
import com.android.internal.R;
import java.io.IOException;
import java.util.ArrayList;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

/*
 * A VectorDrawable whose groups and paths are moved by animators, as AOSP did before the render
 * thread drew them (API 21-23): each <target> names a group, path or the vector itself, and its
 * animator sets that object's properties (rotation, trimPathEnd, fillColor, ...) through their
 * setters. Every frame of a running animator draws the drawable again.
 */
public class AnimatedVectorDrawable extends Drawable implements Animatable2 {
	private static final String TAG = "AnimatedVectorDrawable";

	private final AnimatedVectorDrawableState mState;
	/* the vector and the animators of this instance; the state keeps the inflated originals */
	private VectorDrawable mVectorDrawable;
	private final AnimatorSet mAnimatorSet = new AnimatorSet();
	private final ArrayList<AnimationCallback> callbacks = new ArrayList<>();

	public AnimatedVectorDrawable() {
		this(new AnimatedVectorDrawableState(), null);
	}

	private AnimatedVectorDrawable(AnimatedVectorDrawableState state, Resources res) {
		mState = state;
		if (state.mVectorDrawable != null)
			setVectorDrawable((VectorDrawable)state.mVectorDrawable.getConstantState().newDrawable(res));
		mAnimatorSet.addListener(new AnimatorListenerAdapter() {
			@Override
			public void onAnimationStart(Animator animation) {
				for (AnimationCallback callback : new ArrayList<>(callbacks))
					callback.onAnimationStart(AnimatedVectorDrawable.this);
			}

			@Override
			public void onAnimationEnd(Animator animation) {
				for (AnimationCallback callback : new ArrayList<>(callbacks))
					callback.onAnimationEnd(AnimatedVectorDrawable.this);
			}
		});
	}

	/* this instance's own vector (its own groups and paths to animate) and copies of the
	 * animators pointed at them */
	private void setVectorDrawable(VectorDrawable vector) {
		mVectorDrawable = (VectorDrawable)vector.mutate();
		// the vector changes in every frame: a cached bitmap would show the first one
		mVectorDrawable.setAllowCaching(false);
		mVectorDrawable.setCallback(mVectorCallback);
		ArrayList<Animator> animators = new ArrayList<>();
		for (int i = 0; i < mState.mAnimators.size(); i++) {
			Object target = mVectorDrawable.getTargetByName(mState.mTargetNames.get(i));
			if (target == null) {
				Log.w(TAG, "no target named " + mState.mTargetNames.get(i));
				continue;
			}
			Animator animator = mState.mAnimators.get(i).clone();
			animator.setTarget(target);
			listenForFrames(animator);
			animators.add(animator);
		}
		mAnimatorSet.playTogether(animators);
	}

	private final ValueAnimator.AnimatorUpdateListener mUpdateListener = new ValueAnimator.AnimatorUpdateListener() {
		@Override
		public void onAnimationUpdate(ValueAnimator animation) {
			invalidateSelf();
		}
	};

	private void listenForFrames(Animator animator) {
		if (animator instanceof AnimatorSet) {
			for (Animator child : ((AnimatorSet)animator).getChildAnimations())
				listenForFrames(child);
		} else if (animator instanceof ValueAnimator) {
			((ValueAnimator)animator).addUpdateListener(mUpdateListener);
		}
	}

	private final Callback mVectorCallback = new Callback() {
		@Override
		public void invalidateDrawable(Drawable who) {
			invalidateSelf();
		}

		@Override
		public void scheduleDrawable(Drawable who, Runnable what, long when) {
			scheduleSelf(what, when);
		}

		@Override
		public void unscheduleDrawable(Drawable who, Runnable what) {
			unscheduleSelf(what);
		}
	};

	@Override
	public void inflate(Resources res, XmlPullParser parser, AttributeSet attrs, Theme theme)
	    throws XmlPullParserException, IOException {
		int eventType = parser.getEventType();
		final int innerDepth = parser.getDepth() + 1;
		while (eventType != XmlPullParser.END_DOCUMENT && (parser.getDepth() >= innerDepth || eventType != XmlPullParser.END_TAG)) {
			if (eventType == XmlPullParser.START_TAG) {
				final String tagName = parser.getName();
				if ("animated-vector".equals(tagName)) {
					TypedArray a = obtainAttributes(res, theme, attrs, R.styleable.AnimatedVectorDrawable);
					int drawableRes = a.getResourceId(R.styleable.AnimatedVectorDrawable_drawable, 0);
					a.recycle();
					if (drawableRes != 0) {
						Drawable drawable = res.getDrawable(drawableRes, theme);
						if (drawable instanceof VectorDrawable)
							mState.mVectorDrawable = (VectorDrawable)drawable;
						else
							Log.w(TAG, "android:drawable is no vector: " + drawable);
					}
				} else if ("target".equals(tagName)) {
					TypedArray a = obtainAttributes(res, theme, attrs, R.styleable.AnimatedVectorDrawableTarget);
					String target = a.getString(R.styleable.AnimatedVectorDrawableTarget_name);
					int id = a.getResourceId(R.styleable.AnimatedVectorDrawableTarget_animation, 0);
					a.recycle();
					if (target != null && id != 0) {
						try {
							Animator animator = AnimatorInflater.loadAnimator(res, theme, id);
							if (animator != null) {
								mState.mAnimators.add(animator);
								mState.mTargetNames.add(target);
							}
						} catch (Exception e) {
							Log.w(TAG, "animator of " + target + " not loaded", e);
						}
					}
				}
			}
			eventType = parser.next();
		}
		if (mState.mVectorDrawable != null)
			setVectorDrawable((VectorDrawable)mState.mVectorDrawable.getConstantState().newDrawable(res));
	}

	@Override
	public ConstantState getConstantState() {
		return mState;
	}

	@Override
	public void draw(Canvas canvas) {
		if (mVectorDrawable != null)
			mVectorDrawable.draw(canvas);
	}

	@Override
	protected void onBoundsChange(Rect bounds) {
		if (mVectorDrawable != null)
			mVectorDrawable.setBounds(bounds);
	}

	@Override
	public int getIntrinsicWidth() {
		return mVectorDrawable != null ? mVectorDrawable.getIntrinsicWidth() : -1;
	}

	@Override
	public int getIntrinsicHeight() {
		return mVectorDrawable != null ? mVectorDrawable.getIntrinsicHeight() : -1;
	}

	@Override
	public int getAlpha() {
		return mVectorDrawable != null ? mVectorDrawable.getAlpha() : 255;
	}

	@Override
	public void setAlpha(int alpha) {
		if (mVectorDrawable != null)
			mVectorDrawable.setAlpha(alpha);
	}

	@Override
	public void setColorFilter(ColorFilter colorFilter) {
		if (mVectorDrawable != null)
			mVectorDrawable.setColorFilter(colorFilter);
	}

	@Override
	public ColorFilter getColorFilter() {
		return mVectorDrawable != null ? mVectorDrawable.getColorFilter() : null;
	}

	@Override
	public void setTintList(ColorStateList tint) {
		if (mVectorDrawable != null)
			mVectorDrawable.setTintList(tint);
	}

	@Override
	public void setTintMode(PorterDuff.Mode tintMode) {
		if (mVectorDrawable != null)
			mVectorDrawable.setTintMode(tintMode);
	}

	@Override
	public boolean isStateful() {
		return mVectorDrawable != null && mVectorDrawable.isStateful();
	}

	@Override
	protected boolean onStateChange(int[] state) {
		return mVectorDrawable != null && mVectorDrawable.setState(state);
	}

	@Override
	public int getOpacity() {
		return mVectorDrawable != null ? mVectorDrawable.getOpacity() : super.getOpacity();
	}

	@Override
	public void setAutoMirrored(boolean mirrored) {
		if (mVectorDrawable != null)
			mVectorDrawable.setAutoMirrored(mirrored);
	}

	@Override
	public boolean isAutoMirrored() {
		return mVectorDrawable != null && mVectorDrawable.isAutoMirrored();
	}

	public void registerAnimationCallback(AnimationCallback callback) {
		if (callback != null)
			callbacks.add(callback);
	}

	public boolean unregisterAnimationCallback(AnimationCallback callback) {
		return callbacks.remove(callback);
	}

	public void clearAnimationCallbacks() {
		callbacks.clear();
	}

	public void start() {
		if (mAnimatorSet.isStarted())
			return;
		mAnimatorSet.start();
		invalidateSelf();
	}

	public void stop() {
		mAnimatorSet.end();
	}

	/* back to the first frame, without running */
	public void reset() {
		mAnimatorSet.cancel();
		resetAnimators(mAnimatorSet);
		invalidateSelf();
	}

	private static void resetAnimators(Animator animator) {
		if (animator instanceof AnimatorSet) {
			for (Animator child : ((AnimatorSet)animator).getChildAnimations())
				resetAnimators(child);
		} else if (animator instanceof ValueAnimator) {
			((ValueAnimator)animator).setCurrentPlayTime(0);
		}
	}

	public boolean isRunning() {
		return mAnimatorSet.isRunning();
	}

	private static class AnimatedVectorDrawableState extends ConstantState {
		VectorDrawable mVectorDrawable;
		final ArrayList<Animator> mAnimators = new ArrayList<>();
		final ArrayList<String> mTargetNames = new ArrayList<>();

		@Override
		public Drawable newDrawable() {
			return new AnimatedVectorDrawable(this, null);
		}

		@Override
		public Drawable newDrawable(Resources res) {
			return new AnimatedVectorDrawable(this, res);
		}

		@Override
		public int getChangingConfigurations() {
			return 0;
		}
	}
}
