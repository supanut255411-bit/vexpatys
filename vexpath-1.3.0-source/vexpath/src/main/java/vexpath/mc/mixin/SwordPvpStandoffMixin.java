package vexpath.mc.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vexpath.mc.MovementAdapter;

/**
 * WHY A 1000-BOT ARMY NEVER SPRINTED (branch 2): for teams over 100, tickSpecials() sends every bot to a standoff slot with
 * pathFollower.chase(slot, target) and only ever writes sprint=false (on arrival). Nothing turns sprint on, and the hop
 * controller is not ticked there. This keeps a bot sprinting toward its slot. (Far bots are handed back to VexBot's normal
 * approach by SpreadOutStandoffMixin, so this only covers the last stretch.)
 * Only acts right after the standoff chase: holdingStandoff && !atStandoff is true only in that branch.
 */
@Mixin(targets = "vexbot.bot.ai.SwordPvpController", remap = false)
public abstract class SwordPvpStandoffMixin {
    @Shadow(remap = false) @Final private ServerPlayer bot;
    @Shadow(remap = false) private boolean holdingStandoff;
    @Shadow(remap = false) private boolean atStandoff;

    @Inject(method = "tickSpecials",
            at = @At(value = "INVOKE", target = "Lvexbot/bot/ai/PathFollower;chase", shift = At.Shift.AFTER, remap = false),
            require = 0, remap = false)
    private void vexpath$sprintToSlot(CallbackInfo ci) {
        if (this.holdingStandoff && !this.atStandoff) MovementAdapter.standoffSprint(this.bot);
    }
}
