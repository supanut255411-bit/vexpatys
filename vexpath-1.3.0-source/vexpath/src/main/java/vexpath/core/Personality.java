package vexpath.core;

/**
 * Persistent movement personality. Derived purely from the bot's UUID, so it is stable for the bot's whole
 * lifetime (and across restarts) without any storage, and can never be "regenerated every tick".
 * Immutable and tiny: safe to cache per bot.
 */
public final class Personality {
    public enum Archetype { AGGRESSIVE, CAUTIOUS, TACTICAL, AGILE, DEFENSIVE, EXPLORER, OPPORTUNISTIC, UNPREDICTABLE, BALANCED }

    // columns: aggr, confidence, sprint, jump, strafe, spacing, reposition, risk, observe, routeSlack, turnDegPerTick, reactionTicks
    private static final float[][] BASE = {
        /* AGGRESSIVE    */ {.90f, .85f, .80f, .50f, .50f, .20f, .30f, .85f, .20f,  4f, 38f, 2f},
        /* CAUTIOUS      */ {.25f, .40f, .45f, .30f, .40f, .70f, .40f, .15f, .60f,  3f, 26f, 6f},
        /* TACTICAL      */ {.55f, .65f, .60f, .45f, .60f, .55f, .75f, .50f, .55f, 12f, 32f, 4f},
        /* AGILE         */ {.60f, .70f, .75f, .85f, .80f, .35f, .50f, .60f, .30f,  7f, 40f, 3f},
        /* DEFENSIVE     */ {.35f, .50f, .50f, .30f, .45f, .85f, .45f, .30f, .50f,  5f, 28f, 5f},
        /* EXPLORER      */ {.45f, .60f, .65f, .50f, .40f, .50f, .60f, .55f, .75f, 14f, 30f, 4f},
        /* OPPORTUNISTIC */ {.65f, .60f, .60f, .60f, .55f, .35f, .55f, .70f, .40f,  8f, 34f, 3f},
        /* UNPREDICTABLE */ {.50f, .50f, .55f, .55f, .60f, .50f, .70f, .50f, .50f, 10f, 33f, 4f},
        /* BALANCED      */ {.50f, .55f, .55f, .45f, .50f, .50f, .50f, .50f, .50f,  7f, 32f, 4f},
    };

    public final Archetype archetype;
    public final long seed;
    public final float aggressiveness, confidence, sprintTendency, jumpFrequency, strafing,
            spacing, repositionFreq, riskTolerance, observationFreq;
    /** -1 = prefers routes on one side of the optimal line, +1 = the other side. Persistent. */
    public final float routePref;
    /** persistent preferred lateral approach lane, -1..1 */
    public final float approachLane;
    /** persistent preferred side of the target to end up on, relative to the bot's own approach direction, -1..1 */
    public final float slotSpread;
    /** persistent preference for the outer (0) or inner (1) part of the reach ring */
    public final float ringBias;
    /** extra path cost (in VexNav cost units; a straight step = 10) this bot tolerates to take a different route */
    public final int routeSlack;
    public final float turnSpeed;
    public final int reactionTicks;

    private Personality(Archetype a, long seed, float[] t, float routePref, float lane, float slotSpread, float ringBias) {
        this.archetype = a;
        this.seed = seed;
        this.aggressiveness = t[0];
        this.confidence = t[1];
        this.sprintTendency = t[2];
        this.jumpFrequency = t[3];
        this.strafing = t[4];
        this.spacing = t[5];
        this.repositionFreq = t[6];
        this.riskTolerance = t[7];
        this.observationFreq = t[8];
        this.routeSlack = Math.round(t[9]);
        this.turnSpeed = t[10];
        this.reactionTicks = Math.round(t[11]);
        this.routePref = routePref;
        this.approachLane = lane;
        this.slotSpread = slotSpread;
        this.ringBias = ringBias;
    }

    public static Personality of(long msb, long lsb) {
        long seed = Rng.fin(msb ^ Rng.fin(lsb ^ 0x5DEECE66DL));
        int idx = (int) Long.remainderUnsigned(Rng.fin(seed + 1), 10);
        if (idx > 8) idx = 8; // BALANCED is slightly more common than the rest
        Archetype a = Archetype.values()[idx];
        float[] base = BASE[idx];
        float[] t = new float[12];
        float jitter = a == Archetype.UNPREDICTABLE ? 0.24f : 0.12f;
        for (int i = 0; i < 9; i++) {
            t[i] = clamp01(base[i] + Rng.signed(Rng.fin(seed + 10 + i)) * jitter);
        }
        t[9] = base[9] * (0.8f + 0.4f * Rng.unit(Rng.fin(seed + 30)));
        t[10] = base[10] * (0.85f + 0.3f * Rng.unit(Rng.fin(seed + 31)));
        t[11] = base[11] + 2f * Rng.unit(Rng.fin(seed + 32));
        return new Personality(a, seed, t, Rng.signed(Rng.fin(seed + 40)), Rng.signed(Rng.fin(seed + 41)),
                Rng.signed(Rng.fin(seed + 42)), Rng.unit(Rng.fin(seed + 43)));
    }

    private static float clamp01(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }
}
