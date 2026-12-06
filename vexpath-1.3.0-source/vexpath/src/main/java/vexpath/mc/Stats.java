package vexpath.mc;

/**
 * Diagnostics. Lets you SEE whether each hook is live in your build: the first time a hook runs it logs once; once a
 * minute it logs how many times each hook ran ("fired") and how many of those actually changed something ("effect").
 * If a hook never logs "is live", its mixin did not apply to your VexBot jar.
 */
public final class Stats {
    public enum Hook { ROUTE, LANE, ENGAGEMENT, FACING, ATTENTION, SPRINT, HOP_SMART, HOP_GATE, FOOD, SPACING, BRIDGE, STANDOFF, STANDOFF_SPRINT }

    private static final int N = Hook.values().length;
    private static final long[] FIRED = new long[N], EFFECT = new long[N], LAST_FIRED = new long[N], LAST_EFFECT = new long[N];
    private static final boolean[] SEEN = new boolean[N];
    private static boolean reportedMissing;

    private Stats() {}

    public static void fired(Hook h) {
        int i = h.ordinal();
        FIRED[i]++;
        if (!SEEN[i]) {
            SEEN[i] = true;
            VexPathMod.LOGGER.info("VexPath hook is live: {}", h);
        }
    }

    public static void effect(Hook h) { EFFECT[h.ordinal()]++; }

    public static void log(long tick) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.statsLog || tick == 0 || tick % cfg.statsLogTicks != 0) return;
        StringBuilder sb = new StringBuilder();
        for (Hook h : Hook.values()) {
            int i = h.ordinal();
            long f = FIRED[i] - LAST_FIRED[i], e = EFFECT[i] - LAST_EFFECT[i];
            LAST_FIRED[i] = FIRED[i];
            LAST_EFFECT[i] = EFFECT[i];
            if (f > 0) sb.append(sb.length() == 0 ? "" : ", ").append(h).append(' ').append(f).append('/').append(e);
        }
        if (sb.length() > 0) {
            VexPathMod.LOGGER.info("VexPath last {}s (hook fired/changed-something): {} | bots tracked: {}",
                    cfg.statsLogTicks / 20, sb, VexPathRuntime.size());
        }
        if (!reportedMissing && tick >= 6000) {
            reportedMissing = true;
            StringBuilder miss = new StringBuilder();
            for (Hook h : Hook.values()) if (!SEEN[h.ordinal()]) miss.append(miss.length() == 0 ? "" : ", ").append(h);
            if (miss.length() > 0) {
                VexPathMod.LOGGER.info("VexPath hooks that have not run in the first 5 minutes: {} (normal if that situation has not occurred, e.g. STANDOFF needs a 100+ team; "
                        + "if SPRINT / HOP_GATE are listed while bots are chasing, the mixin did not apply to your VexBot jar)", miss);
            }
        }
    }
}
