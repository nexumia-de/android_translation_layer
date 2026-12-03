package android.provider;

import android.content.Context;

public class Telephony {

	public static class Sms {
		/* There is no default SMS app: Android returns null as well when none is set
		 * (Instagram's login screen asks on every tap). */
		public static String getDefaultSmsPackage(Context context) {
			return null;
		}
	}
}
