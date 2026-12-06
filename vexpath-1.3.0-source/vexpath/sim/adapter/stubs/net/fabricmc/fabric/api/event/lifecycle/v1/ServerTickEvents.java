package net.fabricmc.fabric.api.event.lifecycle.v1; import net.fabricmc.fabric.api.event.Event; import net.minecraft.server.MinecraftServer;
public final class ServerTickEvents { @FunctionalInterface public interface StartTick { void onStartTick(MinecraftServer s); } public static final Event<StartTick> START_SERVER_TICK = null; }
