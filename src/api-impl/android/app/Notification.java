package android.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.session.MediaSession;
import android.net.Uri;
import android.os.Bundle;
import android.os.Parcelable;
import android.widget.RemoteViews;
import java.util.ArrayList;
import java.util.List;

public class Notification implements Parcelable, Cloneable {

	public static final AudioAttributes AUDIO_ATTRIBUTES_DEFAULT = new AudioAttributes();

	public long when;

	public int audioStreamType;

	public int icon;

	public PendingIntent deleteIntent;

	public CharSequence tickerText;

	public int iconLevel;

	public RemoteViews bigContentView;

	public RemoteViews contentView;

	public RemoteViews headsUpContentView;

	public long[] vibrate;

	public int ledARGB;

	public int ledOnMS;

	public int ledOffMS;

	public int flags;

	public int defaults;

	public Uri sound;

	public AudioAttributes audioAttributes;

	public Bundle extras;

	public String category;

	public int priority;

	public PendingIntent contentIntent;

	public int visibility;

	public int number;

	public int color;

	String channelId;

	String text;
	String title;
	List<Action> actions = new ArrayList<Action>();
	PendingIntent intent;
	String iconPath;
	boolean ongoing;
	Style style;
	boolean onlyAlertOnce;
	boolean hasProgress;

	public String toString() {
		return "Notification [" + title + ", " + text + ", " + actions + "]";
	}

	public String getGroup() { return null; }

	@Override
	public Notification clone() {
		try {
			Notification copy = (Notification)super.clone();
			copy.actions = new ArrayList<Action>(actions);
			copy.extras = extras != null ? new Bundle(extras) : null;
			return copy;
		} catch (CloneNotSupportedException e) {
			throw new AssertionError(e);
		}
	}

	public static class Builder {
		private final Context mContext;
		private Notification notification;

		public Builder(Context context) {
			mContext = context;
			notification = new Notification();
		}

		public Builder(Context context, String channelId) {
			this(context);
			notification.channelId = channelId;
		}

		private Builder(Context context, Notification n) {
			mContext = context;
			notification = n;
		}

		/* Android rebuilds a Builder from a posted notification; here the notification keeps all builder state */
		public static Builder recoverBuilder(Context context, Notification n) {
			Builder builder = new Builder(context, n.clone());
			if (builder.notification.style != null)
				builder.notification.style.mBuilder = builder;
			return builder;
		}

		public Builder setChannelId(String channelId) {
			notification.channelId = channelId;
			return this;
		}

		public Builder setWhen(long when) { return this; }

		public Builder setSmallIcon(int icon, int level) {
			notification.iconPath = mContext.getString(icon);
			return this;
		}

		public Builder setContent(RemoteViews contentView) { return this; }

		public Builder setCustomContentView(RemoteViews contentView) { return this; }

		public Builder setCustomBigContentView(RemoteViews contentView) { return this; }

		public Builder setCustomHeadsUpContentView(RemoteViews contentView) { return this; }

		public Builder setColorized(boolean colorize) { return this; }

		public Builder setChronometerCountDown(boolean countDown) { return this; }

		public Builder setSmallIcon(android.graphics.drawable.Icon icon) { return this; }

		public Builder addPerson(Person person) { return this; }

		public Builder setTicker(CharSequence tickerText, RemoteViews contentView) { return this; }

		public Builder setVibrate(long[] pattern) { return this; }

		public Builder setLights(int argb, int onMs, int offMs) { return this; }

		public Builder setOngoing(boolean ongoing) {
			notification.ongoing = ongoing;
			return this;
		}

		public Builder setOnlyAlertOnce(boolean onlyAlertOnce) {
			notification.onlyAlertOnce = onlyAlertOnce;
			return this;
		}

		public Builder setAutoCancel(boolean autoCancel) { return this; }

		public Builder setDefaults(int defaults) { return this; }

		public Builder setContentTitle(CharSequence title) {
			notification.title = title != null ? title.toString() : null;
			return this;
		}

