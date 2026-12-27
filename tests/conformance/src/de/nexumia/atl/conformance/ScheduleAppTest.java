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

	/** a regular font file gives a regular font unless the app sets the weight */
	public void testFontStyle() throws Exception {
		File regular = null;
		File[] fonts = new File("/system/fonts").listFiles();
		if (fonts != null) {
			for (File font : fonts) {
				if (font.getName().equals("Roboto-Regular.ttf") || (regular == null && font.getName().endsWith("-Regular.ttf")))
					regular = font;
			}
		}
		if (regular == null)
			return;
		assertEquals(FontStyle.FONT_WEIGHT_NORMAL, new Font.Builder(regular).build().getStyle().getWeight());
		assertEquals(FontStyle.FONT_WEIGHT_BOLD, new Font.Builder(regular).setWeight(FontStyle.FONT_WEIGHT_BOLD).build().getStyle().getWeight());
	}

	public void testPopupWindowWithoutContent() {
		PopupWindow popup = new PopupWindow(getContext());
		View content = new View(getContext());
		popup.setContentView(content);
		popup.setBackgroundDrawable(new ColorDrawable(0xff000000));
		popup.setContentView(null);
		assertNull(popup.getContentView());
	}

	/** a shortcut keeps what its builder was given */
	public void testShortcutInfo() {
		android.content.Intent intent = new android.content.Intent("android.intent.action.VIEW");
		android.content.pm.ShortcutInfo info = new android.content.pm.ShortcutInfo.Builder(getContext(), "an-id")
			.setShortLabel("short").setLongLabel("long").setIntent(intent).setRank(2).build();
		assertEquals("an-id", info.getId());
		assertEquals(getContext().getPackageName(), info.getPackage());
		assertEquals("short", info.getShortLabel().toString());
		assertEquals("long", info.getLongLabel().toString());
		assertEquals("android.intent.action.VIEW", info.getIntent().getAction());
		assertEquals(2, info.getRank());
		assertTrue(info.isEnabled());
	}

	/** the constructor Flutter's embedding uses (API 28) */
	public void testTaskDescription() {
		android.app.ActivityManager.TaskDescription description = new android.app.ActivityManager.TaskDescription("label", 0, 0xff102030);
		assertEquals("label", description.getLabel());
		assertEquals(0xff102030, description.getPrimaryColor());
	}
}
