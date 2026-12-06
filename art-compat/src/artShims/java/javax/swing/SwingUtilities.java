package javax.swing;

public final class SwingUtilities {
    private SwingUtilities() {}
    public static boolean isEventDispatchThread() { return false; }
    public static void invokeLater(Runnable doRun) { doRun.run(); }
    public static void invokeAndWait(Runnable doRun) { doRun.run(); }
}