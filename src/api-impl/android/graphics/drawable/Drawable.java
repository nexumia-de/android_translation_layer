package android.graphics.drawable;

import android.atl.GskCanvas;
import android.atl.annotation.Export;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.content.res.Resources.Theme;
import android.content.res.TypedArray;
import android.content.res.XmlResourceParser;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlendMode;
import android.graphics.BlendModeColorFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.LayoutDirection;
import android.util.TypedValue;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

public class Drawable {
	public static interface Callback {
		public void invalidateDrawable(Drawable drawable);
		public void scheduleDrawable(Drawable drawable, Runnable runnable, long time);
		public void unscheduleDrawable(Drawable drawable, Runnable runnable);
	}

	static final BlendMode DEFAULT_BLEND_MODE = BlendMode.SRC_IN;
	static final PorterDuff.Mode DEFAULT_TINT_MODE = PorterDuff.Mode.SRC_IN;

	private Rect mBounds = new Rect();
	private int[] mStateSet = new int[0];
	public long paintable;

	private Callback callback = null;

	/* Color filter and tint. Kept per drawable, so every drawable behaves as if mutated. */
	private ColorFilter mColorFilter;
	private ColorStateList mTintList;
	private PorterDuff.Mode mTintMode = DEFAULT_TINT_MODE;
	private PorterDuffColorFilter mTintFilter;
	/* paintable is a native filter paintable (see setFilteredPaintable) */
	private boolean mFilteredPaintable;
	private boolean mInSetTintMode;

	public Drawable() {
		this.paintable = native_constructor();
	}

	public Drawable(long paintable) {
		native_ref(paintable);
		this.paintable = paintable;
	}

	protected void setPaintable(long paintable) {
		if (this.paintable != 0)
			native_unref(this.paintable);
		if (paintable != 0)
			native_ref(paintable);
		this.paintable = paintable;
	}

	public int getChangingConfigurations() {
		return 0;
	}

	public void setChangingConfigurations(int bitmap) {}

	public ConstantState getConstantState() {
		return new ConstantState() {
			@Override
			public Drawable newDrawable(Resources res) {
				return Drawable.this;
			}

			@Override
			public Drawable newDrawable() {
				return Drawable.this;
			}

			@Override
			public int getChangingConfigurations() {
				return Drawable.this.getChangingConfigurations();
			}
		};
	}

	public static abstract class ConstantState {

		public abstract Drawable newDrawable(Resources res);

		public abstract Drawable newDrawable();

		public Drawable newDrawable(Resources res, Theme theme) {
			return newDrawable(res);
		}

		public abstract int getChangingConfigurations();

		public boolean canApplyTheme() {
			return false;
		}
	}

	@Export
	public void setBounds(int left, int top, int right, int bottom) {
		boolean changed = left != mBounds.left || top != mBounds.top || right != mBounds.right || bottom != mBounds.bottom;
		mBounds.set(left, top, right, bottom);
		if (changed)
			onBoundsChange(mBounds);
	}

	public void setBounds(Rect bounds) {
		setBounds(bounds.left, bounds.top, bounds.right, bounds.bottom);
	}

	public final Rect getBounds() {
		return mBounds;
	}

	@Export
	public void draw(Canvas canvas) {
		if (canvas instanceof GskCanvas) {
			if (mBounds.left != 0 || mBounds.top != 0)
				canvas.translate(mBounds.left, mBounds.top);
			native_draw(paintable, ((GskCanvas)canvas).snapshot, mBounds.width(), mBounds.height());
			if (mBounds.left != 0 || mBounds.top != 0)
				canvas.translate(-mBounds.left, -mBounds.top);
		}
	}

	public boolean setState(int[] stateSet) {
		if (!Arrays.equals(this.mStateSet, stateSet)) {
			this.mStateSet = stateSet;
			return onStateChange(stateSet);
		}
		return false;
	}

	public int[] getState() {
		return mStateSet;
	}

	public void setCallback(Callback callback) {
		this.callback = callback;
	}

	public Callback getCallback() {
		return this.callback;
	}

	public void invalidateSelf() {
		if (paintable != 0)
			native_invalidate(paintable);

		/* this shouldn't ever be needed with Gtk, but let's play it safe for now */
		if (this.callback != null) {
			callback.invalidateDrawable(this);
		}
	}

