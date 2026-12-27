package de.nexumia.atl.conformance;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.graphics.drawable.ColorDrawable;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontStyle;
import android.provider.Settings;
import android.security.NetworkSecurityPolicy;
import android.test.AndroidTestCase;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.PopupWindow;
import java.io.File;

/** What a conference schedule app (appcompat toolbar, spinner, Compose) needed in December 2026. */
public class ScheduleAppTest extends AndroidTestCase {
	public void testDefaultAlarmAlertUri() {
		assertEquals("content://settings/system/alarm_alert", Settings.System.DEFAULT_ALARM_ALERT_URI.toString());
	}

	public void testNetworkSecurityPolicy() {
		NetworkSecurityPolicy policy = NetworkSecurityPolicy.getInstance();
		assertNotNull(policy);
		policy.isCleartextTrafficPermitted();
		policy.isCleartextTrafficPermitted("example.org");
	}

	/** the child is as wide as it wants to be, and the view scrolls within that */
	public void testHorizontalScrollView() {
		HorizontalScrollView scroll = new HorizontalScrollView(getContext());
		View child = new android.widget.FrameLayout(getContext());
		child.setMinimumWidth(1000);
		scroll.addView(child, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, 50));
		scroll.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(50, View.MeasureSpec.EXACTLY));
		scroll.layout(0, 0, 300, 50);
		assertEquals(1000, child.getMeasuredWidth());
		scroll.scrollTo(200, 0);
		assertEquals(200, scroll.getScrollX());
		scroll.scrollTo(5000, 0);
		assertEquals(700, scroll.getScrollX());
		scroll.scrollTo(-10, 0);
		assertEquals(0, scroll.getScrollX());
	}

	/** an animator without a property name sets nothing and does not throw */
	public void testAnimatorWithoutPropertyName() {
		ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder(new View(getContext()), PropertyValuesHolder.ofFloat("", 0f, 1f));
		animator.setupStartValues();
		animator.setCurrentPlayTime(0);
	}

	/** weight and slant of a font come from its file unless the app sets them */
	public void testFontStyleFromFile() throws Exception {
		File bold = null, regular = null;
		File[] fonts = new File("/system/fonts").listFiles();
		if (fonts != null) {
			for (File font : fonts) {
				if (font.getName().endsWith("-Bold.ttf") && bold == null)
					bold = font;
				if (font.getName().endsWith("-Regular.ttf") && regular == null)
					regular = font;
			}
		}
		if (bold != null)
			assertEquals(FontStyle.FONT_WEIGHT_BOLD, new Font.Builder(bold).build().getStyle().getWeight());
		if (regular != null) {
			assertEquals(FontStyle.FONT_WEIGHT_NORMAL, new Font.Builder(regular).build().getStyle().getWeight());
			assertEquals(FontStyle.FONT_WEIGHT_BOLD, new Font.Builder(regular).setWeight(FontStyle.FONT_WEIGHT_BOLD).build().getStyle().getWeight());
		}
	}

	public void testPopupWindowWithoutContent() {
		PopupWindow popup = new PopupWindow(getContext());
		View content = new View(getContext());
		popup.setContentView(content);
		popup.setBackgroundDrawable(new ColorDrawable(0xff000000));
		popup.setContentView(null);
		assertNull(popup.getContentView());
	}
}