		public Builder setContentText(CharSequence text) {
			notification.text = text != null ? text.toString() : null;
			return this;
		}

		public Builder setContentInfo(CharSequence info) { return this; }

		public Builder setContentIntent(PendingIntent intent) {
			notification.intent = intent;
			notification.contentIntent = intent;
			return this;
		}

		public Builder setDeleteIntent(PendingIntent intent) { return this; }

		public Builder setFullScreenIntent(PendingIntent intent, boolean highPriority) { return this; }

		public Builder setLargeIcon(Bitmap icon) { return this; }

		public Builder setNumber(int number) { return this; }

		public Builder setProgress(int max, int progress, boolean indeterminate) {
			notification.hasProgress = max > 0 || indeterminate;
			return this;
		}

		public Builder setSubText(CharSequence subText) { return this; }

		public Builder setUsesChronometer(boolean useChronometer) { return this; }

		public Builder setPriority(int priority) {
			notification.priority = priority;
			return this;
		}

		public Builder setShowWhen(boolean showWhen) { return this; }

		public Builder setLocalOnly(boolean localOnly) { return this; }

		public Builder setGroup(String group) { return this; }

		public Builder setSortKey(String sortKey) { return this; }

		public Builder setGroupSummary(boolean isGroupSummary) { return this; }

		public Builder setCategory(String category) { return this; }

		public Builder setColor(int argb) { return this; }

		public Builder setVisibility(int visibility) { return this; }

		public Builder setPublicVersion(Notification notification) { return this; }

		public Builder setSound(Uri sound, AudioAttributes audioAttributes) { return this; }

		public Builder addAction(Action action) {
			notification.actions.add(action);
			return this;
		}

		public Builder setStyle(Style style) {
			notification.style = style;
			if (style != null)
				style.mBuilder = this;
			if (style instanceof MediaStyle) {
				notification.ongoing = true;
			}
			return this;
		}

		public Builder setExtras(Bundle extras) { return this; }

		public Builder setLargeIcon(Icon icon) { return this; }

		public Builder setRemoteInputHistory(CharSequence[] history) { return this; }

		public Builder setBadgeIconType(int iconType) { return this; }

		public Builder setSettingsText(CharSequence settingsText) { return this; }

		public Builder setShortcutId(String shortcutId) { return this; }

		public Builder setTimeoutAfter(long timeout) { return this; }

		public Builder setGroupAlertBehavior(int groupAlertBehavior) { return this; }

		public Builder setSound(Uri sound) { return this; }

		public Builder setSmallIcon(int icon) { return this.setSmallIcon(icon, -1); }

		public Builder setTicker(CharSequence tickerText) { return this; }

		public Builder addExtras(Bundle bundle) { return this; }

		public Builder addPerson(String uri) { return this; }

		public Builder setAllowSystemGeneratedContextualActions(boolean allowed) { return this; }

		public Builder setBubbleMetadata(BubbleMetadata data) { return this; }

		public Builder setForegroundServiceBehavior(int behavior) { return this; }

		public Builder setShortCriticalText(String shortCriticalText) { return this; }

		public Notification build() {
			if (notification.style instanceof MessagingStyle) {
				MessagingStyle style = (MessagingStyle)notification.style;
				if (notification.title == null && style.conversationTitle != null)
					notification.title = style.conversationTitle.toString();
				if (notification.text == null && !style.messages.isEmpty()) {
					MessagingStyle.Message last = style.messages.get(style.messages.size() - 1);
					CharSequence sender = last.getSenderPerson() != null ? last.getSenderPerson().getName() : last.getSender();
					notification.text = (sender != null && style.isGroupConversation ? sender + ": " : "") + last.getText();
				}
			}
			return notification;
		}
	}

	public String getChannelId() {
		return channelId;
	}

	public android.graphics.drawable.Icon getSmallIcon() {
		return null;
	}

	public android.graphics.drawable.Icon getLargeIcon() {
		return null;
	}

	public static class Action {

		int icon;
		String title;
		PendingIntent intent;
		public PendingIntent actionIntent;

