package vexpath.mc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import vexpath.core.BotBrain;
import vexpath.core.CombatState;
import vexpath.core.MovementDriver;

/**
 * Minecraft-facing side of MovementDriver: sprint, sprint-jump gate, hunger floor, standoff approach, melee spacing,
 * bridging patience. Every entry point is guarded: on any exception that one feature turns itself off and VexBot's own
 * answer is returned.
 */
public final class MovementAdapter {
    private static final BlockPos.MutableBlockPos SCRATCH = new BlockPos.MutableBlockPos();

    private MovementAdapter() {}

    /** SwordPvpController.tickMeleeExchange: ApproachStyle.shouldSprint(dist, strafe) */
    public static boolean sprint(ServerPlayer bot, double dist, boolean original) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.sprintWhenFar || Guard.broken("sprint")) return original;
        try {
            Stats.fired(Stats.Hook.SPRINT);
            BotBrain b = VexPathRuntime.brain(bot);
            boolean r = MovementDriver.sprint(b, dist, VexPathRuntime.tick, cfg.sprintFarDistance, original);
            if (r != original) {
                Stats.effect(Stats.Hook.SPRINT);
                if (b.state != CombatState.NAVIGATING) b.state = CombatState.PURSUING;
            }
            return r;
        } catch (Throwable t) {
            Guard.fail("sprint", t);
            return original;
        }
    }

    /** SwordPvpController.tickMeleeExchange: ApproachStyle.shouldHop(dist) (matters in SMART hop mode) */
    public static boolean hop(ServerPlayer bot, double dist, boolean original) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.hopWhenFar || Guard.broken("hop")) return original;
        try {
            Stats.fired(Stats.Hook.HOP_SMART);
            boolean r = MovementDriver.hopSmart(VexPathRuntime.brain(bot), dist, VexPathRuntime.tick, cfg.hopFarDistance, original);
            if (r != original) Stats.effect(Stats.Hook.HOP_SMART);
            return r;
        } catch (Throwable t) {
            Guard.fail("hop", t);
            return original;
        }
    }

    /**
     * BunnyHopController.tick: the moment a hop is about to fire (VexBot already checked mode, sprinting and landing
     * safety). Here we add: never jump into a ceiling, and personal hop windows while far from the target.
     */
    public static boolean hopGate(ServerPlayer bot, boolean landingSafe) {
        if (!landingSafe) return false;
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled) return true;
        Stats.fired(Stats.Hook.HOP_GATE);
        boolean ok = true;
        if (cfg.headroomCheck && !Guard.broken("headroom")) {
            try {
                ok = headroomClear(bot);
            } catch (Throwable t) {
                Guard.fail("headroom", t);
            }
        }
        if (ok && cfg.hopWhenFar && !Guard.broken("hop")) {
            try {
                ok = MovementDriver.allowHop(VexPathRuntime.brain(bot), VexPathRuntime.tick);
            } catch (Throwable t) {
                Guard.fail("hop", t);
            }
        }
        if (!ok) Stats.effect(Stats.Hook.HOP_GATE);
        return ok;
    }

    /**
     * Called from every steerStrafe (each chase tick). Keeps a chasing bot sprint-capable and records "far from target".
     * Vanilla (and VexBot's action pack, every tick) cancels sprint for a MOVING survival player with hunger <= 6.
     */
    public static void onSteer(ServerPlayer bot, Vec3 botPos, Vec3 facePos) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled) return;
        if (cfg.sprintFoodFloor > 0 && !Guard.broken("food")) {
            try {
                Stats.fired(Stats.Hook.FOOD);
                FoodData food = bot.getFoodData();
                if (food.getFoodLevel() < cfg.sprintFoodFloor) {
                    food.setFoodLevel(cfg.sprintFoodFloor);
                    Stats.effect(Stats.Hook.FOOD);
                }
            } catch (Throwable t) {
                Guard.fail("food", t);
            }
        }
        if (facePos != null && cfg.hopWhenFar && !Guard.broken("hop")) {
            double dx = facePos.x - botPos.x, dz = facePos.z - botPos.z;
            if (dx * dx + dz * dz > cfg.hopFarDistance * cfg.hopFarDistance) {
                VexPathRuntime.brain(bot).farUntil = VexPathRuntime.tick + 3;
            }
        }
    }

    /**
     * SpreadOut.standoffFor RETURN. Teams of 100+ are sent to a standoff slot through a branch that never sprints and never
     * hops. While a bot is far from its slot we drop the slot (return true) so VexBot's normal approach runs instead.
     */
    public static boolean dropFarStandoff(ServerPlayer bot, Vec3 slot) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.standoffApproach || Guard.broken("standoff")) return false;
        try {
            Stats.fired(Stats.Hook.STANDOFF);
            BotBrain b = VexPathRuntime.brain(bot);
            b.standoffX = slot.x;
            b.standoffZ = slot.z;
            b.standoffTick = VexPathRuntime.tick;
            double sd = Math.hypot(slot.x - bot.getX(), slot.z - bot.getZ());
            boolean far = MovementDriver.standoffFar(b, sd, cfg.standoffFarEnter, cfg.standoffFarExit);
            if (far) Stats.effect(Stats.Hook.STANDOFF);
            return far;
        } catch (Throwable t) {
            Guard.fail("standoff", t);
            return false;
        }
    }

    /** After the standoff chase() call in tickSpecials: keep the bot sprinting toward its slot (VexBot's branch never does). */
    public static void standoffSprint(ServerPlayer bot) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.standoffApproach || Guard.broken("standoffSprint")) return;
        try {
            BotBrain b = VexPathRuntime.brain(bot);
            if (VexPathRuntime.tick - b.standoffTick > 2) return;          // slot info must be from this tick
            Stats.fired(Stats.Hook.STANDOFF_SPRINT);
            double sd = Math.hypot(b.standoffX - bot.getX(), b.standoffZ - bot.getZ());
            if (MovementDriver.standoffSprint(b, sd, VexPathRuntime.tick, 4.0)) {
                bot.setSprinting(true);
                Stats.effect(Stats.Hook.STANDOFF_SPRINT);
            }
        } catch (Throwable t) {
            Guard.fail("standoffSprint", t);
        }
    }

    /** SwordPvpController.meleeMove: returns the strafe to use (VexBot's own, plus a small anti-stacking nudge) */
    public static float combatStrafe(ServerPlayer bot, float strafe) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.combatSpacing || Guard.broken("combat")) return strafe;
        try {
            Stats.fired(Stats.Hook.SPACING);
            BotBrain b = VexPathRuntime.brain(bot);
            float adj = MovementDriver.spacingStrafe(b, VexPathRuntime.GRID, bot.getX(), bot.getZ(), bot.getYRot(),
                    VexPathRuntime.tick, (float) cfg.combatSpacingStrength);
            b.state = adj != 0f ? CombatState.REPOSITIONING : CombatState.ENGAGING;
            if (adj != 0f) Stats.effect(Stats.Hook.SPACING);
            float out = strafe + adj;
            return out > 1f ? 1f : (out < -1f ? -1f : out);
        } catch (Throwable t) {
            Guard.fail("combat", t);
            return strafe;
        }
    }

    /** PathFollower.reactiveChase: VexNav.noRoute(bot, goal). Patience is additive; false makes VexBot reset its counter. */
    public static boolean noRoute(ServerPlayer bot, boolean vexNavSaysNoRoute) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.bridgePatience || Guard.broken("bridge")) return vexNavSaysNoRoute;
        try {
            Stats.fired(Stats.Hook.BRIDGE);
            boolean r = MovementDriver.noRoute(VexPathRuntime.brain(bot), vexNavSaysNoRoute, VexPathRuntime.tick, cfg.bridgePatienceMaxTicks);
            if (r != vexNavSaysNoRoute) Stats.effect(Stats.Hook.BRIDGE);
            return r;
        } catch (Throwable t) {
            Guard.fail("bridge", t);
            return vexNavSaysNoRoute;
        }
    }

    /**
     * A sprint-jump rises ~1.25 blocks: with feet at y, the cell two above (y+2) must be free at the bot's position and
     * one and two blocks ahead along its velocity, or the head hits a ceiling.
     */
    static boolean headroomClear(ServerPlayer bot) {
        Level level = bot.level();
        Vec3 v = bot.getDeltaMovement();
        double len = Math.hypot(v.x, v.z);
        double dx = len > 0.03 ? v.x / len : 0.0, dz = len > 0.03 ? v.z / len : 0.0;
        int y = (int) Math.floor(bot.getY() + 0.01) + 2;
        for (int step = 0; step <= 2; step++) {
            SCRATCH.set((int) Math.floor(bot.getX() + dx * step), y, (int) Math.floor(bot.getZ() + dz * step));
            BlockState st = level.getBlockState(SCRATCH);
            if (!st.getCollisionShape(level, SCRATCH).isEmpty()) return false;
        }
        return true;
    }
}
