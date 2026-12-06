package vexpath.core;

/**
 * Per-bot approach goal offset, replacing VexBot's ChaseSpread (one shared plan per target, ranked across all chasers).
 *
 * Two parts, blended by distance:
 *  - FAR  (>= 24 blocks): a lateral lane. The fan WIDTH grows with the crowd around the bot (spreadBase + ~sqrt(neighbours),
 *         capped), so a 1000-bot army spreads much wider than a 10-bot group instead of staying one column.
 *  - NEAR (<= 8 blocks): the bot's own SLOT on a ring around the target, on the side it came from plus a personal angle, nudged
 *         away from crowded slots. The ring lies inside melee reach, so the bot attacks before it ever reaches the slot; it never
 *         stalls. Without this, VexBot's goal collapses to the target's exact position for everyone and the army piles on one spot.
 *
 * Stable per bot (latched, re-planned every 40-140 ticks), local information only, no shared state.
 */
public final class ApproachPlanner {
    private ApproachPlanner() {}

    public static final double FAR_AT = 24.0;
    public static final double NEAR_AT = 8.0;
    /** lateral lanes are quantised so bots share VexNav flow fields (it caps at 48 and merges goals within 4 blocks) */
    public static final double LANE_STEP = 5.0;
    private static final double MAX_SLOT_SPREAD = Math.toRadians(70);
    private static final double CROWD_SHIFT = Math.toRadians(25);

    private static final double[] SEP = new double[3]; // main-thread scratch (all VexPath hooks run on the server thread)

    /**
     * @param reach  this bot's melee reach (VexBot attackRange); slots are placed at 55-90% of it
     * @param out    out[0], out[1] = goal offset (x,z) to add to the target position
     * @return false only when there is nothing to offset from (bot on top of the target)
     */
    public static boolean offset(BotBrain b, double bx, double bz, double tx, double tz, double dist, double reach,
                                 long now, SpatialGrid grid, double spreadBase, double spreadMax, double[] out) {
        double ax = tx - bx, az = tz - bz, len = Math.sqrt(ax * ax + az * az);
        if (len < 1e-6 || Double.isNaN(len)) return false;
        double r = Math.max(1.0, reach);

        if (now >= b.laneRetargetAt) retarget(b, bx, bz, tx, tz, r, now, grid);

        // Fan width follows the crowd, sampled every 8 ticks (staggered per bot) and only ever GROWS while the target is far:
        // recomputing it from the instantaneous density would shrink it as the army spreads out and pull the bots back together.
        if (dist <= NEAR_AT) {
            b.fanWidth = 0;                                           // slot phase: lanes are unused; re-sample if the target runs off
        } else if (b.fanWidth == 0 || (now + b.slot) % 8 == 0) {
            int near = grid == null ? 0 : grid.countWithin(bx, bz, 25.0, b.slot);
            double wanted = Math.min(spreadMax, spreadBase + 1.1 * Math.sqrt(near));
            if (wanted > b.fanWidth) b.fanWidth = wanted;
            if (b.fanWidth == 0) b.fanWidth = Math.min(spreadMax, spreadBase);
        }

        // far part: lateral lane, left of travel positive
        double lateral = Math.rint(b.lane * b.fanWidth / LANE_STEP) * LANE_STEP;
        double latX = -az / len * lateral, latZ = ax / len * lateral;

        // near part: own slot on the reach ring
        double slotX = Math.cos(b.slotAngle) * b.slotRadius, slotZ = Math.sin(b.slotAngle) * b.slotRadius;

        double t = (dist - NEAR_AT) / (FAR_AT - NEAR_AT);
        t = t < 0 ? 0 : (t > 1 ? 1 : t);
        out[0] = (1 - t) * slotX + t * latX;
        out[1] = (1 - t) * slotZ + t * latZ;
        return true;
    }

    private static void retarget(BotBrain b, double bx, double bz, double tx, double tz, double reach, long now, SpatialGrid grid) {
        // lane: personal + small wander, pushed away from the crowd's side
        float wander = (b.rand() * 2f - 1f) * 0.35f;
        float lane = b.p.approachLane * 0.8f + wander;
        double ax = tx - bx, az = tz - bz, len = Math.sqrt(ax * ax + az * az);
        if (grid != null && len > 1e-6) {
            grid.separation(bx, bz, 4.0, b.slot, SEP);
            if (SEP[2] >= 2) {
                double side = SEP[0] * (-az / len) + SEP[1] * (ax / len);
                if (Math.abs(side) > 1e-6) lane = (float) Math.max(-1.0, Math.min(1.0, lane + Math.signum(side) * 0.45));
            }
        }
        b.lane = Math.max(-1f, Math.min(1f, lane));

        // slot: the side of the target this bot came from, rotated by its own persistent angle (+ wander), inside reach
        double bearing = Math.atan2(bz - tz, bx - tx);                    // target -> bot
        double delta = b.p.slotSpread * MAX_SLOT_SPREAD + (b.rand() * 2f - 1f) * Math.toRadians(15);
        double radius = reach * (0.55 + 0.35 * (1.0 - b.p.ringBias));      // 55%..90% of reach
        double angle = bearing + delta;
        if (grid != null) {                                                   // crowded slot: take the neighbouring one
            double sx = tx + Math.cos(angle) * radius, sz = tz + Math.sin(angle) * radius;
            if (grid.countWithin(sx, sz, 1.4, b.slot) >= 3) {
                double dir = b.p.slotSpread >= 0 ? 1.0 : -1.0;
                angle += dir * CROWD_SHIFT;
            }
        }
        b.slotAngle = angle;
        b.slotRadius = radius;

        int hold = (int) (40 + (1f - b.p.repositionFreq) * 100 + b.rand() * 60);
        b.laneRetargetAt = now + hold;
    }
}