		public RemoteInput[] getRemoteInputs() {
			return null;
		}

		public String toString() {
			return "Action [" + icon + ", " + title + ", " + intent + "]";
		}

		public static final class Builder {

			private Action action;
			public Builder(int icon, CharSequence title, PendingIntent intent) {
				action = new Action();
				action.icon = icon;
				action.title = String.valueOf(title);
				action.intent = intent;
				action.actionIntent = intent;
			}

			public Builder(Icon icon, CharSequence title, PendingIntent intent) {
				this(0, title, intent);
			}

			public Builder addExtras(Bundle extras) { return this; }

			public Builder addRemoteInput(RemoteInput remoteInput) { return this; }

			public Builder setAllowGeneratedReplies(boolean allowGeneratedReplies) { return this; }

			public Builder setSemanticAction(int semanticAction) { return this; }

			public Builder setContextual(boolean isContextual) { return this; }

			public Builder setAuthenticationRequired(boolean authenticationRequired) { return this; }

			public Builder setEmphasisHint(int emphasisHint) { return this; }

			public Builder setStyleHint(int styleHint) { return this; }

			public Action build() {
				return action;
			}
		}
	}

	/* bubbles are not shown */
	public static final class BubbleMetadata {

		private BubbleMetadata() {}

		public static final class Builder {

			public Builder() {}

			public Builder(String shortcutId) {}

			public Builder(PendingIntent expandIntent, Icon icon) {}

			public Builder setIntent(PendingIntent intent) { return this; }

			public Builder setIcon(Icon icon) { return this; }

			public Builder setDesiredHeight(int height) { return this; }

			public Builder setDesiredHeightResId(int heightResId) { return this; }

			public Builder setAutoExpandBubble(boolean shouldExpand) { return this; }

			public Builder setSuppressNotification(boolean shouldSuppress) { return this; }

			public Builder setSuppressableBubble(boolean suppressable) { return this; }

			public Builder setDeleteIntent(PendingIntent deleteIntent) { return this; }

			public BubbleMetadata build() { return new BubbleMetadata(); }
		}
	}

	public static abstract class Style {

		Builder mBuilder;

		/* androidx (NotificationCompat.*Style) attaches the framework style to the builder this way */
		public void setBuilder(Builder builder) {
			if (mBuilder != builder) {
				mBuilder = builder;
				if (builder != null)
					builder.setStyle(this);
			}
		}

		public Notification build() {
			return mBuilder != null ? mBuilder.build() : null;
		}
	}

	public static class DecoratedCustomViewStyle extends Style {

		public DecoratedCustomViewStyle() {}
	}

	public static class DecoratedMediaCustomViewStyle extends MediaStyle {

		public DecoratedMediaCustomViewStyle() {}
	}

	public static class MediaStyle extends Style {

		public MediaStyle setShowActionsInCompactView(int... viewActions) { return this; }

		public MediaStyle setMediaSession(MediaSession.Token token) { return this; }
	}

	public static class MessagingStyle extends Style {

		CharSequence conversationTitle;
		boolean isGroupConversation;
		List<Message> messages = new ArrayList<Message>();
		List<Message> historicMessages = new ArrayList<Message>();
		Person user;

		public MessagingStyle(CharSequence userDisplayName) {
			user = new Person.Builder().setName(userDisplayName).build();
		}

		public MessagingStyle(Person user) {
			this.user = user;
		}

		public Person getUser() { return user; }

		public CharSequence getUserDisplayName() { return user != null ? user.getName() : null; }

		public MessagingStyle setConversationTitle(CharSequence conversationTitle) {
			this.conversationTitle = conversationTitle;
			return this;
		}

		public CharSequence getConversationTitle() { return conversationTitle; }

		public MessagingStyle setGroupConversation(boolean isGroupConversation) {
			this.isGroupConversation = isGroupConversation;
			return this;
		}

		public boolean isGroupConversation() { return isGroupConversation; }

