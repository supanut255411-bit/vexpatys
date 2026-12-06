package vexpath.core;

/**
 * Per-bot sprint / sprint-jump / spacing / bridging-patience decisions. Pure logic, no Minecraft types.
 *
 * Root cause this addresses (VexBot 3.2.5): ApproachStyle.shouldSprint() is only true within 5-11 blocks of the target
 * and shouldHop() only within 10, during the first 100 ticks of every fight, and a fight restarts whenever the target
 * changes. BunnyHopController only hops while isSprinting(). So far away a bot neither sprints nor sprint-jumps.
 *
 * Everything here is duty-cycled with personal lengths and minimum period lengths, so a bot never toggles sprint or
 * hop every tick ("unnecessary sprint toggling"), and bots never switch in lock-step.
 */
public final class MovementDriver {
    private MovementDriver() {}

    private static final double[] SEP = new double[3]; // server-thread scratch

    // ---------------------------------------------------------------- sprint

    /** @param orig VexBot's own answer; we only ever ADD sprint beyond farDist, never remove VexBot's own sprint */
    public static boolean sprint(BotBrain b, double dist, long now, double farDist, boolean orig) {
        if (orig) return true;
        if (dist <= farDist) return false;
        return sprintWindow(b, now);
    }

    /**
     * On-periods are long (60+ ticks), off-periods short (4+ ticks): a brief walk now and then, never a stutter.
     * Highly sprint-prone bots (tendency >= 0.88) never take a break.
     */
    static boolean sprintWindow(BotBrain b, long now) {
        float t = b.p.sprintTendency;
        if (t >= 0.88f) return true;
        if (now >= b.sprintPhaseUntil) {
            if (b.sprintOn) {
                b.sprintOn = false;
                b.sprintPhaseUntil = now + 4 + (int) ((1f - t) * 16f + b.rand() * 6f);
            } else {
                b.sprintOn = true;
                b.sprintPhaseUntil = now + 60 + (int) (t * 200f + b.rand() * 80f);
            }
        }
        return b.sprintOn;
    }

    // ---------------------------------------------------------------- hop

    /** Used where VexBot asks "may I hop?" (SMART mode). Adds hopping beyond farDist per this bot's jump frequency. */
    public static boolean hopSmart(BotBrain b, double dist, long now, double farDist, boolean orig) {
        if (orig) return true;
        if (dist <= farDist) return false;
        return hopWindow(b, now);
    }

    /**
     * Gate on the actual jump (works in ON mode too). Near the target, or when not chasing, VexBot's own hop logic is
     * untouched. While far, the bot hops during its personal hop windows: duty cycle ~ jump frequency.
     */
    public static boolean allowHop(BotBrain b, long now) {
        if (now > b.farUntil) return true;
        return hopWindow(b, now);
    }

    static boolean hopWindow(BotBrain b, long now) {
        float f = b.p.jumpFrequency;
        if (f >= 0.9f) return true;
        if (now >= b.hopPhaseUntil) {
            if (b.hopOn) {
                b.hopOn = false;
                b.hopPhaseUntil = now + 10 + (int) ((1f - f) * 90f + b.rand() * 30f);
            } else {
                b.hopOn = true;
                b.hopPhaseUntil = now + 30 + (int) (f * 100f + b.rand() * 40f);
            }
        }
        return b.hopOn;
    }

    // ---------------------------------------------------------------- combat spacing

    /**
     * Small sideways nudge away from bots stacked on top of this one while in melee. Added to VexBot's own strafe, bounded,
     * and held for 8-20 ticks (no jitter). Zero unless 2+ neighbours are within 1.8 blocks. Forward is never touched.
     * Sign convention is vanilla's: positive strafe (xxa) moves LEFT, whose world direction is (cos yaw, sin yaw).
     */
    public static float spacingStrafe(BotBrain b, SpatialGrid grid, double x, double z, float yawDeg, long now, float strength) {
        if (now < b.spaceHoldUntil) return b.spaceStrafe;
        grid.separation(x, z, 1.8, b.slot, SEP);
        float out = 0f;
        double mag = Math.hypot(SEP[0], SEP[1]);
        if (SEP[2] >= 2 && mag > 1e-6) {
            double rad = Math.toRadians(yawDeg);
            double dot = (SEP[0] * Math.cos(rad) + SEP[1] * Math.sin(rad)) / mag;
            out = (float) (dot * (0.2f + 0.25f * b.p.spacing) * strength);
        }
        b.spaceStrafe = out;
        b.spaceHoldUntil = now + (out == 0f ? 4 : 8) + (int) (b.rand() * 12f);
        return out;
    }

    // ---------------------------------------------------------------- bridging patience

    /**
     * VexBot only bridges after VexNav reports "no route" for 20 consecutive ticks. We add a personal patience on top:
     * cautious bots wait for the field to find an existing route before committing blocks; confident ones go on VexBot's
     * own schedule. Returning false makes VexBot reset its counter, so patience is purely additive.
     */
    public static boolean noRoute(BotBrain b, boolean vexNavNoRoute, long now, int maxExtraTicks) {
        if (!vexNavNoRoute) { b.noRouteSince = BotBrain.NEVER; b.noRouteCallTick = now; return false; }
        if (b.noRouteSince == BotBrain.NEVER || now - b.noRouteCallTick > 5) b.noRouteSince = now; // fresh episode
        b.noRouteCallTick = now;
        float patience = (1f - b.p.confidence) * maxExtraTicks * (0.5f + 0.5f * (1f - b.p.riskTolerance));
        return now - b.noRouteSince >= (long) patience;
    }

    // ---------------------------------------------------------------- standoff approach (teams of 100+)

    /**
     * VexBot sends every bot of a 100+ team to a standoff slot around the target, through a branch that never turns sprint
     * on and never ticks the hop controller. Far from the slot we therefore hand the bot back to VexBot's normal approach
     * (which sprints and hops) and only use the standoff for the last stretch. Hysteresis: far-mode starts beyond `enter`
     * and ends inside `exit`, so a bot near the boundary cannot flip between the two every tick.
     */
    public static boolean standoffFar(BotBrain b, double distToSlot, double enter, double exit) {
        b.standoffFar = b.standoffFar ? distToSlot > exit : distToSlot > enter;
        return b.standoffFar;
    }

    /** Sprint on the way to a standoff slot, on the bot's personal duty cycle; never within minDist of the slot (no overshoot). */
    public static boolean standoffSprint(BotBrain b, double distToSlot, long now, double minDist) {
        return distToSlot > minDist && sprintWindow(b, now);
    }
}
