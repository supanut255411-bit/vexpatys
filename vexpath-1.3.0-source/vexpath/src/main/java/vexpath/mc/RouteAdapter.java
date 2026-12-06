package vexpath.mc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import vexpath.core.BotBrain;
import vexpath.core.CombatState;
import vexpath.core.Rng;
import vexpath.core.RouteChooser;
import vexpath.mc.mixin.VexNavFieldAccess;
import vexpath.mc.mixin.VexNavStatics;

import java.util.List;

/**
 * Per-bot route diversification on top of VexNav's shared flow field.
 *
 * VexNav.waypoint() hands every bot with a nearby goal the field's single argmin pointer. We leave the field, its
 * background build and its caching completely alone and only change WHICH strictly-downhill neighbour each bot steps
 * toward, and only for plain flat steps. Jumps, climbs, doors, water, drops and anything unusual keep VexNav's answer.
 */
public final class RouteAdapter {
    private static final FieldView VIEW = new FieldView();

    private RouteAdapter() {}

    /** @return a replacement waypoint, or null to keep VexNav's own */
    public static Vec3 diversify(ServerPlayer bot, Vec3 goal) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.independentRoutes || Guard.broken("routes")) return null;

        Stats.fired(Stats.Hook.ROUTE);
        BotBrain b = VexPathRuntime.brain(bot);
        final long now = VexPathRuntime.tick;
        if (b.recovering(now)) { b.lastCallTick = now; return null; }

        // --- locate the field VexNav would use (same rule as VexNav.best) ---
        BlockPos goalCell = BlockPos.containing(goal);
        int bx = (int) Math.floor(bot.getX()), bz = (int) Math.floor(bot.getZ());
        int by = (int) Math.floor(bot.getY() + 0.5);
        VexNavFieldAccess best = null;
        double bestD = 16.0;
        List<?> fields = VexNavStatics.vexpath$fields();
        for (Object o : fields) {
            VexNavFieldAccess f = (VexNavFieldAccess) o;
            if (f.vexpath$level() != bot.level()) continue;
            int lx = bx - f.vexpath$ox(), ly = (int) Math.floor(bot.getY()) - f.vexpath$oy(), lz = bz - f.vexpath$oz();
            if (lx < 0 || ly < 0 || lz < 0 || lx >= FieldView.W || lz >= FieldView.W || ly >= f.vexpath$h()) continue;
            double d = f.vexpath$goal().distSqr(goalCell);
            if (d <= bestD && (best == null || d < bestD || f.vexpath$builtTick() > best.vexpath$builtTick())) {
                best = f;
                bestD = d;
            }
        }
        if (best == null) return null;

        final int ox = best.vexpath$ox(), oy = best.vexpath$oy(), oz = best.vexpath$oz();
        FieldView view = VIEW.set(best);

        // --- where is the bot in the field ---
        int cur = -1;
        for (int d = 0; d <= 4; d++) {
            int lx = bx - ox, ly = by - d - oy, lz = bz - oz;
            if (lx < 0 || lz < 0 || ly < 0 || lx >= FieldView.W || lz >= FieldView.W || ly >= view.h) continue;
            int i = (ly * FieldView.W + lz) * FieldView.W + lx;
            if (view.dist[i] != Integer.MAX_VALUE) { cur = i; break; }
        }
        if (cur < 0) return null;
        final int cx = cur % FieldView.W, cz = (cur / FieldView.W) % FieldView.W, cy = cur / (FieldView.W * FieldView.W);

        // --- the field's own (shared) step: only diversify plain flat single-cell steps ---
        int first = best.vexpath$next()[cur];
        if (first < 0) return null;
        int sdx = (first % FieldView.W) - cx, sdz = ((first / FieldView.W) % FieldView.W) - cz;
        int sdy = first / (FieldView.W * FieldView.W) - cy;
        if (sdy != 0 || (sdx == 0 && sdz == 0) || Math.abs(sdx) > 1 || Math.abs(sdz) > 1) return null;
        if (!view.flat(cx, cy, cz)) return null;

        // --- stuck detection: a diversion that does not move the bot is remembered and avoided ---
        double px = bot.getX(), pz = bot.getZ();
        if (b.lastCallTick != BotBrain.NEVER && now - b.lastCallTick > 5) b.lastX = Double.NaN; // was paused/not chasing
        if (Double.isNaN(b.lastX)) {
            b.lastX = px; b.lastZ = pz; b.stuckSampleAt = now;
        } else if (now - b.stuckSampleAt >= 12) {
            double moved = Math.hypot(px - b.lastX, pz - b.lastZ);
            if (cfg.navMemory && b.hasChoice && moved < 0.15 && bot.onGround()) {
                b.noteFailure(Rng.packCell(ox + cx + b.chosenDx, oy + cy, oz + cz + b.chosenDz), now);
                if (b.recovering(now)) { b.lastCallTick = now; b.lastX = Double.NaN; return null; }
            }
            b.lastX = px; b.lastZ = pz; b.stuckSampleAt = now;
        }
        b.lastCallTick = now;
        b.state = CombatState.NAVIGATING;

        // --- choose (cached; re-decided on entering a new cell or every few ticks, within a per-tick budget) ---
        long cellKey = Rng.packCell(ox + cx, oy + cy, oz + cz);
        boolean sameCell = b.hasChoice && b.chosenCell == cellKey;
        boolean fresh = sameCell && now - b.chosenAt < cfg.routeRecheckTicks + (b.slot & 3);
        if (!fresh) {
            if (VexPathRuntime.decisionsThisTick >= cfg.maxRouteDecisionsPerTick) {
                if (!sameCell) return null;        // over budget and nothing cached for this cell: VexNav's step
            } else {
                VexPathRuntime.decisionsThisTick++;
                if (!RouteChooser.choose(b, view, cx, cy, cz, sdx, sdz, now, VexPathRuntime.GRID,
                        ox, oy, oz, cfg.routeSlackScale, cfg.navMemory)) {
                    b.hasChoice = false;
                    return null;
                }
            }
        }

        int dx = b.chosenDx, dz = b.chosenDz;
        // cached choices are re-validated against the field as it stands now (fields are rebuilt every ~40 ticks)
        int dCur = view.dist(cx, cy, cz), dn = view.dist(cx + dx, cy, cz + dz);
        if (!view.flat(cx + dx, cy, cz + dz) || dn >= dCur) { b.hasChoice = false; return null; }

        int steps = RouteChooser.lookAhead(view, cx, cy, cz, dx, dz, cfg.lookAheadCells);
        Stats.effect(Stats.Hook.ROUTE);
        return new Vec3(ox + cx + dx * steps + 0.5, oy + cy, oz + cz + dz * steps + 0.5);
    }
}
