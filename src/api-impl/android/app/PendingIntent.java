package android.app;

import android.atl.ATLLoadedApp;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.GestureDetector;

public class PendingIntent implements Parcelable {

	private int requestCode;
	Intent intent;
	int type; // 0: activity, 1: service, 2: broadcast

	private PendingIntent(int requestCode, Intent intent, int type) {
		this.requestCode = requestCode;
		this.intent = intent;
		this.type = type;
	}
	public static PendingIntent getBroadcast(Context context, int requestCode, Intent intent, int flags) {
		return new PendingIntent(requestCode, intent, 2);
	}

	/* Android returns the same PendingIntent for the same request code and an
	 * Intent.filterEquals() intent, so apps can cancel or unregister with a new copy. */
	@Override
	public boolean equals(Object o) {
		if (!(o instanceof PendingIntent))
			return false;
		PendingIntent other = (PendingIntent)o;
		return type == other.type && requestCode == other.requestCode && intent.filterEquals(other.intent);
	}

	@Override
	public int hashCode() {
		return (type * 31 + requestCode) * 31 + intent.filterHashCode();
	}

	/** @hide the Intent it was made for (NFC foreground dispatch fills it in) */
	public Intent atlGetIntent() {
		return intent;
	}

	public IntentSender getIntentSender() {
		return new IntentSender(this);
	}

	public void send(Context context, int code, Intent fillIn) {
		Intent intent = this.intent;
		if (fillIn != null) {
			Bundle extras = intent.getExtras() != null ? new Bundle(intent.getExtras()) : new Bundle();
			if (fillIn.getExtras() != null)
				extras.putAll(fillIn.getExtras());
			intent = new Intent(intent);
			intent.replaceExtras(extras);
		}
		send(intent);
	}

	public void send() {
		send(intent);
	}

	private void send(Intent intent) {
		Context context = ATLLoadedApp.getPrimaryApplication().getApplication();
		if (type == 0) { // type Activity
			context.startActivity(intent);
		} else if (type == 1) { // type Service
			context.startService(intent);
		} else if (type == 2) { // type Broadcast
			context.sendBroadcast(intent);
		}
	}

	public static PendingIntent getActivity(Context context, int requestCode, Intent intent, int flags) {
		return new PendingIntent(requestCode, intent, 0);
	}

	public static PendingIntent getService(Context context, int requestCode, Intent intent, int flags) {
		return new PendingIntent(requestCode, intent, 1);
	}

	public static PendingIntent getActivities(Context context, int requestCode, Intent[] intents, int flags, Bundle options) {
		return new PendingIntent(requestCode, intents[0], 0);
	}

	public String toString() {
		return "PendingIntent [requestCode=" + requestCode + ", intent=" + intent + ", type="
		     + new String[] {"activity", "service", "broadcast"}[type] + "]";
	}

	public void cancel() {}

	public class CanceledException extends Exception {
	}

	public String getTargetPackage() {
		return getCreatorPackage();
	}

	public String getCreatorPackage() {
		return ATLLoadedApp.getPrimaryApplication().pkg.packageName;
	}

	public int getCreatorUid() {
		return ATLLoadedApp.getPrimaryApplication().pkg.applicationInfo.uid;
	}

	public static PendingIntent getForegroundService(Context context, int requestCode, Intent intent, int flags) {
		return getService(context, requestCode, intent, flags);
	}

	public boolean isActivity() {
		return type == 0;
	}

	public boolean isService() {
		return type == 1;
	}

	public boolean isBroadcast() {
		return type == 2;
	}

	public static PendingIntent getActivity(Context context, int requestCode, Intent intent, int flags, android.os.Bundle options) {
		return getActivity(context, requestCode, intent, flags);
	}
}