	public void scheduleSelf(Runnable runnable, long time) {
		if (this.callback != null) {
			callback.scheduleDrawable(this, runnable, time);
		}
	}

	public void unscheduleSelf(Runnable runnable) {
		if (this.callback != null) {
			callback.unscheduleDrawable(this, runnable);
		}
	}

	public boolean isVisible() {
		return true;
	}

	public boolean setVisible(boolean visible, boolean restart) {
		return false;
	}

	protected static TypedArray obtainAttributes(Resources r, Theme theme, AttributeSet set, int[] attrs) {
		if (theme != null)
			return theme.obtainStyledAttributes(set, attrs, 0, 0);
		else
			return r.obtainAttributes(set, attrs);
	}

	private int mLevel = 0;

	public void clearColorFilter() {
		setColorFilter(null);
	}

	public final int getLevel() {
		return mLevel;
	}

	public final boolean setLevel(int level) {
		if (mLevel != level) {
			mLevel = level;
			return onLevelChange(level);
		}
		return false;
	}

	protected boolean onLevelChange(int level) {
		return false;
	}

	public void setColorFilter(int color, PorterDuff.Mode mode) {
		setColorFilter(new PorterDuffColorFilter(color, mode));
	}
	public void setColorFilter(ColorFilter filter) {
		if (mColorFilter != filter) {
			mColorFilter = filter;
			colorFilterChanged();
		}
	}

	public ColorFilter getColorFilter() {
		return mColorFilter;
	}

	/**
	 * Draws the child paintable through this drawable's color filter or tint. For drawables
	 * whose paintable is drawn natively (bitmaps, nine-patches).
	 */
	void setFilteredPaintable(long child) {
		if (child == 0) {
			setPaintable(0);
			mFilteredPaintable = false;
			return;
		}
		long filtered = native_filter_paintable_new(child);
		setPaintable(filtered);
		native_unref(filtered);
		mFilteredPaintable = true;
		applyColorFilter(getEffectiveColorFilter());
	}

	/* the color filter wins over the tint, as in AOSP */
	ColorFilter getEffectiveColorFilter() {
		return mColorFilter != null ? mColorFilter : mTintFilter;
	}

	/* called when the effective color filter changed */
	void applyColorFilter(ColorFilter filter) {
		if (mFilteredPaintable)
			native_set_color_filter(paintable, filter != null ? filter.toColorMatrix() : null);
	}

	private void colorFilterChanged() {
		applyColorFilter(getEffectiveColorFilter());
		invalidateSelf();
	}

	private boolean updateTint() {
		PorterDuffColorFilter tintFilter = updateTintFilter(mTintFilter, mTintList, mTintMode);
		if (tintFilter == mTintFilter)
			return false;
		mTintFilter = tintFilter;
		colorFilterChanged();
		return true;
	}

	public Drawable mutate() {
		return this;
	}

	@Export
	public int getIntrinsicWidth() { return -1; }

	@Export
	public int getIntrinsicHeight() { return -1; }

	public void setTintList(ColorStateList tint) {
		mTintList = tint;
		updateTint();
	}

	public void setTint(int tint) {
		setTintList(ColorStateList.valueOf(tint));
	}

	public static BlendMode parseBlendMode(int value, BlendMode defaultMode) {
		return defaultMode;
	}

	/* Copyright (C) 2006 The Android Open Source Project */
	BlendModeColorFilter updateBlendModeFilter(BlendModeColorFilter blendFilter, ColorStateList tint, BlendMode blendMode) {
		if (tint == null || blendMode == null) {
			return null;
		}

		final int color = tint.getColorForState(getState(), Color.TRANSPARENT);
		if (blendFilter == null || blendFilter.getColor() != color
		    || blendFilter.getMode() != blendMode) {
			return new BlendModeColorFilter(color, blendMode);
		}
		return blendFilter;
	}

	/* Copyright (C) 2006 The Android Open Source Project */
	PorterDuffColorFilter updateTintFilter(PorterDuffColorFilter tintFilter, ColorStateList tint, PorterDuff.Mode tintMode) {
		if (tint == null || tintMode == null) {
			return null;
		}
		final int color = tint.getColorForState(getState(), Color.TRANSPARENT);
		if (tintFilter == null || tintFilter.getColor() != color || tintFilter.getMode() != tintMode) {
			return new PorterDuffColorFilter(color, tintMode);
		}
		return tintFilter;
	}

