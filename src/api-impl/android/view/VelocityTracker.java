package android.view;

import android.util.SparseArray;

/* Velocity of each pointer, estimated like AOSP's default strategy (LSQ2): a least squares
 * fit of a second degree polynomial to the positions of the last 100 ms, whose slope at
 * the newest position is the velocity. Older positions are dropped when the pointer rested
 * for 40 ms. The former estimate (distance since ACTION_DOWN divided by the time) was far
 * below the finger's speed at the end of a swipe that started slowly, so flings were short. */
public class VelocityTracker {

	private static final long HORIZON_MS = 100;
	private static final long ASSUME_POINTER_STOPPED_MS = 40;
	private static final int HISTORY_SIZE = 20;

	private static class Pointer {
		final float[] x = new float[HISTORY_SIZE];
		final float[] y = new float[HISTORY_SIZE];
		final long[] time = new long[HISTORY_SIZE];
		int count; // samples, the newest at index (start + count - 1) % HISTORY_SIZE
		int start;
		float velocityX;
		float velocityY;

		void add(float sampleX, float sampleY, long sampleTime) {
			if (count > 0) {
				int last = (start + count - 1) % HISTORY_SIZE;
				/* events out of order (GTK's synthetic pointer motions carry no time) */
				if (sampleTime < time[last])
					return;
				if (sampleTime - time[last] > ASSUME_POINTER_STOPPED_MS)
					count = 0;
			}
			if (count == HISTORY_SIZE) {
				start = (start + 1) % HISTORY_SIZE;
				count--;
			}
			int index = (start + count) % HISTORY_SIZE;
			x[index] = sampleX;
			y[index] = sampleY;
			time[index] = sampleTime;
			count++;
		}

		long newestTime() {
			return time[(start + count - 1) % HISTORY_SIZE];
		}
	}

	private final SparseArray<Pointer> pointers = new SparseArray<>();
	private int activePointerId = -1;
	private boolean computed;

	public static VelocityTracker obtain() {
		return new VelocityTracker();
	}

	public void addMovement(MotionEvent event) {
		int action = event.getActionMasked();
		if (action == MotionEvent.ACTION_DOWN)
			clear();
		if (action == MotionEvent.ACTION_POINTER_DOWN)
			pointers.remove(event.getPointerId(event.getActionIndex()));
		if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
			/* as in AOSP: the lift reports the last position again; a pointer that rested
			 * before it was lifted has no velocity */
			int index = action == MotionEvent.ACTION_UP ? 0 : event.getActionIndex();
			Pointer pointer = pointers.get(event.getPointerId(index));
			if (pointer != null && pointer.count > 0 && event.getEventTime() - pointer.newestTime() > ASSUME_POINTER_STOPPED_MS)
				pointer.count = 0;
			computed = false;
			return;
		}
		if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_POINTER_DOWN && action != MotionEvent.ACTION_MOVE)
			return;
		for (int i = 0; i < event.getPointerCount(); i++) {
			int id = event.getPointerId(i);
			Pointer pointer = pointers.get(id);
			if (pointer == null) {
				pointer = new Pointer();
				pointers.put(id, pointer);
			}
			for (int h = 0; h < event.getHistorySize(); h++)
				pointer.add(event.getHistoricalX(i, h), event.getHistoricalY(i, h), event.getHistoricalEventTime(h));
			pointer.add(event.getX(i), event.getY(i), event.getEventTime());
		}
		if (activePointerId < 0 || pointers.get(activePointerId) == null)
			activePointerId = event.getPointerId(0);
		computed = false;
	}

	public void recycle() {}

	public void clear() {
		pointers.clear();
		activePointerId = -1;
		computed = false;
	}

	public void computeCurrentVelocity(int units) {
		computeCurrentVelocity(units, Float.MAX_VALUE);
	}

	public void computeCurrentVelocity(int units, float maxVelocity) {
		for (int i = 0; i < pointers.size(); i++) {
			Pointer pointer = pointers.valueAt(i);
			pointer.velocityX = clamp(estimate(pointer, pointer.x) * units, maxVelocity);
			pointer.velocityY = clamp(estimate(pointer, pointer.y) * units, maxVelocity);
		}
		computed = true;
	}

	private static float clamp(float velocity, float max) {
		return Math.max(-max, Math.min(max, velocity));
	}

	/* velocity in pixels per millisecond at the newest sample */
	private static float estimate(Pointer pointer, float[] position) {
		if (pointer.count < 2)
			return 0;
		long newest = pointer.newestTime();
		/* least squares over the samples of the horizon, time relative to the newest (t <= 0) */
		double s0 = 0, s1 = 0, s2 = 0, s3 = 0, s4 = 0, sp = 0, stp = 0, st2p = 0;
		int n = 0;
		for (int k = pointer.count - 1; k >= 0; k--) {
			int index = (pointer.start + k) % HISTORY_SIZE;
			double t = pointer.time[index] - newest;
			if (-t > HORIZON_MS)
				break;
			double p = position[index];
			s0 += 1;
			s1 += t;
			s2 += t * t;
			s3 += t * t * t;
			s4 += t * t * t * t;
			sp += p;
			stp += t * p;
			st2p += t * t * p;
			n++;
		}
		if (n < 2)
			return 0;
		if (n >= 3) {
			/* p = a + b t + c t^2 (normal equations, Cramer's rule); the velocity at t = 0 is b */
			double det = s0 * (s2 * s4 - s3 * s3) - s1 * (s1 * s4 - s2 * s3) + s2 * (s1 * s3 - s2 * s2);
			if (Math.abs(det) > 1e-6) {
				double detB = s0 * (stp * s4 - s3 * st2p) - sp * (s1 * s4 - s2 * s3) + s2 * (s1 * st2p - s2 * stp);
				return (float)(detB / det);
			}
		}
		/* a straight line */
		double det = s0 * s2 - s1 * s1;
		if (Math.abs(det) < 1e-6)
			return 0;
		return (float)((s0 * stp - s1 * sp) / det);
	}

	/* AOSP returns what the last computeCurrentVelocity gave; ATL's former tracker computed on
	 * each call, which some apps may rely on */
	private Pointer pointerFor(int id) {
		if (!computed)
			computeCurrentVelocity(1000);
		return pointers.get(id < 0 ? activePointerId : id);
	}

	public float getXVelocity() {
		return getXVelocity(-1);
	}

	public float getXVelocity(int id) {
		Pointer pointer = pointerFor(id);
		return pointer != null ? pointer.velocityX : 0;
	}

	public float getYVelocity() {
		return getYVelocity(-1);
	}

	public float getYVelocity(int id) {
		Pointer pointer = pointerFor(id);
		return pointer != null ? pointer.velocityY : 0;
	}
}
