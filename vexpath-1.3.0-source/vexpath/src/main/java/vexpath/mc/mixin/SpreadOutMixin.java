package vexpath.mc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import vexpath.mc.Guard;
import vexpath.mc.PerBotEngagedMap;
import vexpath.mc.VexPathConfig;

import java.util.Map;

/**
 * Stock SpreadOut keeps ONE "ENGAGED" timestamp per team: the moment any bot is hurt or within 5 blocks of the target,
 * every bot of the (100+) team is released from its standoff for 100 ticks. Every access to that map inside
 * standoffFor() is routed to a per-bot facade instead (PerBotEngagedMap), so the flag can never cross between bots.
 * Wrapping the static-field read (rather than counting Map.get/put ordinals) is independent of bytecode order.
 */
@Mixin(targets = "vexbot.bot.ai.SpreadOut", remap = false)
public abstract class SpreadOutMixin {
    @WrapOperation(
            method = "standoffFor",
            at = @At(value = "FIELD", target = "Lvexbot/bot/ai/SpreadOut;ENGAGED:Ljava/util/Map;", opcode = Opcodes.GETSTATIC, remap = false),
            require = 0, remap = false)
    private static Map<String, Long> vexpath$perBotEngaged(Operation<Map<String, Long>> original,
                                                           @Local(argsOnly = true) ServerPlayer bot,
                                                           @Local long now) {
        Map<String, Long> real = original.call();
        VexPathConfig cfg = VexPathConfig.get();
        if (!cfg.enabled || !cfg.independentEngagement || Guard.broken("engagement")) return real;
        try {
            return PerBotEngagedMap.INSTANCE.bind(bot, now);
        } catch (Throwable t) {
            Guard.fail("engagement", t);
            return real;
        }
    }
}
