import android.atl.AppDefaults;
import java.io.StringReader;
import java.util.Map;

/* Run by run.sh with test.dir (holding the real app-defaults.txt) and test.package set. */
public class AppDefaultsTest {
	static void check(boolean ok, String what) {
		if (!ok)
			throw new AssertionError(what);
	}

	static void rejects(String text) throws Exception {
		try {
			AppDefaults.parse(new StringReader(text), "a.b");
		} catch (IllegalArgumentException expected) {
			return;
		}
		throw new AssertionError("accepted: " + text);
	}

	public static void main(String[] args) throws Exception {
		String text = "# comment\n\na.b: ATL_GMS_STUB=1 # why\n  c.d :ATL_GMS_STUB=0\n";
		Map<String, String> ab = AppDefaults.parse(new StringReader(text), "a.b");
		check(ab.size() == 1 && "1".equals(ab.get("ATL_GMS_STUB")), "a.b");
		check("0".equals(AppDefaults.parse(new StringReader(text), "c.d").get("ATL_GMS_STUB")), "c.d");
		check(AppDefaults.parse(new StringReader(text), "a").isEmpty(), "prefix of a package name");
		check("5".equals(AppDefaults.parse(new StringReader("a.b: ATL_TEXTURE_VIEW_MAX_PIXELS=5\n"), "a.b").get("ATL_TEXTURE_VIEW_MAX_PIXELS")), "pixels");
		rejects("no colon\n");
		rejects("a.b: ATL_GMS_STUB\n");
		rejects("a.b: ATL_GOOGLE_SERVICES=1\n");
		rejects("x.y: ATL_UNKNOWN=1\n");

		// the real file: it parses, and the environment wins over it
		String fromFile = AppDefaults.get("ATL_GMS_STUB");
		String expected = System.getenv("ATL_GMS_STUB") != null ? System.getenv("ATL_GMS_STUB") : args[0].equals("-") ? null : args[0];
		check(expected == null ? fromFile == null : expected.equals(fromFile), "ATL_GMS_STUB is " + fromFile + ", expected " + expected);
		System.out.println("ok");
	}
}
