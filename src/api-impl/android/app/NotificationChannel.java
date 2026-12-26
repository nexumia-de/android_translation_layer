package android.app;

import android.media.AudioAttributes;
import android.net.Uri;
import android.os.VibrationEffect;

public class NotificationChannel {

	private final String id;
	private CharSequence name;
	private int importance;

	public NotificationChannel(String id, CharSequence name, int importance) {
		this.id = id;
		this.name = name;
		this.importance = importance;
	}

	public String getId() { return id; }
	public CharSequence getName() { return name; }
	public void setName(CharSequence name) { this.name = name; }
	public int getImportance() { return importance; }
	public void setImportance(int importance) { this.importance = importance; }

	private int lockscreenVisibility = -1000; // VISIBILITY_NO_OVERRIDE
	private boolean showBadge = true;
	private String parentChannelId;
	private String conversationId;
	private long[] vibrationPattern;
	private VibrationEffect vibrationEffect;
	private boolean vibrate;
	private boolean lights;
	private int lightColor;
	private Uri sound;
	private AudioAttributes audioAttributes;
	private boolean bypassDnd;
	private String description;

	public void setLockscreenVisibility(int visibility) { lockscreenVisibility = visibility; }
	public int getLockscreenVisibility() { return lockscreenVisibility; }
	public void setShowBadge(boolean show) { showBadge = show; }
	public boolean canShowBadge() { return showBadge; }
	public void setConversationId(String parentChannelId, String conversationId) {
		this.parentChannelId = parentChannelId;
		this.conversationId = conversationId;
	}
	public String getParentChannelId() { return parentChannelId; }
	public String getConversationId() { return conversationId; }
	public void setGroup(String grp) {
		this.group = grp;
	}

	public String getGroup() {
		return group;
	}

	private String group;
	public void enableLights(boolean en) { lights = en; }
	public void setLightColor(int color) { lightColor = color; }
	public void setVibrationPattern(long[] pattern) {
		vibrationPattern = pattern;
		vibrate = pattern != null && pattern.length > 0;
	}
	public long[] getVibrationPattern() { return vibrationPattern; }
	public void setVibrationEffect(VibrationEffect effect) {
		vibrationEffect = effect;
		vibrate = effect != null;
	}
	public VibrationEffect getVibrationEffect() { return vibrationEffect; }
	public void enableVibration(boolean en) { vibrate = en; }
	public void setSound(Uri uri, AudioAttributes attrs) {
		sound = uri;
		audioAttributes = attrs;
	}
	public boolean shouldShowLights() { return lights; }
	public int getLightColor() { return lightColor; }
	public boolean shouldVibrate() { return vibrate; }
	public Uri getSound() { return sound; }
	public AudioAttributes getAudioAttributes() { return audioAttributes; }
	/* the user never changed a channel's sound here */
	public boolean hasUserSetSound() { return false; }
	public void setDescription(String description) { this.description = description; }
	public String getDescription() { return description; }
	public void setBypassDnd(boolean bypassDnd) { this.bypassDnd = bypassDnd; }
	public boolean canBypassDnd() { return bypassDnd; }
	/* the desktop has no bubbles and no conversations the user marked as important */
	public boolean canBubble() { return false; }
	public boolean isImportantConversation() { return false; }
}
