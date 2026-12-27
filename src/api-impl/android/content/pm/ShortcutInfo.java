package android.content.pm;

import android.app.Person;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.LocusId;
import android.graphics.drawable.Icon;
import android.os.Parcelable;
import android.os.PersistableBundle;
import android.os.UserHandle;
import java.util.Set;

/** What the app put into the builder. ATL has no launcher that shows shortcuts. */
public class ShortcutInfo implements Parcelable {
	public static final Creator<ShortcutInfo> CREATOR = null;

	public static final int DISABLED_REASON_NOT_DISABLED = 0;

	private String id;
	private String packageName;
	private Intent[] intents;
	private final long timestamp = System.currentTimeMillis();
	private ComponentName activity;
	private Set<String> categories;
	private CharSequence disabledMessage;
	private PersistableBundle extras;
	private LocusId locusId;
	private CharSequence longLabel;
	private int rank;
	private CharSequence shortLabel;

	public String getId() {
		return id;
	}

	public String getPackage() {
		return packageName;
	}

	public Intent getIntent() {
		return intents == null || intents.length == 0 ? null : intents[intents.length - 1];
	}

	public Intent[] getIntents() {
		return intents;
	}

	public long getLastChangedTimestamp() {
		return timestamp;
	}

	public int getDisabledReason() {
		return DISABLED_REASON_NOT_DISABLED;
	}

	public UserHandle getUserHandle() {
		return android.os.Process.myUserHandle();
	}

	public boolean hasKeyFieldsOnly() {
		return false;
	}

	public boolean isCached() {
		return false;
	}

	public boolean isDeclaredInManifest() {
		return false;
	}

	public boolean isDynamic() {
		return false;
	}

	public boolean isEnabled() {
		return true;
	}

	public boolean isImmutable() {
		return false;
	}

	public boolean isPinned() {
		return false;
	}

	public ComponentName getActivity() {
		return activity;
	}

	public Set<String> getCategories() {
		return categories;
	}

	public CharSequence getDisabledMessage() {
		return disabledMessage;
	}

	public PersistableBundle getExtras() {
		return extras;
	}

	public LocusId getLocusId() {
		return locusId;
	}

	public CharSequence getLongLabel() {
		return longLabel;
	}

	public int getRank() {
		return rank;
	}

	public CharSequence getShortLabel() {
		return shortLabel;
	}

	public static class Builder {
		private final ShortcutInfo info = new ShortcutInfo();

		public Builder(Context context, String id) {
			info.id = id;
			info.packageName = context.getPackageName();
		}

		public ShortcutInfo build() {
			return info;
		}

		public Builder setExcludedFromSurfaces(int surfaces) {
			return this;
		}

		public Builder setIcon(Icon icon) {
			return this;
		}

		public Builder setIntent(Intent intent) {
			info.intents = new Intent[] {intent};
			return this;
		}

		public Builder setIntents(Intent[] intents) {
			info.intents = intents;
			return this;
		}

		public Builder setLongLived(boolean longLived) {
			return this;
		}

		public Builder setPersons(Person[] persons) {
			return this;
		}

		public Builder setActivity(ComponentName activity) {
			info.activity = activity;
			return this;
		}

		public Builder setCategories(Set<String> categories) {
			info.categories = categories;
			return this;
		}

		public Builder setDisabledMessage(CharSequence disabledMessage) {
			info.disabledMessage = disabledMessage;
			return this;
		}

		public Builder setExtras(PersistableBundle extras) {
			info.extras = extras;
			return this;
		}

		public Builder setLocusId(LocusId locusId) {
			info.locusId = locusId;
			return this;
		}

		public Builder setLongLabel(CharSequence longLabel) {
			info.longLabel = longLabel;
			return this;
		}

		public Builder setRank(int rank) {
			info.rank = rank;
			return this;
		}

		public Builder setShortLabel(CharSequence shortLabel) {
			info.shortLabel = shortLabel;
			return this;
		}
	}
}
