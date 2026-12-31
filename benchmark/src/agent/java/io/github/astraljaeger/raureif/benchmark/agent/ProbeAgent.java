package io.github.astraljaeger.raureif.benchmark.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.security.ProtectionDomain;
import java.util.Arrays;
import jdk.internal.org.objectweb.asm.ClassReader;
import jdk.internal.org.objectweb.asm.ClassVisitor;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Lets methods of Raureif tell {@link Probe} when they begin and end. Uses the library of Java itself for that, because the
 * game brings another version of the same one.
 */
public final class ProbeAgent implements ClassFileTransformer {
    private static final String RAUREIF = "io/github/astraljaeger/raureif/";
    private static final String PROBE = RAUREIF + "benchmark/agent/Probe";

    /**
     * Whether methods are left out that only Raureif itself has called so far. They would only take time. Those that nobody has
     * called yet stay in, because the game may still do so.
     */
    private volatile boolean narrow;

    private ProbeAgent() {}

    public static void premain(String arguments, Instrumentation instrumentation) {
        ProbeAgent agent = new ProbeAgent();
        instrumentation.addTransformer(agent, true);
        Probe.narrow = narrow -> agent.changeAgain(instrumentation, narrow);
    }

    private void changeAgain(Instrumentation instrumentation, boolean withoutNested) {
        narrow = withoutNested;
        Class<?>[] ours = Arrays.stream(instrumentation.getAllLoadedClasses())
                .filter(type -> isMeasured(type.getName().replace('.', '/')) && instrumentation.isModifiableClass(type))
                .toArray(Class<?>[]::new);
        try {
            instrumentation.retransformClasses(ours);
        } catch (UnmodifiableClassException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Not rules, which only other classes of Raureif call. Not mixins either: they are a part of the game then, and only pass a
     * question on to a class that is measured.
     */
    private static boolean isMeasured(String type) {
        return type.startsWith(RAUREIF)
                && !type.startsWith(RAUREIF + "benchmark/")
                && !type.contains("/mixin/")
                && !type.contains("/domain/");
    }

    @Override
    public byte[] transform(
            Module module, ClassLoader loader, String type, Class<?> before, ProtectionDomain domain, byte[] bytes) {
        if (type == null || !isMeasured(type)) {
            return null;
        }
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            reader.accept(new Methods(type.substring(RAUREIF.length()), writer), 0);
            return writer.toByteArray();
        } catch (RuntimeException | Error e) {
            // Java would ignore it without a word.
            Probe.failures++;
            System.err.println("The benchmark cannot measure " + type + ": " + e);
            return null;
        }
    }

    private final class Methods extends ClassVisitor {
        private final String type;

        private Methods(String type, ClassVisitor next) {
            super(Opcodes.ASM8, next);
            this.type = type;
        }

        @Override
        public MethodVisitor visitMethod(
                int access, String name, String descriptor, String signature, String[] exceptions) {
            MethodVisitor next = super.visitMethod(access, name, descriptor, signature, exceptions);
            // A method that gets a piece of work often does that of the game itself, such as a tick of water.
            boolean runsOthers = descriptor.contains("java/util/function/") || descriptor.contains("java/lang/Runnable");
            if (name.startsWith("<") || (access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0 || runsOthers) {
                return next;
            }
            int method = Probe.add(type + "." + name);
            if (narrow && Probe.CALLS[method] == 0 && Probe.NESTED[method]) {
                return next;
            }
            return new MethodVisitor(Opcodes.ASM8, next) {
                @Override
                public void visitCode() {
                    super.visitCode();
                    super.visitLdcInsn(method);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, PROBE, "enter", "(I)V", false);
                }

                @Override
                public void visitInsn(int instruction) {
                    if (instruction >= Opcodes.IRETURN && instruction <= Opcodes.RETURN) {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, PROBE, "exit", "()V", false);
                    }
                    super.visitInsn(instruction);
                }
            };
        }
    }
}
