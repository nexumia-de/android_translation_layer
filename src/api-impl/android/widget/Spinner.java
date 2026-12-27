package android.widget;

import android.R;
import android.atl.annotation.Export;
import android.content.Context;
import android.content.res.TypedArray;
import android.database.DataSetObserver;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;

public class Spinner extends AbsSpinner {
	private Observer observer;
	private Drawable popupBackground;

	public Spinner(Context context) {
		this(context, null, R.attr.spinnerStyle);
		haveCustomMeasure = false;
	}

	public Spinner(Context context, AttributeSet attributeSet) {
		this(context, attributeSet, R.attr.spinnerStyle);
		haveCustomMeasure = false;
	}

	public Spinner(Context context, AttributeSet attributeSet, int defStyle) {
		super(context, attributeSet, defStyle);
		haveCustomMeasure = false;

		TypedArray a = context.obtainStyledAttributes(attributeSet, R.styleable.Spinner, defStyle, 0);
		popupBackground = a.getDrawable(R.styleable.Spinner_popupBackground);
		a.recycle();
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);
	protected native void native_setAdapter(long widget, SpinnerAdapter adapter);
	@Override
	protected native void native_setBackgroundDrawable(long widget, long paintable);
	@Override
	protected native void native_setBackgroundColor(long widget, int color);

	@Override
	public boolean onTouchEvent(MotionEvent event) {
		return native_gtkEventPropagation();
	}

	private native void native_setSelected(long widget, int position);

	/* The GtkDropDown shows the selection, AdapterView's fields hold it for the app.
	 * Android tells the listener after its next layout pass: here on the next loop
	 * iteration, so a listener set right after the adapter gets the first selection too. */
	private boolean updatingGtk;
	private final Runnable selectionCheck = new Runnable() {
		@Override
		public void run() {
			checkSelectionChanged();
		}
	};

	private void postSelectionCheck() {
		removeCallbacks(selectionCheck);
		post(selectionCheck);
	}

	private void updateGtk(SpinnerAdapter adapter) {
		updatingGtk = true;
		native_setAdapter(widget, adapter);
		native_setSelected(widget, getSelectedItemPosition());
		updatingGtk = false;
	}

	public void setAdapter(SpinnerAdapter adapter) {
		if (observer == null)
			observer = new Observer();
		SpinnerAdapter oldAdapter = getAdapter();
		if (oldAdapter != null)
			oldAdapter.unregisterDataSetObserver(observer);
		super.setAdapter(adapter);
		if (adapter != null)
			adapter.registerDataSetObserver(observer);
		updateGtk(adapter);
		postSelectionCheck();
	}

	public SpinnerAdapter getAdapter() {
		return (SpinnerAdapter)super.getAdapter();
	}

	@Override
	public void setSelection(int position) {
		if (position < 0 || position >= getCount())
			return;
		setSelectedPositionInt(position);
		setNextSelectedPositionInt(position);
		updatingGtk = true;
		native_setSelected(widget, position);
		updatingGtk = false;
		postSelectionCheck();
	}

	@Override
	public void setSelection(int position, boolean animate) {
		setSelection(position);
	}

	/* the user chose an item in the popup */
	@Export
	final void onGtkSelected(int position) {
		if (updatingGtk || position == getSelectedItemPosition())
			return;
		setSelectedPositionInt(position);
		setNextSelectedPositionInt(position);
		removeCallbacks(selectionCheck);
		checkSelectionChanged();
	}

	private class Observer extends DataSetObserver {

		@Override
		public void onChanged() {
			int count = getAdapter().getCount();
			int position = getSelectedItemPosition();
			if (position >= count || (position < 0 && count > 0)) {
				position = count > 0 ? Math.min(Math.max(position, 0), count - 1) : INVALID_POSITION;
				setSelectedPositionInt(position);
				setNextSelectedPositionInt(position);
			}
			updateGtk(getAdapter());
			postSelectionCheck();
		}
		@Override
		public void onInvalidated() {
			onChanged();
		}
	}

	@Override
	void layout(int delta, boolean animate) {}

	public int getDropDownWidth() { return 100; }

	public void setDropDownHorizontalOffset(int offset){};
}
