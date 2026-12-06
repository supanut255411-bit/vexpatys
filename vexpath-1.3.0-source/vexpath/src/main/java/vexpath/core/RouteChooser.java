package vexpath.core;

/**
 * Per-bot route selection over a SHARED, READ-ONLY distance field.
 *
 * The shared field answers "how far is each cell from the goal". VexBot's stock behaviour is that every bot takes
 * the single argmin pointer of that field, so the whole army walks one identical line. Here each bot instead picks
 * among ALL strictly-downhill neighbours using its own personality, memory and local crowding:
 *
 *  - strictly downhill  => every choice reduces distance-to-goal, so a bot can never loop or oscillate away
 *  - extra cost <= the bot's personal slack => routes stay near-optimal; no absurd detours
 *  - wall clearance, crowd penalty, persistent lateral preference, failed-cell memory and hysteresis decide the rest
 *
 * No allocation, no shared mutable state, ~8 candidate evaluations per decision.
 */
public final class RouteChooser {
    private RouteChooser() {}

    static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
    static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};
    static final int[] COST = {10, 10, 10, 10, 14, 14, 14, 14};

    // score weights (units ~ VexNav cost units; one straight step = 10)
    public static final float W_LATERAL = 6f;
    public static final float W_CLEAR = 6f;
    public static final float W_CROWD = 4f;
    public static final float W_HYST = 3f;
    public static final float W_NOISE = 2.5f;

    /** 0..8: how many of the 8 neighbours are flat. Cheap proxy for "distance from walls". */
    public static int clearance(CostField f, int x, int y, int z) {
        int n = 0;
        for (int k = 0; k < 8; k++) if (f.flat(x + DX[k], y, z + DZ[k])) n++;
        return n;
    }

    /**
     * @param defDx,defDz  direction of the field's own optimal step (the "everyone follows this" pointer)
     * @param wox,woy,woz  world coordinates of the field's local (0,0,0). Memory keys, per-cell noise and crowd queries
     *                     all use WORLD coordinates, because the field is rebuilt with a different origin as the target moves.
     * @return true if a direction was chosen and stored in brain.chosenDx/Dz
     */
    public static boolean choose(BotBrain b, CostField f, int cx, int cy, int cz, int defDx, int defDz, long now,
                                 SpatialGrid grid, int wox, int woy, int woz, double slackScale, boolean useMemory) {
        int dCur = f.dist(cx, cy, cz);
        if (dCur == Integer.MAX_VALUE) return false;

        final Personality p = b.p;
        final double slack = Math.max(0.0, p.routeSlack * slackScale);

        // only pay for crowd queries when somebody is actually nearby
        boolean crowded = grid != null && grid.countWithin(wox + cx + 0.5, woz + cz + 0.5, 5.0, b.slot) > 0;

        float bestScore = -Float.MAX_VALUE;
        int bestK = -1;

        for (int k = 0; k < 8; k++) {
            int dx = DX[k], dz = DZ[k];
            int nx = cx + dx, nz = cz + dz;
            if (!f.flat(nx, cy, nz)) continue;
            if (dx != 0 && dz != 0 && (!f.flat(cx + dx, cy, cz) || !f.flat(cx, cy, cz + dz))) continue; // no corner cutting
            int dn = f.dist(nx, cy, nz);
            if (dn == Integer.MAX_VALUE || dn >= dCur) continue;                   // strictly downhill only
            int extra = COST[k] + dn - dCur;
            if (extra < 0) extra = 0;
            if (extra > slack) continue;

            float score = -extra;

            // persistent lateral preference relative to the optimal heading
            int cross = defDx * dz - defDz * dx;
            if (cross != 0) score += W_LATERAL * p.routePref * (cross > 0 ? 1f : -1f);

            // stay off wall corners; bold bots hug walls more than careful ones
            score += W_CLEAR * (clearance(f, nx, cy, nz) / 8f) * (1.15f - 0.5f * p.riskTolerance);

            if (crowded) {
                int c = grid.countWithin(wox + nx + 0.5, woz + nz + 0.5, 2.2, b.slot);
                if (c > 4) c = 4;
                score -= W_CROWD * c * (1.2f - 0.6f * p.aggressiveness);
            }

            if (useMemory && b.mem.isBlocked(Rng.packCell(wox + nx, woy + cy, woz + nz), now)) score -= 1000f;

            if (b.hasChoice && dx == b.chosenDx && dz == b.chosenDz) score += W_HYST;

            score += W_NOISE * Rng.cellNoise(p.seed, wox + nx, woy + cy, woz + nz);

            if (score > bestScore) { bestScore = score; bestK = k; }
        }

        if (bestK < 0) return false;
        b.chosenDx = DX[bestK];
        b.chosenDz = DZ[bestK];
        b.chosenCell = Rng.packCell(wox + cx, woy + cy, woz + cz);
        b.chosenAt = now;
        b.hasChoice = true;
        return true;
    }

    /**
     * Extend a chosen step straight ahead while it stays flat, corner-safe and strictly downhill, so the bot gets a
     * look-ahead waypoint and moves in smooth lines/curves instead of cell-by-cell zig-zags.
     * @return number of cells to advance (>=1)
     */
    public static int lookAhead(CostField f, int cx, int cy, int cz, int dx, int dz, int max) {
        int steps = 1;
        int x = cx + dx, z = cz + dz;
        int d = f.dist(x, cy, z);
        while (steps < max) {
            int nx = x + dx, nz = z + dz;
            if (!f.flat(nx, cy, nz)) break;
            if (dx != 0 && dz != 0 && (!f.flat(x + dx, cy, z) || !f.flat(x, cy, z + dz))) break;
            int dn = f.dist(nx, cy, nz);
            if (dn == Integer.MAX_VALUE || dn >= d) break;
            x = nx; z = nz; d = dn;
            steps++;
        }
        return steps;
    }
}
