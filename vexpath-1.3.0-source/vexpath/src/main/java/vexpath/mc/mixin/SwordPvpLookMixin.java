package vexpath.mc.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vexpath.core.Attention;
import vexpath.core.BotBrain;
import vexpath.mc.Guard;
import vexpath.mc.Stats;
import vexpath.mc.VexPathConfig;
import vexpath.mc.VexPathRuntime;

/**
 * SwordPvpController.lookAtTarget() runs every chase tick, so the head never leaves the enemy. Beyond attentionBeyond
 * blocks we replace it with a per-bot attention model (travel direction, personal glances, short scans). During a TARGET
 * glance, or inside attentionBeyond, we return without cancelling and VexBot's own look runs untouched.
 */
@Mixin(targets = "vexbot.bot.ai.SwordPvpController", remap = false)
public abstract class SwordPvpLookMixin {
    @Shadow(remap = false) @Final private ServerPlayer bot;
    @Shadow(remap = false) private LivingEntity target;

    @Inject(method = "lookAtTarget", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void vexpath$attention(CallbackInfo ci) {
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.attention || this.target == null || Guard.broken("attention")) return;
        try {
            Stats.fired(Stats.Hook.ATTENTION);
            BotBrain b = VexPathRuntime.brain(this.bot);
            double dist = this.bot.distanceTo(this.target);
            Attention.Mode mode = Attention.decide(b, dist, VexPathRuntime.tick, cfg.attentionBeyond);
            if (mode == Attention.Mode.TARGET) return;

            float body = this.bot.getYRot();
            float want = mode == Attention.Mode.OBSERVE ? Attention.wrap(body + Attention.observeOffset(b)) : body;
            this.bot.setYHeadRot(Attention.step(this.bot.getYHeadRot(), want, b.p.turnSpeed));
            float pitchWant = mode == Attention.Mode.OBSERVE ? 0f : 4f;
            this.bot.setXRot(Attention.step(this.bot.getXRot(), pitchWant, b.p.turnSpeed * 0.5f));
            Stats.effect(Stats.Hook.ATTENTION);
            ci.cancel();
        } catch (Throwable t) {
            Guard.fail("attention", t);
        }
    }
}
