package eu.pb4.farmersdelightpatch.impl.compat;

/** Thread-scoped marker for server handling of Farmer's Delight block actions. */
public final class BlockActionSwingGuard {
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    private BlockActionSwingGuard() {
    }

    public static void enter() {
        DEPTH.set(DEPTH.get() + 1);
    }

    public static void exit() {
        int next = DEPTH.get() - 1;
        if (next <= 0) {
            DEPTH.remove();
        } else {
            DEPTH.set(next);
        }
    }

    public static boolean isActive() {
        return DEPTH.get() > 0;
    }
}
