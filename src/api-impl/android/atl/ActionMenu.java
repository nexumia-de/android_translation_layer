package android.atl;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.Menu;
import android.view.MenuItem;
import android.view.SubMenu;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/**
 * A menu kept in Java only, for UI that is built from it again whenever it changes (the floating
 * action mode). Items are ordered by their order value, items of the same order in the order they
 * were added, as in Android's MenuBuilder.
 */
public class ActionMenu implements Menu {

	/** Told whenever an item is added, removed or changed. */
	public interface OnChangedListener {
		void onMenuChanged(ActionMenu menu);
	}

	private final Context context;
	private final List<Item> items = new ArrayList<>();
	private OnChangedListener listener;

	public ActionMenu(Context context) {
		this.context = context;
	}

	public void setOnChangedListener(OnChangedListener listener) {
		this.listener = listener;
	}

	void changed() {
		if (listener != null)
			listener.onMenuChanged(this);
	}

	/** The visible items, in display order. */
	public List<MenuItem> getVisibleItems() {
		List<MenuItem> visible = new ArrayList<>();
		for (Item item : items)
			if (item.visible)
				visible.add(item);
		return visible;
	}

	private Item addItem(int groupId, int itemId, int order, CharSequence title) {
		Item item = new Item(this, groupId, itemId, order, title);
		int i = items.size();
		while (i > 0 && items.get(i - 1).order > order)
			i--;
		items.add(i, item);
		changed();
		return item;
	}

	private CharSequence string(int resId) {
		return resId != 0 ? context.getResources().getText(resId) : null;
	}

	@Override
	public MenuItem add(int groupId, int itemId, int order, CharSequence title) {
		return addItem(groupId, itemId, order, title);
	}

	@Override
	public MenuItem add(int groupId, int itemId, int order, int titleRes) {
		return addItem(groupId, itemId, order, string(titleRes));
	}

	@Override
	public MenuItem add(int titleRes) {
		return addItem(0, 0, 0, string(titleRes));
	}

	@Override
	public MenuItem add(CharSequence title) {
		return addItem(0, 0, 0, title);
	}

	@Override
	public SubMenu addSubMenu(int groupId, int itemId, int order, CharSequence title) {
		Item item = addItem(groupId, itemId, order, title);
		item.subMenu = new Sub(context, item);
		return item.subMenu;
	}

	@Override
	public SubMenu addSubMenu(int groupId, int itemId, int order, int titleRes) {
		return addSubMenu(groupId, itemId, order, string(titleRes));
	}

	@Override
	public SubMenu addSubMenu(int titleRes) {
		return addSubMenu(0, 0, 0, string(titleRes));
	}

	@Override
	public MenuItem findItem(int id) {
		for (Item item : items) {
			if (item.id == id)
				return item;
			if (item.subMenu != null) {
				MenuItem found = item.subMenu.findItem(id);
				if (found != null)
					return found;
			}
		}
		return null;
	}

	@Override
	public MenuItem getItem(int index) {
		return items.get(index);
	}

	@Override
	public void clear() {
		items.clear();
		changed();
	}

	@Override
	public void removeGroup(int groupId) {
		for (int i = items.size() - 1; i >= 0; i--)
			if (items.get(i).groupId == groupId)
				items.remove(i);
		changed();
	}

	@Override
	public void removeItem(int id) {
		for (int i = 0; i < items.size(); i++) {
			if (items.get(i).id == id) {
				items.remove(i);
				changed();
				return;
			}
		}
	}

	@Override
	public void setGroupCheckable(int group, boolean checkable, boolean exclusive) {
		for (Item item : items)
			if (item.groupId == group)
				item.checkable = checkable;
	}

	@Override
	public void setGroupVisible(int group, boolean visible) {
		for (Item item : items)
			if (item.groupId == group)
				item.visible = visible;
		changed();
	}

	@Override
	public int size() {
		return items.size();
	}

	@Override
	public boolean hasVisibleItems() {
		for (Item item : items)
			if (item.visible)
				return true;
		return false;
	}

	@Override
	public int addIntentOptions(int groupId, int itemId, int order, ComponentName caller, Intent[] specifics, Intent intent, int flags, MenuItem[] outSpecificItems) {
		return 0;
	}

	@Override
	public void close() {}

	private static class Sub extends ActionMenu implements SubMenu {
		private final Item item;

		Sub(Context context, Item item) {
			super(context);
			this.item = item;
		}

		@Override
		public MenuItem getItem() {
			return item;
		}

		@Override
		public void clearHeader() {}

		@Override
		public SubMenu setIcon(Drawable icon) {
			item.setIcon(icon);
			return this;
		}
	}

