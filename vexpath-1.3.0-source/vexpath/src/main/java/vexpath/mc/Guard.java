package vexpath.mc;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kill-switch per feature. VexPath hooks run inside VexBot's per-bot tick, so an exception here must never escape.
 * First failure logs once and turns that single feature off for the rest of the session; everything else keeps running
 * and VexBot falls back to its own stock behaviour for the disabled feature.
 */
public final class Guard {
    private static final Set<String> BROKEN = ConcurrentHashMap.newKeySet();

    private Guard() {}

    public static boolean broken(String feature) { return BROKEN.contains(feature); }

    public static void fail(String feature, Throwable t) {
        if (BROKEN.add(feature)) {
            VexPathMod.LOGGER.error("VexPath feature '{}' disabled after an error (VexBot's stock behaviour is used instead): {}", feature, t.toString(), t);
        }
    }
}
