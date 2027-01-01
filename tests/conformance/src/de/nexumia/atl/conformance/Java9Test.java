package de.nexumia.atl.conformance;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.InvocationTargetException;
import java.util.AbstractList;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.RandomAccess;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import junit.framework.TestCase;

/**
 * Java 9's additions to java.util that Android has since 11 (API 30). Apps with minSdk 30 and
 * libraries made for any JVM link to them; the ING banking app ended at start without
 * Objects.checkIndex().
 *
 * The tests call them through reflection. d8 replaces direct calls in an APK with a lower minSdk,
 * like this one, with its own copies of the methods, so the run on Android would not test Android's.
 */
public class Java9Test extends TestCase {
	/* parameters of the called methods */
	private static final Class<?>[] INT = {int.class};
	private static final Class<?>[] ARRAY = {Object[].class};
	private static final Class<?>[] COLLECTION = {Collection.class};
	private static final Class<?>[] ENTRIES = {Map.Entry[].class};

	private static Class<?>[] objects(int count) {
		return Collections.nCopies(count, Object.class).toArray(new Class<?>[0]);
	}

	private static Class<?>[] ints(int count) {
		return Collections.nCopies(count, int.class).toArray(new Class<?>[0]);
	}

	public void testIndexChecks() throws Exception {
		assertEquals(0, check("checkIndex", 0, 1));
		assertEquals(4, check("checkIndex", 4, 5));
		assertOutOfBounds("checkIndex", -1, 5);
		assertOutOfBounds("checkIndex", 5, 5);
		assertOutOfBounds("checkIndex", 0, 0);
		assertOutOfBounds("checkIndex", 0, -1);

		assertEquals(2, check("checkFromToIndex", 2, 5, 5));
		assertEquals(5, check("checkFromToIndex", 5, 5, 5));
		assertOutOfBounds("checkFromToIndex", -1, 2, 5);
		assertOutOfBounds("checkFromToIndex", 3, 2, 5);
		assertOutOfBounds("checkFromToIndex", 0, 6, 5);
		assertOutOfBounds("checkFromToIndex", 0, 0, -1);

		assertEquals(2, check("checkFromIndexSize", 2, 3, 5));
		assertEquals(5, check("checkFromIndexSize", 5, 0, 5));
		assertOutOfBounds("checkFromIndexSize", -1, 2, 5);
		assertOutOfBounds("checkFromIndexSize", 0, -1, 5);
		assertOutOfBounds("checkFromIndexSize", 3, 3, 5);
		// the sum does not fit into an int
		assertOutOfBounds("checkFromIndexSize", 3, Integer.MAX_VALUE, 5);
	}

	public void testRequireNonNullElse() throws Exception {
		Class<?>[] parameters = {Object.class, Object.class};
		assertEquals("a", call(Objects.class, null, "requireNonNullElse", parameters, "a", "b"));
		assertEquals("b", call(Objects.class, null, "requireNonNullElse", parameters, null, "b"));
		assertThrows(NullPointerException.class, Objects.class, null, "requireNonNullElse", parameters,
		             null, null);

		Supplier<Object> supplier = new Supplier<Object>() {
			@Override
			public Object get() {
				return "b";
			}
		};
		parameters = new Class<?>[] {Object.class, Supplier.class};
		assertEquals("a", call(Objects.class, null, "requireNonNullElseGet", parameters, "a", null));
		assertEquals("b", call(Objects.class, null, "requireNonNullElseGet", parameters, null, supplier));
		assertThrows(NullPointerException.class, Objects.class, null, "requireNonNullElseGet", parameters,
		             null, null);
	}

	public void testListOf() throws Exception {
		for (int size = 0; size <= 10; size++) {
			checkList(of(List.class, elements(size)), elements(size));
			checkList(ofArray(List.class, elements(size)), elements(size));
			checkNulls(List.class, size);
		}
		checkList(ofArray(List.class, elements(30)), elements(30));
		checkList(of(List.class, "twice", "twice"), "twice", "twice");
		assertThrows(NullPointerException.class, List.class, null, "of", ARRAY, (Object)null);
	}

	private static void checkList(Object actual, Object... elements) throws Exception {
		List<?> list = (List<?>)actual;
		List<Object> expected = Arrays.asList(elements);
		assertEquals(expected, list);
		assertEquals(list, expected);
		assertEquals(expected.hashCode(), list.hashCode());
		for (Object element : elements)
			assertTrue(list.contains(element));
		checkCollection(list, expected);
		assertThrows(IndexOutOfBoundsException.class, List.class, list, "get", INT, -1);
		assertThrows(IndexOutOfBoundsException.class, List.class, list, "get", INT, elements.length);
		assertReadOnly(List.class, list, "set", new Class<?>[] {int.class, Object.class}, 0, "x");
		assertReadOnly(List.class, list, "remove", INT, 0);
		assertReadOnly(List.class, list, "sort", new Class<?>[] {Comparator.class}, (Object)null);
	}

