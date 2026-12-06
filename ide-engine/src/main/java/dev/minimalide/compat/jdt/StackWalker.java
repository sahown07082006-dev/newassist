package dev.minimalide.compat.jdt;

public final class StackWalker {

    public enum Option {
        RETAIN_CLASS_REFERENCE,
        SHOW_REFLECT_FRAMES,
        SHOW_HIDDEN_FRAMES
    }

    private static final StackWalker INSTANCE = new StackWalker();

    private StackWalker() {}

    public static StackWalker getInstance(Option option) {
        return INSTANCE;
    }

    public Class<?> getCallerClass() {
        StackTraceElement[] trace = new Throwable().getStackTrace();
        for (int i = 2; i < trace.length; i++) {
            String name = trace[i].getClassName();
            if (name == null || name.isEmpty()) continue;
            try {
                return Class.forName(name, false, StackWalker.class.getClassLoader());
            } catch (Throwable ignored) {
            }
        }
        return StackWalker.class;
    }
}