package android.view.autofill;

/* identifies a view (or a virtual child) for autofill; ATL only hands them out and compares them */
public class AutofillId {
	private static int nextId = 1;

	private final int id;
	private final long virtualId;

	static synchronized AutofillId next() {
		return new AutofillId(nextId++, -1);
	}

	public AutofillId() {
		this(0, -1);
	}

	public AutofillId(int id) {
		this(id, -1);
	}

	AutofillId(int id, long virtualId) {
		this.id = id;
		this.virtualId = virtualId;
	}

	public static AutofillId create(android.view.View host, int virtualId) {
		AutofillId parent = host.getAutofillId();
		return new AutofillId(parent != null ? parent.id : 0, virtualId);
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof AutofillId && ((AutofillId)o).id == id && ((AutofillId)o).virtualId == virtualId;
	}

	@Override
	public int hashCode() {
		return 31 * id + (int)virtualId;
	}

	@Override
	public String toString() {
		return virtualId >= 0 ? id + ":" + virtualId : String.valueOf(id);
	}
}
