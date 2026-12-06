package vexpath.mc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vexpath.mc.MovementAdapter;

/**
 * Bridging personality. VexBot builds only after VexNav.noRoute() has been true for 20 straight ticks (never in combat, only
 * with blocks in the inventory). We add a personal patience first: returning false makes VexBot reset its counter, so the
 * wait is purely additive and the original safety conditions are untouched.
 */
@Mixin(targets = "vexbot.bot.ai.PathFollower", remap = false)
public abstract class PathFollowerBridgeMixin {
    @WrapOperation(method = "reactiveChase",
            at = @At(value = "INVOKE", target = "Lvexbot/nav/VexNav;noRoute", remap = false),
            require = 0, remap = false)
    private boolean vexpath$bridgePatience(ServerPlayer who, Vec3 goal, Operation<Boolean> original) {
        boolean vexNavSays = original.call(who, goal);
        return MovementAdapter.noRoute(who, vexNavSays);
    }
}
