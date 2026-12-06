package vexpath.mc.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import vexpath.core.BotBrain;
import vexpath.mc.Guard;
import vexpath.mc.MovementAdapter;
import vexpath.mc.Stats;
import vexpath.mc.VexPathConfig;
import vexpath.mc.VexPathRuntime;

/**
 * PathFollower.steerStrafe(botPos, steer, facePos) turns the BODY toward facePos (the target) at up to 50 deg/tick and
 * then expresses the walk toward 'steer' as forward/strafe impulses relative to that body. Whenever the waypoint is not
 * in front of the target (any detour around a wall), the bot therefore strafes or walks backward while staring at the
 * enemy: the "walks backward instead of approaching" symptom and the constant target-facing.
 *
 * Fix: while the target is far, the body faces the direction of travel (facePos := steer). Inside faceTargetWithin
 * blocks nothing changes, so melee facing/aim is VexBot's own. A 2-block hysteresis stops flip-flopping at the edge.
 */
@Mixin(targets = "vexbot.bot.ai.PathFollower", remap = false)
public abstract class PathFollowerMixin {
    @Shadow(remap = false) @Final private ServerPlayer bot;

    @WrapMethod(method = "steerStrafe", remap = false)
    private void vexpath$faceTravelWhenFar(Vec3 botPos, Vec3 steer, Vec3 facePos, Operation<Void> original) {
        Vec3 face = facePos;
        VexPathConfig cfg = VexPathConfig.get();
        if (cfg.enabled && !Guard.broken("movement")) {
            try {
                MovementAdapter.onSteer(this.bot, botPos, facePos);
            } catch (Throwable t) {
                Guard.fail("movement", t);
            }
        }
        if (cfg.enabled && cfg.faceMovementWhenFar && facePos != null && facePos != steer && !Guard.broken("facing")) {
            try {
                Stats.fired(Stats.Hook.FACING);
                BotBrain b = VexPathRuntime.brain(this.bot);
                double fdx = facePos.x - botPos.x, fdz = facePos.z - botPos.z;
                double d2 = fdx * fdx + fdz * fdz;
                double edge = cfg.faceTargetWithin;
                double limit = b.facingMovement ? (edge - 1.0) : (edge + 1.0);
                b.facingMovement = d2 > limit * limit;
                if (b.facingMovement) {
                    face = steer;
                    Stats.effect(Stats.Hook.FACING);
                }
            } catch (Throwable t) {
                Guard.fail("facing", t);
            }
        }
        original.call(botPos, steer, face);
    }
}
