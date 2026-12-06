package vexpath.core;

/** Fixed-size per-bot memory of recently failed cells. Bounded by construction (no growth, no path history). */
public final class NavMemory {
    public static final int SIZE = 8;
    private final long[] cells = new long[SIZE];
    private final long[] until = new long[SIZE];
    private int cursor;

    public void remember(long cell, long untilTick) {
        for (int i = 0; i < SIZE; i++) {
            if (cells[i] == cell && until[i] != 0L) { until[i] = Math.max(until[i], untilTick); return; }
        }
        cells[cursor] = cell;
        until[cursor] = untilTick;
        cursor = (cursor + 1) % SIZE;
    }

    public boolean isBlocked(long cell, long now) {
        for (int i = 0; i < SIZE; i++) {
            if (until[i] > now && cells[i] == cell) return true;
        }
        return false;
    }

    public void clear() {
        java.util.Arrays.fill(until, 0L);
    }
}
