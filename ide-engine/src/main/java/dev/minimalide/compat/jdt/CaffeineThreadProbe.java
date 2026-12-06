package dev.minimalide.compat.jdt;

import java.util.concurrent.atomic.AtomicInteger;

public final class CaffeineThreadProbe {

    private CaffeineThreadProbe() {}

    private static final AtomicInteger SEEDER = new AtomicInteger();

    private static final ThreadLocal<int[]> PROBE = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            int p = SEEDER.addAndGet(0x9E3779B9);
            return new int[] { (p == 0) ? 1 : p };
        }
    };

    public static int getProbe() {
        return PROBE.get()[0];
    }

    public static int advanceProbe(int probe) {
        probe ^= probe << 13;
        probe ^= probe >>> 17;
        probe ^= probe << 5;
        PROBE.get()[0] = probe;
        return probe;
    }
}