	public void testSetOf() throws Exception {
		for (int size = 0; size <= 10; size++) {
			checkSet(of(Set.class, elements(size)), elements(size));
			checkSet(ofArray(Set.class, elements(size)), elements(size));
			checkNulls(Set.class, size);
			if (size < 2)
				continue;
			Object[] twice = elements(size);
			twice[size - 1] = twice[0];
			assertThrows(IllegalArgumentException.class, Set.class, null, "of", objects(size), twice);
			assertThrows(IllegalArgumentException.class, Set.class, null, "of", ARRAY, (Object)twice);
		}
		checkSet(ofArray(Set.class, elements(30)), elements(30));
		assertThrows(NullPointerException.class, Set.class, null, "of", ARRAY, (Object)null);
	}

	private static void checkSet(Object actual, Object... elements) throws Exception {
		Set<?> set = (Set<?>)actual;
		Set<Object> expected = new HashSet<>(Arrays.asList(elements));
		assertEquals(expected, set);
		assertEquals(set, expected);
		assertEquals(expected.hashCode(), set.hashCode());
		for (Object element : elements)
			assertTrue(set.contains(element));
		checkCollection(set, expected);
	}

	private static void checkCollection(Collection<?> collection, Collection<?> expected) throws Exception {
		assertEquals(expected.size(), collection.size());
		assertEquals(expected.isEmpty(), collection.isEmpty());
		assertFalse(collection.contains("missing"));
		int count = 0;
		for (Object element : collection) {
			assertTrue(expected.contains(element));
			count++;
		}
		assertEquals(expected.size(), count);
		assertEquals(collection, reserialized(collection));

		assertReadOnly(Collection.class, collection, "add", objects(1), "x");
		assertReadOnly(Collection.class, collection, "addAll", COLLECTION, Collections.emptyList());
		assertReadOnly(Collection.class, collection, "remove", objects(1), "x");
		assertReadOnly(Collection.class, collection, "removeAll", COLLECTION, Collections.emptyList());
		assertReadOnly(Collection.class, collection, "retainAll", COLLECTION, expected);
		assertReadOnly(Collection.class, collection, "clear", objects(0));
	}

	/* an element that is null, in every place */
	private static void checkNulls(Class<?> type, int size) throws Exception {
		for (int i = 0; i < size; i++) {
			Object[] elements = elements(size);
			elements[i] = null;
			assertThrows(NullPointerException.class, type, null, "of", objects(size), elements);
			assertThrows(NullPointerException.class, type, null, "of", ARRAY, (Object)elements);
		}
	}

	public void testMapOf() throws Exception {
		for (int size = 0; size <= 10; size++) {
			Object[] keysAndValues = keysAndValues(size);
			checkMap(of(Map.class, keysAndValues), size);
			checkMap(ofEntries(size), size);

			for (int i = 0; i < 2 * size; i++) {
				Object[] withNull = keysAndValues(size);
				withNull[i] = null;
				assertThrows(NullPointerException.class, Map.class, null, "of", objects(2 * size), withNull);
			}
			if (size >= 2) {
				keysAndValues[2 * size - 2] = keysAndValues[0];
				assertThrows(IllegalArgumentException.class, Map.class, null, "of", objects(2 * size),
				             keysAndValues);
			}
		}
		checkMap(ofEntries(30), 30);

		Object entry = entry("key", 1);
		Object sameKey = entry("key", 2);
		assertThrows(IllegalArgumentException.class, Map.class, null, "ofEntries", ENTRIES,
		             (Object)new Map.Entry<?, ?>[] {(Map.Entry<?, ?>)entry, (Map.Entry<?, ?>)sameKey});
		assertThrows(NullPointerException.class, Map.class, null, "ofEntries", ENTRIES,
		             (Object)new Map.Entry<?, ?>[] {(Map.Entry<?, ?>)entry, null});
		assertThrows(NullPointerException.class, Map.class, null, "ofEntries", ENTRIES, (Object)null);
	}

	private static void checkMap(Object actual, int size) throws Exception {
		Map<?, ?> map = (Map<?, ?>)actual;
		Map<Object, Object> expected = new HashMap<>();
		Object[] keysAndValues = keysAndValues(size);
		for (int i = 0; i < size; i++)
			expected.put(keysAndValues[2 * i], keysAndValues[2 * i + 1]);
		assertEquals(size, map.size());
		assertEquals(expected, map);
		assertEquals(map, expected);
		assertEquals(expected.hashCode(), map.hashCode());
		assertEquals(expected.keySet(), map.keySet());
		for (Map.Entry<Object, Object> entry : expected.entrySet()) {
			assertEquals(entry.getValue(), map.get(entry.getKey()));
			assertTrue(map.containsKey(entry.getKey()));
			assertTrue(map.containsValue(entry.getValue()));
		}
		assertNull(map.get("missing"));
		assertFalse(map.containsKey("missing"));
		assertEquals(map, reserialized(map));

		assertReadOnly(Map.class, map, "put", objects(2), "x", "y");
		assertReadOnly(Map.class, map, "putIfAbsent", objects(2), "x", "y");
		assertReadOnly(Map.class, map, "putAll", new Class<?>[] {Map.class}, Collections.emptyMap());
		assertReadOnly(Map.class, map, "remove", objects(1), "x");
		assertReadOnly(Map.class, map, "replace", objects(2), "x", "y");
		assertReadOnly(Map.class, map, "clear", objects(0));
	}

