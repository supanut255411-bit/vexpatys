package vexpath.mc;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import vexpath.core.BotBrain;
import vexpath.core.SpatialGrid;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Owns every BotBrain. Server-thread only (all VexBot bot ticks and our hooks run there).
 * Memory is bounded three ways: removal on entity unload, a time-based sweep, and a hard cap (maxBrains).
 */
public final class VexPathRuntime {
    private VexPathRuntime() {}

    public static long tick;
    public static int decisionsThisTick;

    public static final SpatialGrid GRID = new SpatialGrid(1024);
    public static final SpatialGrid ENGAGED_GRID = new SpatialGrid(256);

    private static final Map<UUID, BotBrain> BRAINS = new HashMap<>();
    private static final ArrayDeque<Integer> FREE_SLOTS = new ArrayDeque<>();
    private static int nextSlot;

    private static final long STALE_AFTER_TICKS = 400;

    public static void onTickStart(MinecraftServer server) {
        tick = server.getTickCount();
        decisionsThisTick = 0;
        GRID.beginTick();
        ENGAGED_GRID.beginTick();
        if (tick % 100 == 0) VexPathConfig.pollReload();
        if (tick % 200 == 0) sweep();
        Stats.log(tick);
    }

    public static BotBrain brain(ServerPlayer p) {
        UUID id = p.getUUID();
        BotBrain b = BRAINS.get(id);
        if (b == null) b = create(id);
        b.lastTouch = tick;
        if (b.gridTick != tick) {
            b.gridTick = tick;
            GRID.register(b.slot, p.getX(), p.getZ());
        }
        return b;
    }

    private static BotBrain create(UUID id) {
        if (BRAINS.size() >= VexPathConfig.get().maxBrains) evictOldest();
        Integer reused = FREE_SLOTS.poll();
        int slot = reused != null ? reused : nextSlot++;
        BotBrain b = new BotBrain(id, slot, tick);
        BRAINS.put(id, b);
        return b;
    }

    public static void remove(UUID id) {
        BotBrain b = BRAINS.remove(id);
        if (b != null) FREE_SLOTS.add(b.slot);
    }

    private static void sweep() {
        Iterator<BotBrain> it = BRAINS.values().iterator();
        while (it.hasNext()) {
            BotBrain b = it.next();
            if (tick - b.lastTouch > STALE_AFTER_TICKS) {
                FREE_SLOTS.add(b.slot);
                it.remove();
            }
        }
    }

    private static void evictOldest() {
        BotBrain oldest = null;
        for (BotBrain b : BRAINS.values()) if (oldest == null || b.lastTouch < oldest.lastTouch) oldest = b;
        if (oldest != null) remove(oldest.id);
    }

    public static void clear() {
        BRAINS.clear();
        FREE_SLOTS.clear();
        nextSlot = 0;
    }

    public static int size() { return BRAINS.size(); }
}
