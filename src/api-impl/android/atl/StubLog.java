package android.atl;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Log of the framework stubs an app reaches, turned on with ATL_STUB_LOG.
 *
 * tools/stub_log_gen adds a call to hit() to every method of api-impl that
 * is empty or only returns a default value. With the variable set, the first
 * call of each stub prints "ATL-STUB Class.method [thread]" and six stack
 * frames to stderr. Every ten seconds and at exit, each stub called since
 * the last time is listed with its number of calls so far as
 * "ATL-STUB-COUNT". Without the variable hit() returns at once.
 */
public final class StubLog {
	private static final boolean ENABLED = System.getenv("ATL_STUB_LOG") != null;
	private static final long COUNT_INTERVAL_MS = 10000;
	private static final ConcurrentHashMap<String, AtomicInteger> hits = new ConcurrentHashMap<>();
	private static final HashMap<String, Integer> printed = new HashMap<>();

	static {
		if (ENABLED) {
			Thread counts = new Thread("StubLog") {
				@Override
				public void run() {
					try {
						while (true) {
							Thread.sleep(COUNT_INTERVAL_MS);
							dumpCounts();
						}
					} catch (InterruptedException e) {
					}
				}
			};
			counts.setDaemon(true);
			counts.start();
			Runtime.getRuntime().addShutdownHook(new Thread("StubLog-exit") {
				@Override
				public void run() {
					dumpCounts();
				}
			});
		}
	}

	private StubLog() {
	}

	public static void hit(String name) {
		if (ENABLED)
			record(name);
	}

	private static void record(String name) {
		AtomicInteger count = hits.get(name);
		if (count == null)
			count = hits.putIfAbsent(name, new AtomicInteger(1));
		if (count != null) {
			count.incrementAndGet();
			return;
		}
		StackTraceElement[] stack = new Throwable().getStackTrace();
		StringBuilder sb = new StringBuilder("ATL-STUB ").append(name).append(" [").append(Thread.currentThread().getName()).append("]");
		// frames 0 and 1 are record() and hit()
		for (int i = 2; i < stack.length && i < 8; i++)
			sb.append("\n    at ").append(stack[i]);
		System.err.println(sb);
	}

	/** Prints the number of calls of every stub called since the last time, most called first. */
	public static synchronized void dumpCounts() {
		ArrayList<Map.Entry<String, Integer>> changed = new ArrayList<>();
		for (Map.Entry<String, AtomicInteger> e : hits.entrySet()) {
			Integer count = e.getValue().get();
			if (!count.equals(printed.put(e.getKey(), count)))
				changed.add(new AbstractMap.SimpleEntry<>(e.getKey(), count));
		}
		if (changed.isEmpty())
			return;
		Collections.sort(changed, new Comparator<Map.Entry<String, Integer>>() {
			@Override
			public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
				int d = b.getValue().compareTo(a.getValue());
				return d != 0 ? d : a.getKey().compareTo(b.getKey());
			}
		});
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<String, Integer> e : changed)
			sb.append("ATL-STUB-COUNT ").append(e.getValue()).append('\t').append(e.getKey()).append('\n');
		System.err.print(sb);
		System.err.flush();
	}
}