	public void testMapEntry() throws Exception {
		Map.Entry<?, ?> entry = (Map.Entry<?, ?>)entry("key", "value");
		assertEquals("key", entry.getKey());
		assertEquals("value", entry.getValue());
		assertEquals(new AbstractMap.SimpleImmutableEntry<>("key", "value"), entry);
		assertEquals(new AbstractMap.SimpleImmutableEntry<>("key", "value").hashCode(), entry.hashCode());
		assertReadOnly(Map.Entry.class, entry, "setValue", objects(1), "x");
		assertThrows(NullPointerException.class, Map.class, null, "entry", objects(2), null, "value");
		assertThrows(NullPointerException.class, Map.class, null, "entry", objects(2), "key", null);
	}

	/* the spliterator of a list with RandomAccess, which streams use, goes through get() */
	public void testRandomAccessSpliterator() {
		class Numbers extends AbstractList<Integer> implements RandomAccess {
			@Override
			public Integer get(int index) {
				return index;
			}

			@Override
			public int size() {
				return 3;
			}

			@Override
			public Iterator<Integer> iterator() {
				throw new IllegalStateException("iterator() called");
			}
		}
		final List<Integer> seen = new ArrayList<>();
		new Numbers().spliterator().forEachRemaining(new Consumer<Integer>() {
			@Override
			public void accept(Integer element) {
				seen.add(element);
			}
		});
		assertEquals(Arrays.asList(0, 1, 2), seen);
	}

	private static Object[] elements(int size) {
		Object[] elements = new Object[size];
		for (int i = 0; i < size; i++)
			elements[i] = "element " + i;
		return elements;
	}

	private static Object[] keysAndValues(int size) {
		Object[] keysAndValues = new Object[2 * size];
		for (int i = 0; i < size; i++) {
			keysAndValues[2 * i] = "key " + i;
			keysAndValues[2 * i + 1] = i;
		}
		return keysAndValues;
	}

	/* of() with a parameter for each argument */
	private static Object of(Class<?> type, Object... arguments) throws Exception {
		return call(type, null, "of", objects(arguments.length), arguments);
	}

	private static Object ofArray(Class<?> type, Object... elements) throws Exception {
		return call(type, null, "of", ARRAY, (Object)elements);
	}

	private static Object entry(Object key, Object value) throws Exception {
		return call(Map.class, null, "entry", objects(2), key, value);
	}

	private static Object ofEntries(int size) throws Exception {
		Object[] keysAndValues = keysAndValues(size);
		Map.Entry<?, ?>[] entries = new Map.Entry<?, ?>[size];
		for (int i = 0; i < size; i++)
			entries[i] = (Map.Entry<?, ?>)entry(keysAndValues[2 * i], keysAndValues[2 * i + 1]);
		return call(Map.class, null, "ofEntries", ENTRIES, (Object)entries);
	}

	/* one of the checks in Objects, which take and return int */
	private static Object check(String name, Object... values) throws Exception {
		return call(Objects.class, null, name, ints(values.length), values);
	}

	private static void assertOutOfBounds(String name, Object... values) throws Exception {
		assertThrows(IndexOutOfBoundsException.class, Objects.class, null, name, ints(values.length), values);
	}

	private static void assertReadOnly(Class<?> type, Object target, String name, Class<?>[] parameters,
	                                   Object... arguments) throws Exception {
		assertThrows(UnsupportedOperationException.class, type, target, name, parameters, arguments);
	}

	/* a subclass counts: get() of a list throws ArrayIndexOutOfBoundsException in newer versions */
	private static void assertThrows(Class<? extends RuntimeException> expected, Class<?> type,
	                                 Object target, String name, Class<?>[] parameters,
	                                 Object... arguments) throws Exception {
		try {
			call(type, target, name, parameters, arguments);
		} catch (InvocationTargetException e) {
			if (expected.isInstance(e.getCause()))
				return;
			throw e;
		}
		fail("no " + expected.getSimpleName() + " from " + name + Arrays.deepToString(arguments));
	}

	private static Object call(Class<?> type, Object target, String name, Class<?>[] parameters,
	                           Object... arguments) throws Exception {
		return type.getMethod(name, parameters).invoke(target, arguments);
	}

	private static Object reserialized(Object object) throws Exception {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		ObjectOutputStream out = new ObjectOutputStream(bytes);
		out.writeObject(object);
		out.close();
		return new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())).readObject();
	}
}
