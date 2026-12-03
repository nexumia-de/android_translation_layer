package android.view;

import android.os.IBinder;

public interface WindowManager {
	public android.view.Display getDefaultDisplay();

	public WindowMetrics getCurrentWindowMetrics();

	public WindowMetrics getMaximumWindowMetrics();

	public void addView(View view, ViewGroup.LayoutParams params);

	public void updateViewLayout(View view, ViewGroup.LayoutParams params);

	public void removeView(View view);

	public void removeViewImmediate(View view);

	public class LayoutParams extends ViewGroup.LayoutParams {
		/* the compositor decides blur and insets */
		public void setBlurBehindRadius(int blurBehindRadius) {}

		public void setFitInsetsTypes(int types) {}

		public static final int FLAG_KEEP_SCREEN_ON = 0x00000080;
		public static final int FLAG_DIM_BEHIND = 2;
		public static final int FLAG_NOT_FOCUSABLE = 8;

		public float screenBrightness = -1;
		public int softInputMode;
		public int x;
		public int y;
		public int windowAnimations;
		public int flags;
		public float alpha;
		public float dimAmount = 1.0f;
		public int type;
		public IBinder token;
		public int format;
		public int layoutInDisplayCutoutMode;
		public String packageName;
		public int rotationAnimation;
		public int gravity;
		public float horizontalMargin;
		public float verticalMargin;
		public float buttonBrightness = -1;
		public int screenOrientation = -1;
		public int systemUiVisibility;
		private CharSequence mTitle = "";

		public static final int LAYOUT_CHANGED = 1 << 0;
		public static final int TYPE_CHANGED = 1 << 1;
		public static final int FLAGS_CHANGED = 1 << 2;
		public static final int FORMAT_CHANGED = 1 << 3;
		public static final int ANIMATION_CHANGED = 1 << 4;
		public static final int DIM_AMOUNT_CHANGED = 1 << 5;
		public static final int TITLE_CHANGED = 1 << 6;
		public static final int ALPHA_CHANGED = 1 << 7;
		public static final int SOFT_INPUT_MODE_CHANGED = 1 << 9;
		public static final int SCREEN_ORIENTATION_CHANGED = 1 << 10;
		public static final int SCREEN_BRIGHTNESS_CHANGED = 1 << 11;
		public static final int ROTATION_ANIMATION_CHANGED = 1 << 12;

		public LayoutParams(int w, int h, int type, int flags, int format) {
			super(w, h);
			this.type = type;
			this.flags = flags;
			this.format = format;
		}

		public LayoutParams(int w, int h, int xpos, int ypos, int type, int flags, int format) {
			this(w, h, type, flags, format);
			this.x = xpos;
			this.y = ypos;
		}

		public LayoutParams(int type, int flags) {
			this(type);
			this.flags = flags;
		}

		public LayoutParams(int type, int flags, int format) {
			this(type, flags);
			this.format = format;
		}

		public LayoutParams(int type) {
			super(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
			this.type = type;
		}

		public LayoutParams() {}

		public void setTitle(CharSequence title) {
			mTitle = title != null ? title : "";
		}

		public CharSequence getTitle() {
			return mTitle;
		}

		public void setFitInsetsSides(int sides) {}

		/* AOSP's: copies what differs and reports which groups changed */
		public final int copyFrom(LayoutParams o) {
			int changes = 0;
			if (width != o.width || height != o.height || x != o.x || y != o.y || gravity != o.gravity
			    || horizontalMargin != o.horizontalMargin || verticalMargin != o.verticalMargin
			    || layoutInDisplayCutoutMode != o.layoutInDisplayCutoutMode || systemUiVisibility != o.systemUiVisibility) {
				width = o.width;
				height = o.height;
				x = o.x;
				y = o.y;
				gravity = o.gravity;
				horizontalMargin = o.horizontalMargin;
				verticalMargin = o.verticalMargin;
				layoutInDisplayCutoutMode = o.layoutInDisplayCutoutMode;
				systemUiVisibility = o.systemUiVisibility;
				changes |= LAYOUT_CHANGED;
			}
			if (type != o.type) {
				type = o.type;
				changes |= TYPE_CHANGED;
			}
			if (flags != o.flags) {
				flags = o.flags;
				changes |= FLAGS_CHANGED;
			}
			if (format != o.format) {
				format = o.format;
				changes |= FORMAT_CHANGED;
			}
			if (windowAnimations != o.windowAnimations) {
				windowAnimations = o.windowAnimations;
				changes |= ANIMATION_CHANGED;
			}
			if (token == null)
				token = o.token;
			if (packageName == null)
				packageName = o.packageName;
			if (!mTitle.equals(o.mTitle) && o.mTitle != null) {
				mTitle = o.mTitle;
				changes |= TITLE_CHANGED;
			}
			if (alpha != o.alpha) {
				alpha = o.alpha;
				changes |= ALPHA_CHANGED;
			}
			if (dimAmount != o.dimAmount) {
				dimAmount = o.dimAmount;
				changes |= DIM_AMOUNT_CHANGED;
			}
			if (screenBrightness != o.screenBrightness || buttonBrightness != o.buttonBrightness) {
				screenBrightness = o.screenBrightness;
				buttonBrightness = o.buttonBrightness;
				changes |= SCREEN_BRIGHTNESS_CHANGED;
			}
			if (rotationAnimation != o.rotationAnimation) {
				rotationAnimation = o.rotationAnimation;
				changes |= ROTATION_ANIMATION_CHANGED;
			}
			if (screenOrientation != o.screenOrientation) {
				screenOrientation = o.screenOrientation;
				changes |= SCREEN_ORIENTATION_CHANGED;
			}
			if (softInputMode != o.softInputMode) {
				softInputMode = o.softInputMode;
				changes |= SOFT_INPUT_MODE_CHANGED;
			}
			return changes;
		}
	}
}
