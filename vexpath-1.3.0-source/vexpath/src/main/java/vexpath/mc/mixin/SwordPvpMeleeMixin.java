package vexpath.mc.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import vexpath.mc.MovementAdapter;

/**
 * meleeMove(name, forward, strafe) is the single funnel for melee steering (VexBot's MeleeWallGuard still runs after it).
 * We only adjust the strafe, slightly, away from bots stacked on this one; forward is never touched, so attack spacing,
 * cooldowns and combos stay VexBot's own.
 */
@Mixin(targets = "vexbot.bot.ai.SwordPvpController", remap = false)
public abstract class SwordPvpMeleeMixin {
    @Shadow(remap = false) @Final private ServerPlayer bot;

    @WrapMethod(method = "meleeMove", remap = false)
    private void vexpath$antiStack(String name, float forward, float strafe, Operation<Void> original) {
        original.call(name, forward, MovementAdapter.combatStrafe(this.bot, strafe));
    }
}