	public boolean isStateful() {
		return mTintList != null && mTintList.isStateful();
	}

	/* As in AOSP, setTintMode and setTintBlendMode call each other, so a subclass may override
	 * either. Without an override the second call stores the mode. */
	public void setTintMode(PorterDuff.Mode tintMode) {
		if (mInSetTintMode) {
			mTintMode = tintMode;
			updateTint();
			return;
		}
		mInSetTintMode = true;
		try {
			setTintBlendMode(blendModeFromPorterDuff(tintMode));
		} finally {
			mInSetTintMode = false;
		}
	}

	private static BlendMode blendModeFromPorterDuff(PorterDuff.Mode mode) {
		if (mode == null)
			return null;
		switch (mode) {
			case ADD:
				return BlendMode.PLUS;
			case MULTIPLY:
				return BlendMode.MODULATE;
			default:
				return BlendMode.valueOf(mode.name());
		}
	}

	public boolean isProjected() { return false; }

	public static Drawable createFromXml(Resources resources, XmlResourceParser parser) throws XmlPullParserException, IOException {
		return createFromXml(resources, parser, null);
	}

	public static Drawable createFromXml(Resources resources, XmlResourceParser parser, Theme theme) throws XmlPullParserException, IOException {
		int type;
		while ((type = parser.next()) != XmlPullParser.START_TAG && type != XmlPullParser.END_DOCUMENT)
			;
		if (type != XmlPullParser.START_TAG)
			throw new XmlPullParserException("No start tag found");

		return createFromXmlInner(resources, parser, parser, theme);
	}

	public static Drawable createFromXmlInner(Resources resources, XmlPullParser parser, AttributeSet attrs) throws XmlPullParserException, IOException {
		return createFromXmlInner(resources, parser, attrs, null);
	}

