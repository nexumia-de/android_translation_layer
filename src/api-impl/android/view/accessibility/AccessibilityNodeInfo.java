package android.view.accessibility;

import android.graphics.Rect;
import android.graphics.Region;
import android.os.Bundle;
import android.view.View;
import com.android.internal.R;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/* ATL has no accessibility services: a node only holds what the app and its views put in, so
 * apps that build nodes for their own use work (Instagram reads a view's tooltip text from one).
 * obtain() used to return null. */
public class AccessibilityNodeInfo {
	public static final int ACTION_FOCUS = 0x00000001;
	public static final int ACTION_CLEAR_FOCUS = 0x00000002;
	public static final int ACTION_SELECT = 0x00000004;
	public static final int ACTION_CLEAR_SELECTION = 0x00000008;
	public static final int ACTION_CLICK = 0x00000010;
	public static final int ACTION_LONG_CLICK = 0x00000020;
	public static final int ACTION_ACCESSIBILITY_FOCUS = 0x00000040;
	public static final int ACTION_CLEAR_ACCESSIBILITY_FOCUS = 0x00000080;
	public static final int ACTION_NEXT_AT_MOVEMENT_GRANULARITY = 0x00000100;
	public static final int ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY = 0x00000200;
	public static final int ACTION_NEXT_HTML_ELEMENT = 0x00000400;
	public static final int ACTION_PREVIOUS_HTML_ELEMENT = 0x00000800;
	public static final int ACTION_SCROLL_FORWARD = 0x00001000;
	public static final int ACTION_SCROLL_BACKWARD = 0x00002000;
	public static final int ACTION_COPY = 0x00004000;
	public static final int ACTION_PASTE = 0x00008000;
	public static final int ACTION_CUT = 0x00010000;
	public static final int ACTION_SET_SELECTION = 0x00020000;
	public static final int ACTION_EXPAND = 0x00040000;
	public static final int ACTION_COLLAPSE = 0x00080000;
	public static final int ACTION_DISMISS = 0x00100000;
	public static final int ACTION_SET_TEXT = 0x00200000;
	/* the standard actions above are bits; the others are framework resource ids */
	private static final int LAST_LEGACY_ACTION = ACTION_SET_TEXT;

	public static final int CHECKED_STATE_FALSE = 0;
	public static final int CHECKED_STATE_TRUE = 1;
	public static final int CHECKED_STATE_PARTIAL = 2;

	public static final int EXPANDED_STATE_UNDEFINED = 0;
	public static final int EXPANDED_STATE_COLLAPSED = 1;
	public static final int EXPANDED_STATE_PARTIAL = 2;
	public static final int EXPANDED_STATE_FULL = 3;

