package android.app;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

public class Fragment {

	Activity activity;
	String tag;
	View view;
	int containerViewId;

	/* how far the fragment's lifecycle went; it follows its activity's (Activity.fragmentState) */
	static final int STATE_NONE = 0;
	static final int STATE_CREATED = 1;          // onAttach, onCreate, onCreateView, onViewCreated
	static final int STATE_ACTIVITY_CREATED = 2; // onActivityCreated
	static final int STATE_STARTED = 3;
	static final int STATE_RESUMED = 4;
	int atlState = STATE_NONE;

	/* up or down to the given state, one callback per step, as Android's FragmentManager */
	void atlMoveToState(int target) {
		while (atlState < target) {
			switch (atlState) {
				case STATE_NONE:
					onCreate(null);
					break;
				case STATE_CREATED:
					onActivityCreated(null);
					break;
				case STATE_ACTIVITY_CREATED:
					onStart();
					break;
				case STATE_STARTED:
					onResume();
					break;
			}
			atlState++;
		}
		while (atlState > target && atlState > STATE_ACTIVITY_CREATED) {
			if (atlState == STATE_RESUMED)
				onPause();
			else
				onStop();
			atlState--;
		}
	}

	public static Fragment instantiate(Context context, String fname, Bundle args) {
		try {
			Class<? extends Fragment> clazz = context.get_atl_loaded_app().loadClass(fname).asSubclass(Fragment.class);
			Fragment f = clazz.getDeclaredConstructor().newInstance();
			return f;
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException("Unable to instantiate fragment " + fname + ": make sure class name exists, is public, and has an empty constructor", e);
		}
	}

	public void onAttach(Activity activity) {
		this.activity = activity;
	}

	public void onDetach() {
		activity = null;
	}

	public void onCreate(Bundle savedInstanceState) {
	}

	public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
		return null;
	}

	public void onViewCreated(View view, Bundle savedInstanceState) {
	}

	public void onActivityCreated(Bundle savedInstanceState) {
	}

	public void onStart() {
	}

	public void onResume() {
	}

	public void onPause() {
	}

	public void onStop() {
	}

	public void onDestroyView() {
	}

	public void onDestroy() {
	}

	public Activity getActivity() {
		return activity;
	}

	public final String getTag() {
		return tag;
	}
}