	public static Drawable createFromXmlInner(Resources resources, XmlPullParser parser, AttributeSet attrs, Theme theme) throws XmlPullParserException, IOException {
		switch (parser.getName()) {
			case "color": {
				ColorDrawable drawable = new ColorDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			/* without its transitions, which only animate between the states (Material's switch thumb) */
			case "animated-selector": {
				AnimatedStateListDrawable drawable = new AnimatedStateListDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "selector": {
				StateListDrawable drawable = new StateListDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "shape": {
				GradientDrawable drawable = new GradientDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "bitmap": {
				BitmapDrawable drawable = new BitmapDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "transition": {
				return new Drawable();
			}
			case "ripple": {
				RippleDrawable drawable = new RippleDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "vector": {
				VectorDrawable drawable = new VectorDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "layer-list": {
				LayerDrawable drawable = new LayerDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "nine-patch": {
				return new NinePatchDrawable(resources, null, null, null, null);
			}
			case "animation-list": {
				return new AnimationDrawable();
			}
			case "adaptive-icon": {
				AdaptiveIconDrawable drawable = new AdaptiveIconDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "rotate": {
				RotateDrawable drawable = new RotateDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "inset": {
				InsetDrawable drawable = new InsetDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "clip": {
				ClipDrawable drawable = new ClipDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			case "animated-vector": {
				AnimatedVectorDrawable drawable = new AnimatedVectorDrawable();
				drawable.inflate(resources, parser, attrs, theme);
				return drawable;
			}
			/* framework-res's progress spinners: the animated item when animations are on
			 * (AOSP picks by the animator duration scale) */
			case "com.android.internal.graphics.drawable.AnimationScaleListDrawable": {
				Drawable animated = null;
				Drawable first = null;
				final int innerDepth = parser.getDepth() + 1;
				int type;
				while ((type = parser.next()) != XmlPullParser.END_DOCUMENT && (parser.getDepth() >= innerDepth || type != XmlPullParser.END_TAG)) {
					if (type != XmlPullParser.START_TAG || parser.getDepth() > innerDepth || !parser.getName().equals("item"))
						continue;
					TypedArray a = obtainAttributes(resources, theme, attrs, com.android.internal.R.styleable.AnimationScaleListDrawableItem);
					Drawable item = a.getDrawable(com.android.internal.R.styleable.AnimationScaleListDrawableItem_drawable);
					a.recycle();
					if (first == null)
						first = item;
					if (item instanceof Animatable && animated == null)
						animated = item;
				}
				return animated != null ? animated : first;
			}
		}

		/* a Drawable subclass named by the tag or by <drawable class="...">, as AOSP's
		 * DrawableInflater does since API 24 (Instagram's tab bar icons) */
		String name = parser.getName();
		if (name.equals("drawable"))
			name = attrs.getAttributeValue(null, "class");
		if (name != null && name.indexOf('.') >= 0) {
			Drawable drawable = inflateFromClass(resources, name);
			if (drawable != null)
				drawable.inflate(resources, parser, attrs, theme);
			return drawable;
		}

		return null;
	}

	private static final java.util.HashMap<String, java.lang.reflect.Constructor<? extends Drawable>> sDrawableConstructors = new java.util.HashMap<>();

	private static Drawable inflateFromClass(Resources resources, String className) throws XmlPullParserException {
		try {
			java.lang.reflect.Constructor<? extends Drawable> constructor;
			synchronized (sDrawableConstructors) {
				constructor = sDrawableConstructors.get(className);
				if (constructor == null) {
					/* the class loader set on the Resources, else the app's: ATL's Resources
					 * default to the system class loader, which does not see app classes */
					Class<?> clazz;
					try {
						clazz = Class.forName(className, false, resources.getClassLoader());
					} catch (ClassNotFoundException e) {
						try {
							clazz = Class.forName(className, false, android.app.ActivityThread.currentApplication().getClassLoader());
						} catch (ClassNotFoundException e2) {
							/* a framework class ATL does not have (framework-res's
							 * com.android.internal.graphics.drawable.AnimationScaleListDrawable):
							 * no drawable, as before this was supported */
							android.util.Log.w("Drawable", "no drawable class " + className);
							return null;
						}
					}
					constructor = clazz.asSubclass(Drawable.class).getConstructor();
					constructor.setAccessible(true);
					sDrawableConstructors.put(className, constructor);
				}
			}
			return constructor.newInstance();
		} catch (Exception e) {
			XmlPullParserException xe = new XmlPullParserException("Error inflating class " + className);
			xe.initCause(e);
			throw xe;
		}
	}

	public static Drawable createFromResourceStream(Resources resources, TypedValue value, InputStream is, String file,
	                                                Object object) {
		if (!file.endsWith(".9.png")) {
			final Bitmap bm = BitmapFactory.decodeStream(is);
			if (bm == null)
				return null;
			/* the image's density from the resource (an xxhdpi icon is a third of its pixels at
			 * ATL's density), as BitmapFactory.decodeResourceStream sets it on Android */
			if (value != null && value.density == TypedValue.DENSITY_DEFAULT)
				bm.setDensity(DisplayMetrics.DENSITY_DEFAULT);
			else if (value != null && value.density != TypedValue.DENSITY_NONE)
				bm.setDensity(value.density);
			return new BitmapDrawable(resources, bm);
		}
		Path path = Paths.get(android.os.Environment.getExternalStorageDirectory().getPath(), file);
		if (!Files.exists(path)) {
			try (InputStream inputStream = resources.getAssets().openNonAsset(file)) {
				if (inputStream != null) {
					Files.createDirectories(path.getParent());
					Files.copy(inputStream, path);
				}
			} catch (IOException e) {
				e.printStackTrace();
			}
		}
		/* the image's density from the resource, the screen's from the resources */
		float scale = 1;
		if (value != null && value.density > 0 && value.density != TypedValue.DENSITY_NONE && resources != null)
			scale = resources.getDisplayMetrics().densityDpi / (float)value.density;
		return new NinePatchDrawable(path.toString(), scale);
	}

	public static Drawable createFromPath(String path) {
		if (path == null)
			return null;

		if (path.endsWith(".9.png"))
			return new NinePatchDrawable(path);
		long paintable = native_paintable_from_path(path);
		return new Drawable(paintable);
	}

	protected boolean onStateChange(int[] stateSet) {
		return mTintList != null && mTintList.isStateful() && updateTint();
	}

	public void setAlpha(int alpha) {}

	public boolean getPadding(Rect padding) {
		return false;
	}

	public void copyBounds(Rect bounds) {
		bounds.set(mBounds);
	}

	public int getMinimumWidth() {
		return 10; // FIXME
	}
	public int getMinimumHeight() {
		return 10; // FIXME
	}

	protected void onBoundsChange(Rect bounds) {}

	public void setDither(boolean dither) {}

	public void setAutoMirrored(boolean mirrored) {}

	public boolean isAutoMirrored() {
		return false;
	}

	public void jumpToCurrentState() {}

	public boolean setLayoutDirection(int layoutDirection) {
		return false;
	}

	public void setHotspot(float x, float y) {}

	public int getLayoutDirection() {
		return LayoutDirection.LTR;
	}

	static int resolveDensity(Resources r, int parentDensity) {
		final int densityDpi = r == null ? parentDensity : r.getDisplayMetrics().densityDpi;
		return densityDpi == 0 ? DisplayMetrics.DENSITY_DEFAULT : densityDpi;
	}

	public void setFilterBitmap(boolean filter) {}

	public void setHotspotBounds(int left, int top, int right, int bottom) {}

	public Drawable getCurrent() {
		return this;
	}

	public Rect copyBounds() {
		return new Rect(mBounds);
	}

	public int getAlpha() {
		return 0xFF;
	}

	public int getOpacity() {
		return android.graphics.PixelFormat.TRANSLUCENT;
	}

	public static int resolveOpacity(int op1, int op2) {
		if (op1 == op2)
			return op1;
		if (op1 == android.graphics.PixelFormat.UNKNOWN || op2 == android.graphics.PixelFormat.UNKNOWN)
			return android.graphics.PixelFormat.UNKNOWN;
		if (op1 == android.graphics.PixelFormat.TRANSLUCENT || op2 == android.graphics.PixelFormat.TRANSLUCENT)
			return android.graphics.PixelFormat.TRANSLUCENT;
		if (op1 == android.graphics.PixelFormat.TRANSPARENT || op2 == android.graphics.PixelFormat.TRANSPARENT)
			return android.graphics.PixelFormat.TRANSPARENT;
		return android.graphics.PixelFormat.OPAQUE;
	}

	public boolean isFilterBitmap() {
		return false;
	}

	public void getOutline(android.graphics.Outline outline) {
		outline.setRect(getBounds());
		outline.setAlpha(0);
	}

	public android.graphics.Region getTransparentRegion() {
		return null;
	}

	public Rect getDirtyBounds() {
		return getBounds();
	}

	public void getHotspotBounds(Rect outRect) {
		outRect.set(getBounds());
	}

	public android.graphics.Insets getOpticalInsets() {
		return android.graphics.Insets.NONE;
	}

	public boolean onLayoutDirectionChanged(int layoutDirection) {
		return false;
	}

	public boolean hasFocusStateSpecified() {
		return false;
	}

	public void setTintBlendMode(BlendMode blendMode) {
		setTintMode(BlendMode.blendModeToPorterDuffMode(blendMode));
	}

	public boolean canApplyTheme() {
		return false;
	}

	public void applyTheme(Theme theme) {}

	public void inflate(Resources r, XmlPullParser parser, AttributeSet attrs, Theme theme) throws XmlPullParserException, IOException {}

	public void inflate(Resources r, XmlPullParser parser, AttributeSet attrs) throws XmlPullParserException, IOException {
		inflate(r, parser, attrs, null);
	}

	public static Drawable createFromStream(InputStream is, String srcName) {
		Bitmap bitmap = BitmapFactory.decodeStream(is);
		return bitmap == null ? null : new BitmapDrawable(null, bitmap);
	}

	@SuppressWarnings("removal")
	protected void finalize() throws Throwable {
		try {
			if (paintable != 0)
				native_unref(paintable);
			paintable = 0;
		} finally {
			super.finalize();
		}
	}

	protected static native long native_paintable_from_path(String path);
	protected native long native_constructor();
	protected native void native_invalidate(long paintable);
	protected native void native_draw(long paintable, long snapshot, int width, int height);
	protected native void native_ref(long paintable);
	protected native void native_unref(long paintable);
	private static native long native_filter_paintable_new(long child);
	private static native void native_set_color_filter(long paintable, float[] matrix);
}
