package android.app;

import java.util.ArrayList;
import java.util.List;

public class NotificationChannelGroup {

	private final String id;
	private CharSequence name;
	private String description;
	final List<NotificationChannel> channels = new ArrayList<NotificationChannel>();

	public NotificationChannelGroup(String id, CharSequence name) {
		this.id = id;
		this.name = name;
	}

	public String getId() { return id; }

	public CharSequence getName() { return name; }

	public String getDescription() { return description; }

	public void setDescription(String description) { this.description = description; }

	public List<NotificationChannel> getChannels() { return new ArrayList<NotificationChannel>(channels); }

	public boolean isBlocked() { return false; }
}
