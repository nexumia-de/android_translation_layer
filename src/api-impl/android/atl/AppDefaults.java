package android.atl;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Settings single apps need, from app-defaults.txt next to api-impl.jar
 * (res/app-defaults.txt, docs/app-defaults.md): lines of
 * "package: NAME=value ...", with # comments. They apply when the variable
 * is not set in the environment.
 */
public final class AppDefaults {
	public static final String FILE_NAME = "app-defaults.txt";
	/** The variables the file may set. None that sends data to someone. */
	public static final Set<String> ALLOWED = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(new String[] {
	    "ATL_GMS_STUB",
	    "ATL_TEXTURE_VIEW_MAX_PIXELS",
	})));

	private static Map<String, String> primary;

	private AppDefaults() {}

	/** The settings of one package; throws IllegalArgumentException for a line that is not understood. */
	public static Map<String, String> parse(Reader reader, String packageName) throws IOException {
		Map<String, String> settings = new HashMap<>();
		BufferedReader lines = new BufferedReader(reader);
		int number = 0;
		for (String line; (line = lines.readLine()) != null;) {
			number++;
			int hash = line.indexOf('#');
			if (hash >= 0)
				line = line.substring(0, hash);
			line = line.trim();
			if (line.isEmpty())
				continue;
			int colon = line.indexOf(':');
			if (colon <= 0)
				throw new IllegalArgumentException("line " + number + ": no package name");
			boolean wanted = line.substring(0, colon).trim().equals(packageName);
			for (String pair : line.substring(colon + 1).trim().split("\\s+")) {
				int equals = pair.indexOf('=');
				if (equals <= 0)
					throw new IllegalArgumentException("line " + number + ": not NAME=value: " + pair);
				String name = pair.substring(0, equals);
				if (!ALLOWED.contains(name))
					throw new IllegalArgumentException("line " + number + ": " + name + " may not be set here");
				if (wanted)
					settings.put(name, pair.substring(equals + 1));
			}
		}
		return settings;
	}

	/** The variable from the environment, else the primary app's setting from the file, else null. */
	public static String get(String name) {
		String env = System.getenv(name);
		if (env != null && !env.isEmpty())
			return env;
		String packageName = ATLLoadedApp.primaryPackageName();
		if (packageName == null)
			return null;
		synchronized (AppDefaults.class) {
			if (primary == null) {
				File file = new File(ATLPaths.api_impl_jar.getParentFile(), FILE_NAME);
				try (FileReader reader = new FileReader(file)) {
					primary = parse(reader, packageName);
				} catch (IOException | IllegalArgumentException e) {
					System.err.println("ATL: " + file + ": " + e + "; apps run without their default settings");
					primary = new HashMap<>();
				}
			}
			return primary.get(name);
		}
	}
}
