package android.service.quicksettings;

import android.graphics.drawable.Icon;

/* The state an app gives its quick settings tile. The desktop shows no tiles of apps. */
public final class Tile {
	public static final int STATE_UNAVAILABLE = 0;
	public static final int STATE_INACTIVE = 1;
	public static final int STATE_ACTIVE = 2;

	private int state = STATE_ACTIVE;
	private Icon icon;
	private CharSequence label;
	private CharSequence subtitle;
	private CharSequence contentDescription;
	private CharSequence stateDescription;

	Tile() {}

	public int getState() {
		return state;
	}

	public void setState(int state) {
		this.state = state;
	}

	public Icon getIcon() {
		return icon;
	}

	public void setIcon(Icon icon) {
		this.icon = icon;
	}

	public CharSequence getLabel() {
		return label;
	}

	public void setLabel(CharSequence label) {
		this.label = label;
	}

	public CharSequence getSubtitle() {
		return subtitle;
	}

	public void setSubtitle(CharSequence subtitle) {
		this.subtitle = subtitle;
	}

	public CharSequence getContentDescription() {
		return contentDescription;
	}

	public void setContentDescription(CharSequence contentDescription) {
		this.contentDescription = contentDescription;
	}

	public CharSequence getStateDescription() {
		return stateDescription;
	}

	public void setStateDescription(CharSequence stateDescription) {
		this.stateDescription = stateDescription;
	}

	public void updateTile() {}
}
