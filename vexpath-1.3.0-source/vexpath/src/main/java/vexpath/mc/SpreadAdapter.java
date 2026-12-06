package vexpath.mc;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import vexpath.core.ApproachPlanner;
import vexpath.core.BotBrain;
import vexpath.core.CombatState;

/** Per-bot approach lane, in place of ChaseSpread's shared per-target plan. */
public final class SpreadAdapter {
    private static final double[] OUT = new double[2];

    private SpreadAdapter() {}

    /** @return the goal offset for this bot, or null for "no offset" (VexBot treats null exactly like that) */
    public static Vec3 offset(ServerPlayer bot, LivingEntity target, double dist) {
        if (target == null) return null;
        VexPathConfig cfg = VexPathConfig.get();
        Stats.fired(Stats.Hook.LANE);
        BotBrain b = VexPathRuntime.brain(bot);
        if (dist > ApproachPlanner.NEAR_AT && b.state != CombatState.NAVIGATING) b.state = CombatState.APPROACHING;
        boolean any = ApproachPlanner.offset(b, bot.getX(), bot.getZ(), target.getX(), target.getZ(), dist, b.reach,
                VexPathRuntime.tick, VexPathRuntime.GRID, cfg.spreadRadius, cfg.spreadMax, OUT);
        if (any) Stats.effect(Stats.Hook.LANE);
        return any ? new Vec3(OUT[0], 0.0, OUT[1]) : null;
    }

    /** Called at the start of every tickMeleeExchange with VexBot's attackRange so slots always lie inside melee reach. */
    public static void noteReach(ServerPlayer bot, double attackRange) {
        if (!(attackRange >= 1.0 && attackRange <= 12.0)) return;
        VexPathRuntime.brain(bot).reach = attackRange;
    }
}
