package com.myhd2.hd2core.mission;

import com.myhd2.hd2core.HD2Core;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dependency-free mission-local signals shared between HD2Mission, HD2Objectives,
 * and HD2Enemies patrol guidance. Stores only ResourceKeys and String slot IDs.
 */
@EventBusSubscriber(modid = HD2Core.MODID)
public final class MissionPatrolSignals {

    private static final Set<ResourceKey<Level>> EXTRACTION_CALLED = ConcurrentHashMap.newKeySet();
    private static final Map<ResourceKey<Level>, Set<String>> DONE_SLOTS = new ConcurrentHashMap<>();

    private MissionPatrolSignals() {}

    public static void setExtractionCalled(ResourceKey<Level> dimension, boolean called) {
        if (dimension == null) return;
        if (called) EXTRACTION_CALLED.add(dimension);
        else EXTRACTION_CALLED.remove(dimension);
    }

    public static boolean isExtractionCalled(ResourceKey<Level> dimension) {
        return dimension != null && EXTRACTION_CALLED.contains(dimension);
    }

    public static void markSlotDone(ResourceKey<Level> dimension, String slotId) {
        if (dimension == null || slotId == null || slotId.isBlank()) return;
        DONE_SLOTS.computeIfAbsent(dimension, k -> ConcurrentHashMap.newKeySet()).add(slotId);
    }

    public static boolean isSlotDone(ResourceKey<Level> dimension, String slotId) {
        if (dimension == null || slotId == null) return false;
        Set<String> set = DONE_SLOTS.get(dimension);
        return set != null && set.contains(slotId);
    }

    public static void clear(ResourceKey<Level> dimension) {
        if (dimension == null) return;
        EXTRACTION_CALLED.remove(dimension);
        DONE_SLOTS.remove(dimension);
    }

    public static void clearAll() {
        EXTRACTION_CALLED.clear();
        DONE_SLOTS.clear();
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            clear(level.dimension());
        }
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        clearAll();
    }
}