	public static final class AccessibilityAction {
		public static final AccessibilityAction ACTION_FOCUS = new AccessibilityAction(AccessibilityNodeInfo.ACTION_FOCUS, null);
		public static final AccessibilityAction ACTION_CLEAR_FOCUS = new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLEAR_FOCUS, null);
		public static final AccessibilityAction ACTION_SELECT = new AccessibilityAction(AccessibilityNodeInfo.ACTION_SELECT, null);
		public static final AccessibilityAction ACTION_CLEAR_SELECTION = new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLEAR_SELECTION, null);
		public static final AccessibilityAction ACTION_CLICK = new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null);
		public static final AccessibilityAction ACTION_LONG_CLICK = new AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, null);
		public static final AccessibilityAction ACTION_ACCESSIBILITY_FOCUS = new AccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
		public static final AccessibilityAction ACTION_CLEAR_ACCESSIBILITY_FOCUS = new AccessibilityAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS, null);
		public static final AccessibilityAction ACTION_NEXT_AT_MOVEMENT_GRANULARITY = new AccessibilityAction(AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY, null);
		public static final AccessibilityAction ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY = new AccessibilityAction(AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY, null);
		public static final AccessibilityAction ACTION_NEXT_HTML_ELEMENT = new AccessibilityAction(AccessibilityNodeInfo.ACTION_NEXT_HTML_ELEMENT, null);
		public static final AccessibilityAction ACTION_PREVIOUS_HTML_ELEMENT = new AccessibilityAction(AccessibilityNodeInfo.ACTION_PREVIOUS_HTML_ELEMENT, null);
		public static final AccessibilityAction ACTION_SCROLL_FORWARD = new AccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null);
		public static final AccessibilityAction ACTION_SCROLL_BACKWARD = new AccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
		public static final AccessibilityAction ACTION_COPY = new AccessibilityAction(AccessibilityNodeInfo.ACTION_COPY, null);
		public static final AccessibilityAction ACTION_PASTE = new AccessibilityAction(AccessibilityNodeInfo.ACTION_PASTE, null);
		public static final AccessibilityAction ACTION_CUT = new AccessibilityAction(AccessibilityNodeInfo.ACTION_CUT, null);
		public static final AccessibilityAction ACTION_SET_SELECTION = new AccessibilityAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, null);
		public static final AccessibilityAction ACTION_EXPAND = new AccessibilityAction(AccessibilityNodeInfo.ACTION_EXPAND, null);
		public static final AccessibilityAction ACTION_COLLAPSE = new AccessibilityAction(AccessibilityNodeInfo.ACTION_COLLAPSE, null);
		public static final AccessibilityAction ACTION_DISMISS = new AccessibilityAction(AccessibilityNodeInfo.ACTION_DISMISS, null);
		public static final AccessibilityAction ACTION_SET_TEXT = new AccessibilityAction(AccessibilityNodeInfo.ACTION_SET_TEXT, null);
		public static final AccessibilityAction ACTION_SHOW_ON_SCREEN = new AccessibilityAction(R.id.accessibilityActionShowOnScreen, null);
		public static final AccessibilityAction ACTION_SCROLL_TO_POSITION = new AccessibilityAction(R.id.accessibilityActionScrollToPosition, null);
		public static final AccessibilityAction ACTION_SCROLL_UP = new AccessibilityAction(R.id.accessibilityActionScrollUp, null);
		public static final AccessibilityAction ACTION_SCROLL_LEFT = new AccessibilityAction(R.id.accessibilityActionScrollLeft, null);
		public static final AccessibilityAction ACTION_SCROLL_DOWN = new AccessibilityAction(R.id.accessibilityActionScrollDown, null);
		public static final AccessibilityAction ACTION_SCROLL_RIGHT = new AccessibilityAction(R.id.accessibilityActionScrollRight, null);
		public static final AccessibilityAction ACTION_SCROLL_IN_DIRECTION = new AccessibilityAction(R.id.accessibilityActionScrollInDirection, null);
		public static final AccessibilityAction ACTION_PAGE_UP = new AccessibilityAction(R.id.accessibilityActionPageUp, null);
		public static final AccessibilityAction ACTION_PAGE_DOWN = new AccessibilityAction(R.id.accessibilityActionPageDown, null);
		public static final AccessibilityAction ACTION_PAGE_LEFT = new AccessibilityAction(R.id.accessibilityActionPageLeft, null);
		public static final AccessibilityAction ACTION_PAGE_RIGHT = new AccessibilityAction(R.id.accessibilityActionPageRight, null);
		public static final AccessibilityAction ACTION_CONTEXT_CLICK = new AccessibilityAction(R.id.accessibilityActionContextClick, null);
		public static final AccessibilityAction ACTION_SET_PROGRESS = new AccessibilityAction(R.id.accessibilityActionSetProgress, null);
		public static final AccessibilityAction ACTION_MOVE_WINDOW = new AccessibilityAction(R.id.accessibilityActionMoveWindow, null);
		public static final AccessibilityAction ACTION_SHOW_TOOLTIP = new AccessibilityAction(R.id.accessibilityActionShowTooltip, null);
		public static final AccessibilityAction ACTION_HIDE_TOOLTIP = new AccessibilityAction(R.id.accessibilityActionHideTooltip, null);
		public static final AccessibilityAction ACTION_PRESS_AND_HOLD = new AccessibilityAction(R.id.accessibilityActionPressAndHold, null);
		public static final AccessibilityAction ACTION_IME_ENTER = new AccessibilityAction(R.id.accessibilityActionImeEnter, null);
		public static final AccessibilityAction ACTION_DRAG_START = new AccessibilityAction(R.id.accessibilityActionDragStart, null);
		public static final AccessibilityAction ACTION_DRAG_DROP = new AccessibilityAction(R.id.accessibilityActionDragDrop, null);
		public static final AccessibilityAction ACTION_DRAG_CANCEL = new AccessibilityAction(R.id.accessibilityActionDragCancel, null);
		public static final AccessibilityAction ACTION_SHOW_TEXT_SUGGESTIONS = new AccessibilityAction(R.id.accessibilityActionShowTextSuggestions, null);
		/* API 36; its id is not in ATL's R, so one next to the others that no other action uses */
		public static final AccessibilityAction ACTION_SET_EXTENDED_SELECTION = new AccessibilityAction(0x01020097, null);

		private final int mActionId;
		private final CharSequence mLabel;

		public AccessibilityAction(int actionId, CharSequence label) {
			mActionId = actionId;
			mLabel = label;
		}

		public int getId() { return mActionId; }

		public CharSequence getLabel() { return mLabel; }

		@Override
		public boolean equals(Object other) {
			return other instanceof AccessibilityAction && ((AccessibilityAction)other).mActionId == mActionId;
		}

		@Override
		public int hashCode() { return mActionId; }

		@Override
		public String toString() { return "AccessibilityAction: 0x" + Integer.toHexString(mActionId) + " - " + mLabel; }
	}

	public static final class RangeInfo {
		public static final int RANGE_TYPE_INT = 0;
		public static final int RANGE_TYPE_FLOAT = 1;
		public static final int RANGE_TYPE_PERCENT = 2;
		public static final int RANGE_TYPE_INDETERMINATE = 3;

		private final int mType;
		private final float mMin;
		private final float mMax;
		private final float mCurrent;

		public RangeInfo(int type, float min, float max, float current) {
			mType = type;
			mMin = min;
			mMax = max;
			mCurrent = current;
		}

		public static RangeInfo obtain(int type, float min, float max, float current) {
			return new RangeInfo(type, min, max, current);
		}

		public int getType() { return mType; }
		public float getMin() { return mMin; }
		public float getMax() { return mMax; }
		public float getCurrent() { return mCurrent; }
		public void recycle() {}
	}

	public static final class CollectionInfo {
		public static final int SELECTION_MODE_NONE = 0;
		public static final int SELECTION_MODE_SINGLE = 1;
		public static final int SELECTION_MODE_MULTIPLE = 2;
		public static final int UNDEFINED = -1;

		private final int mRowCount;
		private final int mColumnCount;
		private final boolean mHierarchical;
		private final int mSelectionMode;

		public CollectionInfo(int rowCount, int columnCount, boolean hierarchical) {
			this(rowCount, columnCount, hierarchical, SELECTION_MODE_NONE);
		}

		public CollectionInfo(int rowCount, int columnCount, boolean hierarchical, int selectionMode) {
			mRowCount = rowCount;
			mColumnCount = columnCount;
			mHierarchical = hierarchical;
			mSelectionMode = selectionMode;
		}

		public static CollectionInfo obtain(int rowCount, int columnCount, boolean hierarchical) {
			return new CollectionInfo(rowCount, columnCount, hierarchical);
		}

		public static CollectionInfo obtain(int rowCount, int columnCount, boolean hierarchical, int selectionMode) {
			return new CollectionInfo(rowCount, columnCount, hierarchical, selectionMode);
		}

		public int getRowCount() { return mRowCount; }
		public int getColumnCount() { return mColumnCount; }
		public boolean isHierarchical() { return mHierarchical; }
		public int getSelectionMode() { return mSelectionMode; }
		public void recycle() {}
	}

	public static final class CollectionItemInfo {
		private int mRowIndex;
		private int mRowSpan;
		private int mColumnIndex;
		private int mColumnSpan;
		private boolean mHeading;
		private boolean mSelected;
		private String mRowTitle;
		private String mColumnTitle;

		public CollectionItemInfo(int rowIndex, int rowSpan, int columnIndex, int columnSpan, boolean heading) {
			this(rowIndex, rowSpan, columnIndex, columnSpan, heading, false);
		}

		public CollectionItemInfo(int rowIndex, int rowSpan, int columnIndex, int columnSpan, boolean heading, boolean selected) {
			mRowIndex = rowIndex;
			mRowSpan = rowSpan;
			mColumnIndex = columnIndex;
			mColumnSpan = columnSpan;
			mHeading = heading;
			mSelected = selected;
		}

		public static CollectionItemInfo obtain(int rowIndex, int rowSpan, int columnIndex, int columnSpan, boolean heading) {
			return new CollectionItemInfo(rowIndex, rowSpan, columnIndex, columnSpan, heading);
		}

		public static CollectionItemInfo obtain(int rowIndex, int rowSpan, int columnIndex, int columnSpan, boolean heading, boolean selected) {
			return new CollectionItemInfo(rowIndex, rowSpan, columnIndex, columnSpan, heading, selected);
		}

		public int getRowIndex() { return mRowIndex; }
		public int getRowSpan() { return mRowSpan; }
		public int getColumnIndex() { return mColumnIndex; }
		public int getColumnSpan() { return mColumnSpan; }
		public boolean isHeading() { return mHeading; }
		public boolean isSelected() { return mSelected; }
		public String getRowTitle() { return mRowTitle; }
		public String getColumnTitle() { return mColumnTitle; }
		public void recycle() {}

		public static final class Builder {
			private final CollectionItemInfo mInfo = new CollectionItemInfo(0, 0, 0, 0, false);

			public Builder setRowIndex(int rowIndex) { mInfo.mRowIndex = rowIndex; return this; }
			public Builder setRowSpan(int rowSpan) { mInfo.mRowSpan = rowSpan; return this; }
			public Builder setColumnIndex(int columnIndex) { mInfo.mColumnIndex = columnIndex; return this; }
			public Builder setColumnSpan(int columnSpan) { mInfo.mColumnSpan = columnSpan; return this; }
			public Builder setHeading(boolean heading) { mInfo.mHeading = heading; return this; }
			public Builder setSelected(boolean selected) { mInfo.mSelected = selected; return this; }
			public Builder setRowTitle(String rowTitle) { mInfo.mRowTitle = rowTitle; return this; }
			public Builder setColumnTitle(String columnTitle) { mInfo.mColumnTitle = columnTitle; return this; }

			public CollectionItemInfo build() {
				CollectionItemInfo info = new CollectionItemInfo(mInfo.mRowIndex, mInfo.mRowSpan, mInfo.mColumnIndex, mInfo.mColumnSpan, mInfo.mHeading, mInfo.mSelected);
				info.mRowTitle = mInfo.mRowTitle;
				info.mColumnTitle = mInfo.mColumnTitle;
				return info;
			}
		}
	}

	public static final class TouchDelegateInfo {
		private final ArrayList<Region> mRegions;

		public TouchDelegateInfo(Map<Region, View> targetMap) {
			mRegions = new ArrayList<>(targetMap.keySet());
		}

		public int getRegionCount() { return mRegions.size(); }

		public Region getRegionAt(int index) { return mRegions.get(index); }

		public AccessibilityNodeInfo getTargetForRegion(Region region) { return null; }
	}

	private final ArrayList<AccessibilityAction> mActions = new ArrayList<>();
	private final Rect mBoundsInParent = new Rect();
	private final Rect mBoundsInScreen = new Rect();
	private final Rect mBoundsInWindow = new Rect();
	private View mSource;
	private int mChildCount;
	private CharSequence mPackageName;
	private CharSequence mClassName;
	private CharSequence mText;
	private CharSequence mHintText;
	private CharSequence mError;
	private CharSequence mContentDescription;
	private CharSequence mStateDescription;
	private CharSequence mSupplementalDescription;
	private CharSequence mTooltipText;
	private CharSequence mPaneTitle;
	private CharSequence mContainerTitle;
	private String mViewIdResourceName;
	private String mUniqueId;
	private Bundle mExtras;
	private List<String> mAvailableExtraData = Collections.emptyList();
	private RangeInfo mRangeInfo;
	private CollectionInfo mCollectionInfo;
	private CollectionItemInfo mCollectionItemInfo;
	private int mChecked;
	private int mExpandedState;
	private int mMaxTextLength = -1;
	private int mMovementGranularities;
	private int mLiveRegion;
	private int mDrawingOrder;
	private int mInputType;
	private int mTextSelectionStart = -1;
	private int mTextSelectionEnd = -1;
	private boolean mCheckable, mFocusable, mFocused, mVisibleToUser, mAccessibilityFocused, mSelected;
	private boolean mClickable, mLongClickable, mContextClickable, mEnabled = true, mPassword, mScrollable;
	private boolean mEditable, mMultiLine, mDismissable, mContentInvalid, mHeading, mShowingHintText;
	private boolean mTextSelectable, mImportantForAccessibility = true, mScreenReaderFocusable;
	private boolean mTextEntryKey, mFieldRequired, mAccessibilityDataSensitive, mRequestInitialAccessibilityFocus;

	public AccessibilityNodeInfo() {}

	public AccessibilityNodeInfo(View source) {
		mSource = source;
	}

	public AccessibilityNodeInfo(View root, int virtualDescendantId) {
		mSource = root;
	}

	public AccessibilityNodeInfo(AccessibilityNodeInfo info) {
		mActions.addAll(info.mActions);
		mBoundsInParent.set(info.mBoundsInParent);
		mBoundsInScreen.set(info.mBoundsInScreen);
		mBoundsInWindow.set(info.mBoundsInWindow);
		mSource = info.mSource;
		mChildCount = info.mChildCount;
		mPackageName = info.mPackageName;
		mClassName = info.mClassName;
		mText = info.mText;
		mHintText = info.mHintText;
		mError = info.mError;
		mContentDescription = info.mContentDescription;
		mStateDescription = info.mStateDescription;
		mSupplementalDescription = info.mSupplementalDescription;
		mTooltipText = info.mTooltipText;
		mPaneTitle = info.mPaneTitle;
		mContainerTitle = info.mContainerTitle;
		mViewIdResourceName = info.mViewIdResourceName;
		mUniqueId = info.mUniqueId;
		mExtras = info.mExtras != null ? new Bundle(info.mExtras) : null;
		mAvailableExtraData = info.mAvailableExtraData;
		mRangeInfo = info.mRangeInfo;
		mCollectionInfo = info.mCollectionInfo;
		mCollectionItemInfo = info.mCollectionItemInfo;
		mChecked = info.mChecked;
		mExpandedState = info.mExpandedState;
		mMaxTextLength = info.mMaxTextLength;
		mMovementGranularities = info.mMovementGranularities;
		mLiveRegion = info.mLiveRegion;
		mDrawingOrder = info.mDrawingOrder;
		mInputType = info.mInputType;
		mTextSelectionStart = info.mTextSelectionStart;
		mTextSelectionEnd = info.mTextSelectionEnd;
		mCheckable = info.mCheckable;
		mFocusable = info.mFocusable;
		mFocused = info.mFocused;
		mVisibleToUser = info.mVisibleToUser;
		mAccessibilityFocused = info.mAccessibilityFocused;
		mSelected = info.mSelected;
		mClickable = info.mClickable;
		mLongClickable = info.mLongClickable;
		mContextClickable = info.mContextClickable;
		mEnabled = info.mEnabled;
		mPassword = info.mPassword;
		mScrollable = info.mScrollable;
		mEditable = info.mEditable;
		mMultiLine = info.mMultiLine;
		mDismissable = info.mDismissable;
		mContentInvalid = info.mContentInvalid;
		mHeading = info.mHeading;
		mShowingHintText = info.mShowingHintText;
		mTextSelectable = info.mTextSelectable;
		mImportantForAccessibility = info.mImportantForAccessibility;
		mScreenReaderFocusable = info.mScreenReaderFocusable;
		mTextEntryKey = info.mTextEntryKey;
		mFieldRequired = info.mFieldRequired;
		mAccessibilityDataSensitive = info.mAccessibilityDataSensitive;
		mRequestInitialAccessibilityFocus = info.mRequestInitialAccessibilityFocus;
	}

	public static AccessibilityNodeInfo obtain() { return new AccessibilityNodeInfo(); }
	public static AccessibilityNodeInfo obtain(View source) { return new AccessibilityNodeInfo(source); }
	public static AccessibilityNodeInfo obtain(View root, int virtualDescendantId) { return new AccessibilityNodeInfo(root, virtualDescendantId); }
	public static AccessibilityNodeInfo obtain(AccessibilityNodeInfo info) { return new AccessibilityNodeInfo(info); }
	public void recycle() {}

	public void setSource(View source) { mSource = source; }
	public void setSource(View root, int virtualDescendantId) { mSource = root; }
	public void setParent(View parent) {}
	public void setParent(View root, int virtualDescendantId) {}
	public AccessibilityNodeInfo getParent() { return null; }
	public void addChild(View child) { mChildCount++; }
	public void addChild(View root, int virtualDescendantId) { mChildCount++; }
	public boolean removeChild(View child) { return false; }
	public int getChildCount() { return mChildCount; }
	public AccessibilityNodeInfo getChild(int index) { return null; }
	public void setLabeledBy(View label) {}
	public void setLabeledBy(View root, int virtualDescendantId) {}
	public void addLabeledBy(View label) {}
	public void addLabeledBy(View root, int virtualDescendantId) {}
	public void setLabelFor(View labeled) {}
	public void setLabelFor(View root, int virtualDescendantId) {}
	public void setTraversalBefore(View view) {}
	public void setTraversalBefore(View root, int virtualDescendantId) {}
	public void setTraversalAfter(View view) {}
	public void setTraversalAfter(View root, int virtualDescendantId) {}
	public int getWindowId() { return -1; }
	public boolean refresh() { return mSource != null; }
	/* there is no accessibility service that would route an action to the view */
	public boolean performAction(int action) { return false; }
	public boolean performAction(int action, Bundle arguments) { return false; }
	public List<AccessibilityNodeInfo> findAccessibilityNodeInfosByText(String text) { return Collections.emptyList(); }
	public List<AccessibilityNodeInfo> findAccessibilityNodeInfosByViewId(String viewId) { return Collections.emptyList(); }

	public void addAction(int action) {
		for (int bit = 1; bit != 0 && bit <= LAST_LEGACY_ACTION; bit <<= 1) {
			if ((action & bit) != 0)
				addAction(new AccessibilityAction(bit, null));
		}
	}

	public void addAction(AccessibilityAction action) {
		mActions.remove(action);
		mActions.add(action);
	}

	public void removeAction(int action) {
		for (Iterator<AccessibilityAction> it = mActions.iterator(); it.hasNext();) {
			int id = it.next().getId();
			if (id <= LAST_LEGACY_ACTION && (action & id) != 0)
				it.remove();
		}
	}

	public boolean removeAction(AccessibilityAction action) { return mActions.remove(action); }

	public List<AccessibilityAction> getActionList() { return Collections.unmodifiableList(mActions); }

	public int getActions() {
		int actions = 0;
		for (AccessibilityAction action : mActions) {
			if (action.getId() <= LAST_LEGACY_ACTION)
				actions |= action.getId();
		}
		return actions;
	}

	public void getBoundsInParent(Rect outBounds) { outBounds.set(mBoundsInParent); }
	public void setBoundsInParent(Rect bounds) { mBoundsInParent.set(bounds); }
	public void getBoundsInScreen(Rect outBounds) { outBounds.set(mBoundsInScreen); }
	public void setBoundsInScreen(Rect bounds) { mBoundsInScreen.set(bounds); }
	public void getBoundsInWindow(Rect outBounds) { outBounds.set(mBoundsInWindow); }
	public void setBoundsInWindow(Rect bounds) { mBoundsInWindow.set(bounds); }

	public CharSequence getPackageName() { return mPackageName; }
	public void setPackageName(CharSequence packageName) { mPackageName = packageName; }
	public CharSequence getClassName() { return mClassName; }
	public void setClassName(CharSequence className) { mClassName = className; }
	public CharSequence getText() { return mText; }
	public void setText(CharSequence text) { mText = text; }
	public CharSequence getHintText() { return mHintText; }
	public void setHintText(CharSequence hintText) { mHintText = hintText; }
	public CharSequence getError() { return mError; }
	public void setError(CharSequence error) { mError = error; }
	public CharSequence getContentDescription() { return mContentDescription; }
	public void setContentDescription(CharSequence contentDescription) { mContentDescription = contentDescription; }
	public CharSequence getStateDescription() { return mStateDescription; }
	public void setStateDescription(CharSequence stateDescription) { mStateDescription = stateDescription; }
	public CharSequence getSupplementalDescription() { return mSupplementalDescription; }
	public void setSupplementalDescription(CharSequence supplementalDescription) { mSupplementalDescription = supplementalDescription; }
	public CharSequence getTooltipText() { return mTooltipText; }
	public void setTooltipText(CharSequence tooltipText) { mTooltipText = tooltipText; }
	public CharSequence getPaneTitle() { return mPaneTitle; }
	public void setPaneTitle(CharSequence paneTitle) { mPaneTitle = paneTitle; }
	public CharSequence getContainerTitle() { return mContainerTitle; }
	public void setContainerTitle(CharSequence containerTitle) { mContainerTitle = containerTitle; }
	public String getViewIdResourceName() { return mViewIdResourceName; }
	public void setViewIdResourceName(String viewIdResName) { mViewIdResourceName = viewIdResName; }
	public String getUniqueId() { return mUniqueId; }
	public void setUniqueId(String uniqueId) { mUniqueId = uniqueId; }

	public Bundle getExtras() {
		if (mExtras == null)
			mExtras = new Bundle();
		return mExtras;
	}

	public List<String> getAvailableExtraData() { return mAvailableExtraData; }
	public void setAvailableExtraData(List<String> extraDataKeys) { mAvailableExtraData = extraDataKeys != null ? new ArrayList<>(extraDataKeys) : Collections.<String>emptyList(); }

	public RangeInfo getRangeInfo() { return mRangeInfo; }
	public void setRangeInfo(RangeInfo rangeInfo) { mRangeInfo = rangeInfo; }
	public CollectionInfo getCollectionInfo() { return mCollectionInfo; }
	public void setCollectionInfo(CollectionInfo collectionInfo) { mCollectionInfo = collectionInfo; }
	public CollectionItemInfo getCollectionItemInfo() { return mCollectionItemInfo; }
	public void setCollectionItemInfo(CollectionItemInfo collectionItemInfo) { mCollectionItemInfo = collectionItemInfo; }
	public TouchDelegateInfo getTouchDelegateInfo() { return null; }
	public void setTouchDelegateInfo(TouchDelegateInfo delegatedInfo) {}

	public int getChecked() { return mChecked; }
	public void setChecked(int checked) { mChecked = checked; }
	public boolean isChecked() { return mChecked == CHECKED_STATE_TRUE; }
	public void setChecked(boolean checked) { mChecked = checked ? CHECKED_STATE_TRUE : CHECKED_STATE_FALSE; }
	public int getExpandedState() { return mExpandedState; }
	public void setExpandedState(int state) { mExpandedState = state; }
	public int getMaxTextLength() { return mMaxTextLength; }
	public void setMaxTextLength(int max) { mMaxTextLength = max; }
	public int getMovementGranularities() { return mMovementGranularities; }
	public void setMovementGranularities(int granularities) { mMovementGranularities = granularities; }
	public int getLiveRegion() { return mLiveRegion; }
	public void setLiveRegion(int mode) { mLiveRegion = mode; }
	public int getDrawingOrder() { return mDrawingOrder; }
	public void setDrawingOrder(int drawingOrderInParent) { mDrawingOrder = drawingOrderInParent; }
	public int getInputType() { return mInputType; }
	public void setInputType(int inputType) { mInputType = inputType; }
	public int getTextSelectionStart() { return mTextSelectionStart; }
	public int getTextSelectionEnd() { return mTextSelectionEnd; }

	public void setTextSelection(int start, int end) {
		mTextSelectionStart = start;
		mTextSelectionEnd = end;
	}

	public void setMinDurationBetweenContentChanges(Duration duration) {}
	public Duration getMinDurationBetweenContentChanges() { return Duration.ZERO; }

	public boolean isCheckable() { return mCheckable; }
	public void setCheckable(boolean checkable) { mCheckable = checkable; }
	public boolean isFocusable() { return mFocusable; }
	public void setFocusable(boolean focusable) { mFocusable = focusable; }
	public boolean isFocused() { return mFocused; }
	public void setFocused(boolean focused) { mFocused = focused; }
	public boolean isVisibleToUser() { return mVisibleToUser; }
	public void setVisibleToUser(boolean visibleToUser) { mVisibleToUser = visibleToUser; }
	public boolean isAccessibilityFocused() { return mAccessibilityFocused; }
	public void setAccessibilityFocused(boolean focused) { mAccessibilityFocused = focused; }
	public boolean isSelected() { return mSelected; }
	public void setSelected(boolean selected) { mSelected = selected; }
	public boolean isClickable() { return mClickable; }
	public void setClickable(boolean clickable) { mClickable = clickable; }
	public boolean isLongClickable() { return mLongClickable; }
	public void setLongClickable(boolean longClickable) { mLongClickable = longClickable; }
	public boolean isContextClickable() { return mContextClickable; }
	public void setContextClickable(boolean contextClickable) { mContextClickable = contextClickable; }
	public boolean isEnabled() { return mEnabled; }
	public void setEnabled(boolean enabled) { mEnabled = enabled; }
	public boolean isPassword() { return mPassword; }
	public void setPassword(boolean password) { mPassword = password; }
	public boolean isScrollable() { return mScrollable; }
	public void setScrollable(boolean scrollable) { mScrollable = scrollable; }
	public boolean isEditable() { return mEditable; }
	public void setEditable(boolean editable) { mEditable = editable; }
	public boolean isMultiLine() { return mMultiLine; }
	public void setMultiLine(boolean multiLine) { mMultiLine = multiLine; }
	public boolean isDismissable() { return mDismissable; }
	public void setDismissable(boolean dismissable) { mDismissable = dismissable; }
	public boolean isContentInvalid() { return mContentInvalid; }
	public void setContentInvalid(boolean contentInvalid) { mContentInvalid = contentInvalid; }
	public boolean isHeading() { return mHeading; }
	public void setHeading(boolean isHeading) { mHeading = isHeading; }
	public boolean isShowingHintText() { return mShowingHintText; }
	public void setShowingHintText(boolean showingHintText) { mShowingHintText = showingHintText; }
	public boolean isTextSelectable() { return mTextSelectable; }
	public void setTextSelectable(boolean selectableText) { mTextSelectable = selectableText; }
	public boolean isImportantForAccessibility() { return mImportantForAccessibility; }
	public void setImportantForAccessibility(boolean important) { mImportantForAccessibility = important; }
	public boolean isScreenReaderFocusable() { return mScreenReaderFocusable; }
	public void setScreenReaderFocusable(boolean screenReaderFocusable) { mScreenReaderFocusable = screenReaderFocusable; }
	public boolean isTextEntryKey() { return mTextEntryKey; }
	public void setTextEntryKey(boolean isTextEntryKey) { mTextEntryKey = isTextEntryKey; }
	public boolean isFieldRequired() { return mFieldRequired; }
	public void setFieldRequired(boolean required) { mFieldRequired = required; }
	public boolean isAccessibilityDataSensitive() { return mAccessibilityDataSensitive; }
	public void setAccessibilityDataSensitive(boolean accessibilityDataSensitive) { mAccessibilityDataSensitive = accessibilityDataSensitive; }
	public boolean hasRequestInitialAccessibilityFocus() { return mRequestInitialAccessibilityFocus; }
	public void setRequestInitialAccessibilityFocus(boolean requestInitialAccessibilityFocus) { mRequestInitialAccessibilityFocus = requestInitialAccessibilityFocus; }

	@Override
	public String toString() {
		return "AccessibilityNodeInfo{className: " + mClassName + ", text: " + mText + ", contentDescription: " + mContentDescription + "}";
	}
}
