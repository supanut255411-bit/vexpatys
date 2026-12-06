package vexpath.mc.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vexpath.mc.Guard;
import vexpath.mc.VexPathConfig;

/**
 * ROOT CAUSE of "the whole army walks one line": VexNav.waypoint(bot, goal) returns the shared flow field's single
 * argmin step to every bot. We post-process only its RETURN value, per bot (see RouteAdapter). require = 0: if the
 * target does not exist in a different VexBot build, the hook is skipped instead of crashing startup.
 */
@Mixin(targets = "vexbot.nav.VexNav", remap = false)
public abstract class VexNavMixin {
    @Inject(method = "waypoint", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void vexpath$perBotRoute(ServerPlayer bot, Vec3 goal, CallbackInfoReturnable<Vec3> cir) {
        if (cir.getReturnValue() == null) return;
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.independentRoutes || Guard.broken("routes")) return;
        try {
            Vec3 own = vexpath.mc.RouteAdapter.diversify(bot, goal);
            if (own != null) cir.setReturnValue(own);
        } catch (Throwable t) {
            Guard.fail("routes", t);
        }
    }
}
