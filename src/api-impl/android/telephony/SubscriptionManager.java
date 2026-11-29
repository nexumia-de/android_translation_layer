package android.telephony;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

/* There is no SIM to report to apps: every query answers "no subscription". */
public class SubscriptionManager {

	public static final int INVALID_SUBSCRIPTION_ID = -1;
	public static final int DEFAULT_SUBSCRIPTION_ID = Integer.MAX_VALUE;
	public static final int INVALID_SIM_SLOT_INDEX = -1;

	public SubscriptionManager() {}

	public static SubscriptionManager from(Context context) {
		return new SubscriptionManager();
	}

	public static int getDefaultSubscriptionId() { return INVALID_SUBSCRIPTION_ID; }

	public static int getDefaultDataSubscriptionId() { return INVALID_SUBSCRIPTION_ID; }

	public static int getDefaultVoiceSubscriptionId() { return INVALID_SUBSCRIPTION_ID; }

	public static int getDefaultSmsSubscriptionId() { return INVALID_SUBSCRIPTION_ID; }

	public static int getActiveDataSubscriptionId() { return INVALID_SUBSCRIPTION_ID; }

	public static int getSlotIndex(int subscriptionId) { return INVALID_SIM_SLOT_INDEX; }

	public static boolean isValidSubscriptionId(int subscriptionId) { return false; }

	public static boolean isUsableSubscriptionId(int subscriptionId) { return false; }

	public List getActiveSubscriptionInfoList() { return new ArrayList(); }

	public int getActiveSubscriptionInfoCount() { return 0; }

	public int getActiveSubscriptionInfoCountMax() { return 0; }

	public boolean isNetworkRoaming(int subscriptionId) { return false; }

	public String getPhoneNumber(int subscriptionId) { return ""; }

	public void addOnSubscriptionsChangedListener(OnSubscriptionsChangedListener listener) {}

	public void addOnSubscriptionsChangedListener(Executor executor, OnSubscriptionsChangedListener listener) {}

	public void removeOnSubscriptionsChangedListener(OnSubscriptionsChangedListener listener) {}

	public static class OnSubscriptionsChangedListener {

		public OnSubscriptionsChangedListener() {}

		public void onSubscriptionsChanged() {}
	}
}
