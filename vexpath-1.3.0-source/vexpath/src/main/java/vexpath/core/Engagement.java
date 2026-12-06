package vexpath.core;

/**
 * Per-bot replacement for VexBot SpreadOut's team-wide "ENGAGED" flag.
 *
 * Stock: the moment ANY bot of a 100+ team is hurt or within 5 blocks of the target, every bot in the team is released
 * from its standoff for 100 ticks - one bot's combat state flips the whole army.
 *
 * Here a bot is released only by ITS OWN decision: it is hurt/in contact itself, or it has *observed* a fight nearby and
 * its own personality-driven reaction time has elapsed. Observation is information; the decision stays local.
 */
public final class Engagement {
    private Engagement() {}

    public static final double PERCEPTION = 24.0;

    /** @param nearbyEngaged number of bots within PERCEPTION that are personally engaged (from the grid of engaged bots) */
    public static boolean released(BotBrain b, long now, int nearbyEngaged) {
        if (now - b.engagedTick < 100) { b.commitUntil = now + 100; return true; }   // personally engaged recently
        if (now < b.commitUntil) return true;                                        // already committed
        if (nearbyEngaged <= 0) { b.commitAt = BotBrain.NEVER; return false; }       // nothing seen: hold position
        if (b.commitAt == BotBrain.NEVER) {
            // personal reaction delay: bold bots go quickly, careful bots wait and watch
            int delay = (int) (b.p.reactionTicks + (1f - b.p.aggressiveness) * 50f + b.rand() * 20f);
            b.commitAt = now + delay;
        }
        if (now >= b.commitAt) { b.commitUntil = now + 100; b.commitAt = BotBrain.NEVER; return true; }
        return false;
    }
}
