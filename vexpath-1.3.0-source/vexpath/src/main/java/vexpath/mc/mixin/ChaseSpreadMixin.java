package vexpath.mc.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vexpath.mc.Guard;
import vexpath.mc.SpreadAdapter;
import vexpath.mc.VexPathConfig;

/**
 * Stock ChaseSpread.offsetFor() lazily builds ONE plan per target from every chaser, ranking them against each other
 * each tick, so each bot's offset is a function of all the others. Replaced by a per-bot lane (SpreadAdapter).
 */
@Mixin(targets = "vexbot.bot.ai.ChaseSpread", remap = false)
public abstract class ChaseSpreadMixin {
    @Inject(method = "offsetFor", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void vexpath$ownLane(ServerPlayer bot, LivingEntity target, double dist, CallbackInfoReturnable<Vec3> cir) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.spreadLanes || Guard.broken("lanes")) return;
        try {
            cir.setReturnValue(SpreadAdapter.offset(bot, target, dist));
        } catch (Throwable t) {
            Guard.fail("lanes", t);
        }
    }
}
