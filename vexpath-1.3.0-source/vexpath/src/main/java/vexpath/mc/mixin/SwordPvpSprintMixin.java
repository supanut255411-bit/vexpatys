package vexpath.mc.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vexpath.mc.MovementAdapter;
import vexpath.mc.SpreadAdapter;

/**
 * WHY BOTS WALKED (branch 1): during a fight's first 100 ticks (restarting whenever the target changes) the approach is the
 * "opening walk". ApproachStyle.shouldSprint() is true only within 5-11 blocks and shouldHop() only within 10, and
 * BunnyHopController hops only while sprinting. We ADD sprint/hop beyond a distance per the bot's personality; VexBot's
 * own answer is never removed.
 */
@Mixin(targets = "vexbot.bot.ai.SwordPvpController", remap = false)
public abstract class SwordPvpSprintMixin {
    @Shadow(remap = false) @Final private ServerPlayer bot;
    @Shadow(remap = false) private double dist;
    @Shadow(remap = false) private double attackRange;

    @ModifyExpressionValue(method = "tickMeleeExchange",
            at = @At(value = "INVOKE", target = "Lvexbot/bot/ai/ApproachStyle;shouldSprint(DD)Z", remap = false),
            require = 0, remap = false)
    private boolean vexpath$sprintFar(boolean original) {
        return MovementAdapter.sprint(this.bot, this.dist, original);
    }

    @ModifyExpressionValue(method = "tickMeleeExchange",
            at = @At(value = "INVOKE", target = "Lvexbot/bot/ai/ApproachStyle;shouldHop(D)Z", remap = false),
            require = 0, remap = false)
    private boolean vexpath$hopFar(boolean original) {
        return MovementAdapter.hop(this.bot, this.dist, original);
    }

    /** Slots in ApproachPlanner must stay inside this bot's real melee reach (a team setting), so read it here. */
    @Inject(method = "tickMeleeExchange", at = @At("HEAD"), require = 0, remap = false)
    private void vexpath$noteReach(CallbackInfo ci) {
        try {
            SpreadAdapter.noteReach(this.bot, this.attackRange);
        } catch (Throwable ignored) {
            // reach stays at its 3.0 default; slots are still inside VexBot's default reach
        }
    }
}
