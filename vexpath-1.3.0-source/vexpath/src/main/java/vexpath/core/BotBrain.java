package vexpath.core;

import java.util.UUID;

/**
 * All of one bot's VexPath state. Nothing here is static or shared; one instance per bot, owned by the registry,
 * dropped when the bot leaves. Fixed-size fields only (no lists that can grow).
 */
public final class BotBrain {
    /** "never happened" timestamp. Deliberately NOT Long.MIN_VALUE: (now - MIN_VALUE) overflows negative. */
    public static final long NEVER = -1_000_000_000L;

    public final UUID id;
    public final int slot;
    public final Personality p;
    public final NavMemory mem = new NavMemory();

    public CombatState state = CombatState.IDLE;
    public long lastTouch;
    public long gridTick = NEVER;       // last tick this bot registered into the spatial grid
    public long lastCallTick = NEVER;   // last tick a route decision was requested for this bot
    private long rng;

    // --- route choice (cached per bot) ---
    public int chosenDx, chosenDz;      // last chosen step direction
    public long chosenCell = Long.MIN_VALUE; // cell the choice was made in
    public long chosenAt = Long.MIN_VALUE;
    public boolean hasChoice;

    // --- stuck detection / recovery ---
    public double lastX = Double.NaN, lastZ = Double.NaN;
    public int stillTicks;
    public long stuckSampleAt;
    public int failStreak;
    public long failWindowStart;
    public long recoverUntil;

    // --- approach lane (spreading) ---
    public float lane;
    public long laneRetargetAt;
    public double fanWidth;             // latched lateral fan width (blocks); decays slowly, never recomputed every tick
    public double slotAngle;            // world angle (rad) of this bot's own slot around the target
    public double slotRadius = 2.0;     // always inside melee reach
    public double reach = 2.5;          // VexBot's attackRange for this bot (read from its controller); conservative until known

    // --- standoff / engagement (replaces the team-wide flag) ---
    public long engagedTick = NEVER;
    public long fightSeenTick = NEVER;
    public long commitUntil;
    public long commitAt = NEVER;

    // --- sprint / hop windows (duty cycles with personal lengths; never flap) ---
    public boolean sprintOn;
    public long sprintPhaseUntil;
    public boolean hopOn;
    public long hopPhaseUntil;
    public long farUntil = NEVER;        // bot was far from its target within the last few ticks

    // --- combat spacing (held for several ticks so it cannot jitter) ---
    public float spaceStrafe;
    public long spaceHoldUntil;

    // --- bridging patience ---
    public long noRouteSince = NEVER;
    public long noRouteCallTick = NEVER;

    // --- standoff approach (100+ teams) ---
    public boolean standoffFar;
    public double standoffX, standoffZ;
    public long standoffTick = NEVER;

    // --- attention ---
    public long glanceUntil, nextGlanceAt, observeUntil, nextObserveAt;
    public int observeSign = 1;
    public boolean facingMovement;

    public BotBrain(UUID id, int slot, long now) {
        this.id = id;
        this.slot = slot;
        this.p = Personality.of(id.getMostSignificantBits(), id.getLeastSignificantBits());
        this.rng = Rng.fin(p.seed ^ 0xABCDEF1234L);
        this.lastTouch = now;
        // stagger timers per bot so nothing ever fires on the same tick for the whole army
        this.nextGlanceAt = now + slot % 40 + (long) (rand() * 30);
        this.nextObserveAt = now + 40 + slot % 90;
        this.laneRetargetAt = Long.MIN_VALUE;   // plan lane + slot on the very first use (a default slot would put every new bot east of the target)
        this.lane = p.approachLane * 0.8f;   // start on the bot's own persistent lane, not the centre
    }

    /** private per-bot PRNG, uniform [0,1) */
    public float rand() {
        rng += Rng.GOLDEN;
        return Rng.unit(Rng.fin(rng));
    }

    /** Called when a movement attempt demonstrably failed (bot did not move). Bounded, self-expiring. */
    public void noteFailure(long cell, long now) {
        mem.remember(cell, now + 200);
        if (failStreak == 0 || now - failWindowStart > 100) { failWindowStart = now; failStreak = 0; }
        failStreak++;
        hasChoice = false;
        if (failStreak >= 3) {          // our diversion keeps failing: stand down, VexBot's native recovery takes over
            recoverUntil = now + 60;
            failStreak = 0;
            state = CombatState.RECOVERING;
        }
    }

    public boolean recovering(long now) { return now < recoverUntil; }
}
