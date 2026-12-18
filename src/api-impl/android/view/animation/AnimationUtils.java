package android.view.animation;

import android.content.Context;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.util.AttributeSet;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;

public class AnimationUtils {
	public static Animation loadAnimation(Context context, int dummy) { return new Animation(); }

	public static long currentAnimationTimeMillis() {
		return System.currentTimeMillis();
	}

	public static Interpolator loadInterpolator(Context context, int id) {
		return loadInterpolator(context.getResources(), context.getTheme(), id);
	}

	/* the interpolators ATL has; callers must never get null */
	public static Interpolator loadInterpolator(Resources res, Resources.Theme theme, int id) {
		try (XmlResourceParser parser = res.getXml(id)) {
			int type;
			while ((type = parser.next()) != XmlPullParser.START_TAG && type != XmlPullParser.END_DOCUMENT) {}
			AttributeSet attrs = Xml.asAttributeSet(parser);
			final String ns = "http://schemas.android.com/apk/res/android";
			switch (parser.getName()) {
				case "accelerateInterpolator":
					return new AccelerateInterpolator(attrs.getAttributeFloatValue(ns, "factor", 1.0f));
				case "decelerateInterpolator":
					return new DecelerateInterpolator(attrs.getAttributeFloatValue(ns, "factor", 1.0f));
				case "accelerateDecelerateInterpolator":
					return new AccelerateDecelerateInterpolator();
				case "pathInterpolator":
					return new PathInterpolator(res, theme, attrs);
				default:
					return new LinearInterpolator();
			}
		} catch (Exception e) {
			android.util.Log.w("AnimationUtils", "interpolator " + Integer.toHexString(id) + " not loaded", e);
			return new LinearInterpolator();
		}
	}
}
