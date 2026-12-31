package com.myhd2.hd2core.bridge;

import net.minecraft.server.level.ServerLevel;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;

/**
 * Mod/Core-side typed facade over {@link HD2ServiceBridge} for Bukkit PDC operations served directly
 * by HD2Game's plugin handler (no per-call PDC reflection on the mod side). Server-side only classes.
 */
public final class PdcBridgeClient {

    public static final String DOMAIN = "hd2game.pdc";
    public static final String DECK_DOMAIN = "hd2game.deck";

    private static final MethodHandle BUKKIT_WORLD_OF = worldHandle();

    private PdcBridgeClient() {
    }

    private static MethodHandle worldHandle() {
        try {
            MethodHandle mh = MethodHandles.lookup().findVirtual(
                    ServerLevel.class, "getWorld", MethodType.methodType(Object.class));
            return mh.asType(MethodType.methodType(Object.class, Object.class));
        } catch (NoSuchMethodException | IllegalAccessException e) {
            return null;
        }
    }

    public static boolean available() {
        return BUKKIT_WORLD_OF != null && HD2ServiceBridge.isRegistered(DOMAIN);
    }

    public static UUID deckHostFor(UUID playerUuid) {
        Object result = HD2ServiceBridge.call(DECK_DOMAIN, "deckHostFor", HD2ServiceBridge.args("uuid", playerUuid));
        return result instanceof UUID id ? id : null;
    }

    public static String playerGet(UUID playerId, String namespacedKey) {
        return HD2ServiceBridge.callString(DOMAIN, "playerGet",
                HD2ServiceBridge.args("uuid", playerId, "key", namespacedKey));
    }

    /** Sets string value (or removes when value == null) and returns the resulting string (or null). */
    public static String playerSet(UUID playerId, String namespacedKey, String value) {
        return HD2ServiceBridge.callString(DOMAIN, "playerSet",
                HD2ServiceBridge.args("uuid", playerId, "key", namespacedKey, "value", value));
    }

    public static boolean playerRemove(UUID playerId, String namespacedKey) {
        return HD2ServiceBridge.callBoolean(DOMAIN, "playerRemove",
                HD2ServiceBridge.args("uuid", playerId, "key", namespacedKey), false);
    }

    public static String worldGet(ServerLevel level, String namespacedKey) {
        Object bukkitWorld = bukkitWorld(level);
        if (bukkitWorld == null) return null;
        return HD2ServiceBridge.callString(DOMAIN, "worldGet",
                HD2ServiceBridge.args("world", bukkitWorld, "key", namespacedKey));
    }

    public static byte[] worldGetBytes(ServerLevel level, String namespacedKey) {
        Object bukkitWorld = bukkitWorld(level);
        if (bukkitWorld == null) return null;
        Object result = HD2ServiceBridge.call(DOMAIN, "worldGetBytes",
                HD2ServiceBridge.args("world", bukkitWorld, "key", namespacedKey));
        return result instanceof byte[] bytes ? bytes : null;
    }

    /** value == null removes the PDC key. Returns true when handled. */
    public static boolean worldSet(ServerLevel level, String namespacedKey, String value) {
        Object bukkitWorld = bukkitWorld(level);
        if (bukkitWorld == null) return false;
        return HD2ServiceBridge.callBoolean(DOMAIN, "worldSet",
                HD2ServiceBridge.args("world", bukkitWorld, "key", namespacedKey, "value", value), false);
    }

    private static Object bukkitWorld(ServerLevel level) {
        if (level == null || BUKKIT_WORLD_OF == null || !HD2ServiceBridge.isRegistered(DOMAIN)) return null;
        try {
            return BUKKIT_WORLD_OF.invoke(level);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