	public static class Item implements MenuItem {
		private final ActionMenu menu;
		private final int groupId;
		private final int id;
		private final int order;
		private CharSequence title;
		private CharSequence titleCondensed;
		private Drawable icon;
		private int iconRes;
		private boolean visible = true;
		private boolean enabled = true;
		private boolean checkable;
		private boolean checked;
		private int showAsAction;
		private View actionView;
		private Intent intent;
		private Sub subMenu;
		private OnMenuItemClickListener clickListener;
		private char alphabeticShortcut;
		private char numericShortcut;

		Item(ActionMenu menu, int groupId, int id, int order, CharSequence title) {
			this.menu = menu;
			this.groupId = groupId;
			this.id = id;
			this.order = order;
			this.title = title;
		}

		/** Runs the item's own click listener, then its intent; true when one of them took the click. */
		public boolean invoke() {
			if (clickListener != null && clickListener.onMenuItemClick(this))
				return true;
			if (intent != null) {
				try {
					menu.context.startActivity(intent);
					return true;
				} catch (Exception e) {
					android.util.Log.w("ActionMenu", "Can't find activity to handle intent", e);
				}
			}
			return false;
		}

		@Override
		public MenuItem setIcon(int iconRes) {
			this.iconRes = iconRes;
			this.icon = null;
			return this;
		}

		@Override
		public MenuItem setIcon(Drawable icon) {
			this.icon = icon;
			this.iconRes = 0;
			return this;
		}

		@Override
		public Drawable getIcon() {
			if (icon == null && iconRes != 0)
				icon = menu.context.getDrawable(iconRes);
			return icon;
		}

		@Override
		public MenuItem setIconTintList(ColorStateList tint) {
			return this;
		}

		@Override
		public MenuItem setVisible(boolean visible) {
			if (this.visible != visible) {
				this.visible = visible;
				menu.changed();
			}
			return this;
		}

		@Override
		public boolean isVisible() {
			return visible;
		}

		@Override
		public MenuItem setEnabled(boolean enabled) {
			if (this.enabled != enabled) {
				this.enabled = enabled;
				menu.changed();
			}
			return this;
		}

		@Override
		public boolean isEnabled() {
			return enabled;
		}

		@Override
		public MenuItem setChecked(boolean checked) {
			this.checked = checked;
			return this;
		}

		@Override
		public boolean isChecked() {
			return checked;
		}

		@Override
		public MenuItem setCheckable(boolean checkable) {
			this.checkable = checkable;
			return this;
		}

		@Override
		public boolean isCheckable() {
			return checkable;
		}

		@Override
		public MenuItem setTitle(CharSequence title) {
			this.title = title;
			menu.changed();
			return this;
		}

		@Override
		public MenuItem setTitle(int resId) {
			return setTitle(menu.string(resId));
		}

		@Override
		public CharSequence getTitle() {
			return title;
		}

		@Override
		public MenuItem setTitleCondensed(CharSequence titleCondensed) {
			this.titleCondensed = titleCondensed;
			return this;
		}

		@Override
		public CharSequence getTitleCondensed() {
			return titleCondensed != null ? titleCondensed : title;
		}

		@Override
		public MenuItem setActionView(View actionView) {
			this.actionView = actionView;
			return this;
		}

		@Override
		public MenuItem setActionView(int resId) {
			return this;
		}

		@Override
		public View getActionView() {
			return actionView;
		}

		@Override
		public void setShowAsAction(int action) {
			showAsAction = action;
		}

		@Override
		public MenuItem setShowAsActionFlags(int action) {
			showAsAction = action;
			return this;
		}

		@Override
		public int getItemId() {
			return id;
		}

		@Override
		public int getGroupId() {
			return groupId;
		}

		@Override
		public int getOrder() {
			return order;
		}

		@Override
		public MenuItem setOnMenuItemClickListener(OnMenuItemClickListener listener) {
			clickListener = listener;
			return this;
		}

		@Override
		public SubMenu getSubMenu() {
			return subMenu;
		}

		@Override
		public boolean hasSubMenu() {
			return subMenu != null;
		}

		@Override
		public MenuItem setOnActionExpandListener(OnActionExpandListener listener) {
			return this;
		}

		@Override
		public boolean expandActionView() {
			return false;
		}

		@Override
		public boolean isActionViewExpanded() {
			return false;
		}

		@Override
		public MenuItem setAlphabeticShortcut(char alphaChar) {
			alphabeticShortcut = alphaChar;
			return this;
		}

		@Override
		public MenuItem setNumericShortcut(char numericChar) {
			numericShortcut = numericChar;
			return this;
		}

		@Override
		public MenuItem setShortcut(char numeric, char alpha) {
			numericShortcut = numeric;
			alphabeticShortcut = alpha;
			return this;
		}

		@Override
		public MenuItem setIntent(Intent intent) {
			this.intent = intent;
			return this;
		}
	}
}
