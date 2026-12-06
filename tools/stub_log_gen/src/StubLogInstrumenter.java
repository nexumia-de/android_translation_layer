// SPDX-License-Identifier: GPL-3.0-only
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Adds a call android.atl.StubLog.hit("Class.method") to the start of every
 * stub in a jar of compiled framework classes.
 *
 * A stub is a method whose whole body is empty or returns a default value:
 * null, false, 0, -1, "", an empty array, an empty Collections.* or a new
 * ArrayList. Left alone: abstract, native and compiler-made methods,
 * constructors, and empty void methods named on...(), which are hooks for
 * subclasses and empty on Android too.
 *
 * Usage: StubLogInstrumenter IN.jar OUT.jar
 */
public class StubLogInstrumenter {
	static final String STUB_LOG = "android/atl/StubLog";
	static final int SKIP = Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE;

	public static void main(String[] args) throws IOException {
		if (args.length != 2) {
			System.err.println("usage: StubLogInstrumenter IN.jar OUT.jar");
			System.exit(2);
		}
		int stubs = 0;
		try (JarFile in = new JarFile(args[0]);
		     JarOutputStream out = new JarOutputStream(new FileOutputStream(args[1]))) {
			for (Enumeration<JarEntry> e = in.entries(); e.hasMoreElements();) {
				JarEntry entry = e.nextElement();
				byte[] data;
				try (InputStream is = in.getInputStream(entry)) {
					data = readAll(is);
				}
				if (entry.getName().endsWith(".class")) {
					ClassNode cls = new ClassNode();
					new ClassReader(data).accept(cls, 0);
					int n = instrument(cls);
					if (n > 0) {
						// the added code has no branches, so stack maps stay valid
						ClassWriter writer = new ClassWriter(0);
						cls.accept(writer);
						data = writer.toByteArray();
						stubs += n;
					}
				}
				out.putNextEntry(new JarEntry(entry.getName()));
				out.write(data);
				out.closeEntry();
			}
		}
		System.out.println("stub log: " + stubs + " stubs");
	}

	static int instrument(ClassNode cls) {
		if (cls.name.equals(STUB_LOG))
			return 0;
		int n = 0;
		for (MethodNode method : cls.methods) {
			if (!isStub(method))
				continue;
			InsnList call = new InsnList();
			call.add(new LdcInsnNode(cls.name.replace('/', '.') + "." + method.name));
			call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, STUB_LOG, "hit", "(Ljava/lang/String;)V", false));
			// after the first line number, so the stack frame of the stub has one
			AbstractInsnNode first = method.instructions.getFirst();
			while (first.getOpcode() < 0)
				first = first.getNext();
			method.instructions.insertBefore(first, call);
			method.maxStack = Math.max(method.maxStack, 1);
			n++;
		}
		return n;
	}

	static boolean isStub(MethodNode method) {
		if ((method.access & SKIP) != 0 || method.name.startsWith("<"))
			return false;
		List<AbstractInsnNode> code = new ArrayList<>();
		for (AbstractInsnNode insn : method.instructions) {
			if (insn.getOpcode() >= 0) // not a label, line number or frame
				code.add(insn);
			if (code.size() > 4)
				return false;
		}
		if (code.isEmpty())
			return false;
		int last = code.get(code.size() - 1).getOpcode();
		switch (code.size()) {
		case 1:
			return last == Opcodes.RETURN && !isHook(method);
		case 2:
			return isReturn(last) && (isDefaultConstant(code.get(0)) || isEmptyCollection(code.get(0)));
		case 3: // new T[0]
			return last == Opcodes.ARETURN && code.get(0).getOpcode() == Opcodes.ICONST_0 &&
			    (code.get(1).getOpcode() == Opcodes.NEWARRAY || code.get(1).getOpcode() == Opcodes.ANEWARRAY);
		default: // new ArrayList()
			return last == Opcodes.ARETURN && code.get(0).getOpcode() == Opcodes.NEW &&
			    ((TypeInsnNode)code.get(0)).desc.equals("java/util/ArrayList") &&
			    code.get(1).getOpcode() == Opcodes.DUP && code.get(2).getOpcode() == Opcodes.INVOKESPECIAL &&
			    ((MethodInsnNode)code.get(2)).desc.equals("()V");
		}
	}

	static boolean isHook(MethodNode method) {
		String name = method.name;
		return name.length() > 2 && name.startsWith("on") && Character.isUpperCase(name.charAt(2)) &&
		    Type.getReturnType(method.desc) == Type.VOID_TYPE;
	}

	static boolean isReturn(int opcode) {
		return opcode >= Opcodes.IRETURN && opcode <= Opcodes.ARETURN;
	}

	static boolean isDefaultConstant(AbstractInsnNode insn) {
		switch (insn.getOpcode()) {
		case Opcodes.ACONST_NULL:
		case Opcodes.ICONST_0:
		case Opcodes.ICONST_M1:
		case Opcodes.LCONST_0:
		case Opcodes.FCONST_0:
		case Opcodes.DCONST_0:
			return true;
		case Opcodes.LDC:
			Object value = ((LdcInsnNode)insn).cst;
			return "".equals(value) || Long.valueOf(-1).equals(value);
		default:
			return false;
		}
	}

	static boolean isEmptyCollection(AbstractInsnNode insn) {
		if (insn.getOpcode() != Opcodes.INVOKESTATIC)
			return false;
		MethodInsnNode call = (MethodInsnNode)insn;
		return call.owner.equals("java/util/Collections") && call.name.startsWith("empty");
	}

	static byte[] readAll(InputStream is) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		byte[] buffer = new byte[65536];
		for (int n; (n = is.read(buffer)) > 0;)
			bytes.write(buffer, 0, n);
		return bytes.toByteArray();
	}
}
