package vexpath.mc.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import vexpath.mc.MovementAdapter;

/**
 * BunnyHopController.tick() only reaches landingSafe() when a hop is already due (mode allows it, the bot is sprinting,
 * the hop was not randomly skipped). Answering false there makes VexBot start a fresh hop cycle, exactly as if the landing
 * had been unsafe. We use it to (1) never jump under a low ceiling and (2) apply personal hop windows while far from the
 * target, which also works in ON mode where the SMART gate is bypassed.
 */
@Mixin(targets = "vexbot.bot.ai.BunnyHopController", remap = false)
public abstract class BunnyHopControllerMixin {
    @Shadow(remap = false) @Final private ServerPlayer bot;

    @ModifyExpressionValue(method = "tick",
            at = @At(value = "INVOKE", target = "Lvexbot/bot/ai/BunnyHopController;landingSafe", remap = false),
            require = 0, remap = false)
    private boolean vexpath$hopGate(boolean landingSafe) {
        return MovementAdapter.hopGate(this.bot, landingSafe);
    }
}
