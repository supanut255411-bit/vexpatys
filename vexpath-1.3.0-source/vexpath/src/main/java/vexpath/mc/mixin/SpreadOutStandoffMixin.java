package vexpath.mc.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vexpath.mc.MovementAdapter;

/**
 * For 100+ teams SpreadOut.standoffFor() returns a slot ~10 blocks from the target and the controller walks there through
 * a branch that never sprints or hops. If the bot is still far from that slot we return null instead, so it takes VexBot's
 * normal approach (which sprints and hops); inside the exit distance the standoff takes over again (with hysteresis).
 * Kept in its own class so a problem with the engagement hook cannot disable this one.
 */
@Mixin(targets = "vexbot.bot.ai.SpreadOut", remap = false)
public abstract class SpreadOutStandoffMixin {
    @Inject(method = "standoffFor", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void vexpath$farBotsApproachNormally(ServerPlayer bot, String botName, LivingEntity target,
                                                        CallbackInfoReturnable<Vec3> cir) {
        Vec3 slot = cir.getReturnValue();
        if (slot == null) return;
        if (MovementAdapter.dropFarStandoff(bot, slot)) cir.setReturnValue(null);
    }
}