		public MessagingStyle addMessage(CharSequence text, long timestamp, CharSequence sender) {
			return addMessage(new Message(text, timestamp, sender));
		}

		public MessagingStyle addMessage(CharSequence text, long timestamp, Person sender) {
			return addMessage(new Message(text, timestamp, sender));
		}

		public MessagingStyle addMessage(Message message) {
			messages.add(message);
			return this;
		}

		public MessagingStyle addHistoricMessage(Message message) {
			historicMessages.add(message);
			return this;
		}

		public List<Message> getMessages() { return messages; }

		public List<Message> getHistoricMessages() { return historicMessages; }

		public static final class Message {

			private CharSequence text;
			private long timestamp;
			private CharSequence sender;
			private Person senderPerson;
			private String dataMimeType;
			private Uri dataUri;
			private Bundle extras = new Bundle();

			public Message(CharSequence text, long timestamp, CharSequence sender) {
				this.text = text;
				this.timestamp = timestamp;
				this.sender = sender;
			}

			public Message(CharSequence text, long timestamp, Person sender) {
				this.text = text;
				this.timestamp = timestamp;
				this.senderPerson = sender;
				this.sender = sender != null ? sender.getName() : null;
			}

			public Message setData(String dataMimeType, Uri dataUri) {
				this.dataMimeType = dataMimeType;
				this.dataUri = dataUri;
				return this;
			}

			public CharSequence getText() { return text; }

			public long getTimestamp() { return timestamp; }

			public Bundle getExtras() { return extras; }

			public CharSequence getSender() { return sender; }

			public Person getSenderPerson() { return senderPerson; }

			public String getDataMimeType() { return dataMimeType; }

			public Uri getDataUri() { return dataUri; }
		}
	}

	public static class CallStyle extends Style {

		private CallStyle() {}

		public static CallStyle forIncomingCall(Person person, PendingIntent declineIntent, PendingIntent answerIntent) { return new CallStyle(); }

		public static CallStyle forOngoingCall(Person person, PendingIntent hangUpIntent) { return new CallStyle(); }

		public static CallStyle forScreeningCall(Person person, PendingIntent hangUpIntent, PendingIntent answerIntent) { return new CallStyle(); }

		public CallStyle setIsVideo(boolean isVideo) { return this; }

		public CallStyle setVerificationText(CharSequence verificationText) { return this; }

		public CallStyle setVerificationIcon(Icon verificationIcon) { return this; }

		public CallStyle setAnswerButtonColorHint(int color) { return this; }

		public CallStyle setDeclineButtonColorHint(int color) { return this; }
	}

	public static class BigTextStyle extends Style {

		public BigTextStyle(Notification.Builder builder) {}

		public BigTextStyle setBigContentTitle(CharSequence title) { return this; }

		public BigTextStyle bigText(CharSequence text) { return this; }

		public BigTextStyle setSummaryText(CharSequence summaryText) { return this; }
	}

	public static class InboxStyle extends Style {

		public InboxStyle(Notification.Builder builder) {}

		public InboxStyle setBigContentTitle(CharSequence title) { return this; }

		public InboxStyle setSummaryText(CharSequence summaryText) { return this; }

		public InboxStyle addLine(CharSequence line) { return this; }
	}

	public static class BigPictureStyle extends Style {

		public BigPictureStyle() {}

		public BigPictureStyle(Notification.Builder builder) {}

		public BigPictureStyle setBigContentTitle(CharSequence title) { return this; }

		public BigPictureStyle setSummaryText(CharSequence summaryText) { return this; }

		public BigPictureStyle setContentDescription(CharSequence contentDescription) { return this; }

		public BigPictureStyle bigPicture(Bitmap b) { return this; }

		public BigPictureStyle bigPicture(Icon icon) { return this; }

		public BigPictureStyle showBigPictureWhenCollapsed(boolean show) { return this; }

		public BigPictureStyle bigLargeIcon(Bitmap b) { return this; }

		public BigPictureStyle bigLargeIcon(Icon icon) { return this; }
	}
}
