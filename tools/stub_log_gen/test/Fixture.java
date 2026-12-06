import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/* One method per case of StubLogInstrumenter; main() calls them all. */
public class Fixture {
	int field = 3;

	// stubs
	public void empty() {}
	public Object returnsNull() { return null; }
	public boolean returnsFalse() { return false; }
	public int returnsMinusOne() { return -1; }
	public long returnsMinusOneLong() { return -1L; }
	public double returnsZeroDouble() { return 0.0; }
	public String returnsEmptyString() { return ""; }
	public String[] returnsEmptyArray() { return new String[0]; }
	public List<String> returnsEmptyList() { return Collections.emptyList(); }
	public List<String> returnsNewList() { return new ArrayList<>(); }
	public static void staticEmpty() {}

	// not stubs
	public Fixture() {}
	public void onAttached() {}
	public boolean onTouch() { return false; }
	public int returnsField() { return field; }
	public Fixture returnsThis() { return this; }
	public int returnsOne() { return 1; }
	public String returnsText() { return "text"; }
	public void doesWork() { field++; }

	static class Inner {
		void empty() {}
	}

	public static void main(String[] args) {
		Fixture f = new Fixture();
		for (int i = 0; i < 3; i++)
			f.empty();
		f.returnsNull();
		f.returnsFalse();
		f.returnsMinusOne();
		f.returnsMinusOneLong();
		f.returnsZeroDouble();
		f.returnsEmptyString();
		f.returnsEmptyArray();
		f.returnsEmptyList();
		f.returnsNewList();
		staticEmpty();
		f.onAttached();
		f.onTouch();
		f.returnsField();
		f.returnsThis();
		f.returnsOne();
		f.returnsText();
		f.doesWork();
		new Inner().empty();
	}
}
