package de.nexumia.atl.conformance;

import java.lang.reflect.Method;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.ShortBuffer;
import junit.framework.TestCase;

/**
 * QUIRK: the subclasses of Buffer have position(), limit(), mark(), reset(), clear(), flip() and
 * rewind() twice: with the return type Buffer, as documented, and with their own, which code
 * compiled with JDK 9 or newer calls. Known from AOSP: @CovariantReturnType(presentAfter = 28) in
 * java/nio/ByteBuffer.java, from which d8 makes the second, and the CTS's ApiEvolutionTest, which
 * finds such methods like callCovariant(). The Android SDK shows only the first, so the test cannot
 * call the second directly.
 */
public class BufferTest extends TestCase {
	public void testCovariantMethods() throws Exception {
		checkBuffer(ByteBuffer.class, ByteBuffer.allocate(4));
		checkBuffer(CharBuffer.class, CharBuffer.allocate(4));
		checkBuffer(DoubleBuffer.class, DoubleBuffer.allocate(4));
		checkBuffer(FloatBuffer.class, FloatBuffer.allocate(4));
		checkBuffer(IntBuffer.class, IntBuffer.allocate(4));
		checkBuffer(LongBuffer.class, LongBuffer.allocate(4));
		checkBuffer(ShortBuffer.class, ShortBuffer.allocate(4));
	}

	private static void checkBuffer(Class<?> type, Buffer buffer) throws Exception {
		callCovariant(type, buffer, "position", 1);
		callCovariant(type, buffer, "mark");
		callCovariant(type, buffer, "limit", 3);
		assertEquals(1, buffer.position());
		assertEquals(3, buffer.limit());
		buffer.position(2);
		callCovariant(type, buffer, "reset");
		assertEquals(1, buffer.position());
		callCovariant(type, buffer, "flip");
		assertEquals(0, buffer.position());
		assertEquals(1, buffer.limit());
		buffer.position(1);
		callCovariant(type, buffer, "rewind");
		assertEquals(0, buffer.position());
		callCovariant(type, buffer, "clear");
		assertEquals(4, buffer.limit());
	}

	private static void callCovariant(Class<?> type, Buffer buffer, String name, Object... arguments)
	    throws Exception {
		for (Method method : type.getDeclaredMethods()) {
			if (method.getName().equals(name) && method.getReturnType() == type
			    && method.getParameterTypes().length == arguments.length) {
				assertSame(buffer, method.invoke(buffer, arguments));
				return;
			}
		}
		fail("no " + type.getSimpleName() + " " + name + "()");
	}
}
