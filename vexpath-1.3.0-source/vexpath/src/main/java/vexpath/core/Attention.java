package vexpath.core;

/**
 * Head attention while far from the target. Body rotation (movement-facing) is handled separately by the adapter, so
 * head and body are independent. Close to the target everything defers to VexBot's own combat facing.
 */
public final class Attention {
    private Attention() {}

    public enum Mode { TARGET, MOVEMENT, OBSERVE }

    public static Mode decide(BotBrain b, double dist, long now, double beyond) {
        if (dist <= beyond) return Mode.TARGET;
        if (now < b.glanceUntil) return Mode.TARGET;
        if (now >= b.nextGlanceAt) {
            b.glanceUntil = now + 8 + (int) (b.rand() * 12);
            b.nextGlanceAt = b.glanceUntil + (int) (35 + (1f - b.p.observationFreq) * 100 + b.rand() * 40);
            return Mode.TARGET;
        }
        if (now < b.observeUntil) return Mode.OBSERVE;
        if (now >= b.nextObserveAt) {
            b.observeUntil = now + 10 + (int) (b.rand() * 10);
            b.observeSign = b.rand() < 0.5f ? -1 : 1;
            b.nextObserveAt = b.observeUntil + (int) (60 + (1f - b.p.observationFreq) * 200 + b.rand() * 80);
            return Mode.OBSERVE;
        }
        return Mode.MOVEMENT;
    }

    public static float wrap(float deg) {
        deg %= 360f;
        if (deg >= 180f) deg -= 360f;
        if (deg < -180f) deg += 360f;
        return deg;
    }

    /** one smoothed step toward a wanted angle, never snapping */
    public static float step(float cur, float want, float maxStep) {
        float d = wrap(want - cur);
        if (d > maxStep) d = maxStep;
        if (d < -maxStep) d = -maxStep;
        return wrap(cur + d);
    }

    /** yaw offset (deg) from the body direction while scanning */
    public static float observeOffset(BotBrain b) { return b.observeSign * (25f + 20f * ((b.slot * 7919) % 100) / 100f); }
}
