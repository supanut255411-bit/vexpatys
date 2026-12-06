package net.fabricmc.fabric.api.event.lifecycle.v1; import net.fabricmc.fabric.api.event.Event; import net.minecraft.server.level.ServerLevel; import net.minecraft.world.entity.Entity;
public final class ServerEntityEvents { @FunctionalInterface public interface Unload { void onUnload(Entity e, ServerLevel w); } public static final Event<Unload> ENTITY_UNLOAD = null; }
