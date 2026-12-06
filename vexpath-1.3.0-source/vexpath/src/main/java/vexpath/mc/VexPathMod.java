package vexpath.mc;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class VexPathMod implements ModInitializer {
    public static final String MOD_ID = "vexpath";
    public static final Logger LOGGER = LoggerFactory.getLogger("VexPath");

    @Override
    public void onInitialize() {
        VexPathConfig.load();

        FabricLoader.getInstance().getModContainer("vexbot").ifPresent(c -> {
            String v = c.getMetadata().getVersion().getFriendlyString();
            if (!v.startsWith("3.2.5")) {
                LOGGER.warn("VexPath was written against VexBot 3.2.5 but found {}. Hooks that no longer match are skipped, not forced.", v);
            } else {
                LOGGER.info("VexPath found VexBot {}", v);
            }
        });

        ServerTickEvents.START_SERVER_TICK.register(VexPathRuntime::onTickStart);
        // Bots are ServerPlayers; drop all per-bot state the moment one leaves a level.
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof ServerPlayer p) VexPathRuntime.remove(p.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> VexPathRuntime.clear());
        LOGGER.info("VexPath loaded (per-bot routes, lanes, engagement, attention). Config: config/vexpath.json (hot-reloaded)");
    }
}
