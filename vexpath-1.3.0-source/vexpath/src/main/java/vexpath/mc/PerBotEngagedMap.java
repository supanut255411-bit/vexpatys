package vexpath.mc;

import net.minecraft.server.level.ServerPlayer;
import vexpath.core.BotBrain;
import vexpath.core.Engagement;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.Set;

/**
 * Stand-in for VexBot SpreadOut.ENGAGED (a team-wide Map<String teamName, Long tick>) used only inside standoffFor().
 *  - put(): stock code means "THIS bot is hurt / in contact". We record that for this bot only and never touch the
 *           team flag, so no other bot is affected.
 *  - get(): stock code means "has anyone on the team engaged in the last 100 ticks". We answer for THIS bot only,
 *           using Engagement (its own contact, or a fight it has observed nearby plus its own reaction delay).
 * One reused instance, re-bound before every use; server thread only.
 */
public final class PerBotEngagedMap extends AbstractMap<String, Long> {
    public static final PerBotEngagedMap INSTANCE = new PerBotEngagedMap();

    private ServerPlayer bot;
    private BotBrain brain;
    private long theirNow;

    private PerBotEngagedMap() {}

    public PerBotEngagedMap bind(ServerPlayer bot, long theirNow) {
        this.bot = bot;
        this.brain = VexPathRuntime.brain(bot);
        this.theirNow = theirNow;
        return this;
    }

    @Override
    public Long get(Object key) {
        Stats.fired(Stats.Hook.ENGAGEMENT);
        int near = VexPathRuntime.ENGAGED_GRID.countWithin(bot.getX(), bot.getZ(), Engagement.PERCEPTION, brain.slot);
        // VexBot treats (its now - value) in [0,100) as "released from standoff": answer with ITS clock value.
        boolean released = Engagement.released(brain, VexPathRuntime.tick, near);
        if (released) Stats.effect(Stats.Hook.ENGAGEMENT);
        return released ? Long.valueOf(theirNow) : null;
    }

    @Override
    public Long put(String key, Long value) {
        brain.engagedTick = VexPathRuntime.tick;
        VexPathRuntime.ENGAGED_GRID.register(brain.slot, bot.getX(), bot.getZ());
        return null;
    }

    @Override
    public Set<Entry<String, Long>> entrySet() { return Collections.emptySet(); }
}
