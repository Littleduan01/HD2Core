package com.myhd2.hd2core.mission;

import com.myhd2.hd2core.bridge.PdcBridgeClient;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.myhd2.hd2core.HD2Core;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Read-only Worker layout. World identity and data are published before the Worker sends READY. */
@EventBusSubscriber(modid = HD2Core.MODID)
public record MissionWorldLayout(UUID missionId, UUID owner, long layoutSeed, double centerX, double centerZ,
                                 int mapRadius, Site dropZone, Site extractionSite, List<Objective> objectives,
                                 List<SceneryDevice> sceneryDevices, List<Landmark> landmarks, OperationPlan operation) {
    private static final Map<ResourceKey<Level>, Cached> CACHE = new HashMap<>();
    private static final String PREFIX = "mission_";
    private static final int MAX_JSON_LENGTH = 8192;

    public MissionWorldLayout {
        objectives = List.copyOf(objectives);
        sceneryDevices = List.copyOf(sceneryDevices);
        landmarks = List.copyOf(landmarks);
    }

    public MissionWorldLayout(UUID missionId, UUID owner, long layoutSeed, double centerX, double centerZ,
                              int mapRadius, Site dropZone, Site extractionSite, List<Objective> objectives,
                              List<SceneryDevice> sceneryDevices) {
        this(missionId, owner, layoutSeed, centerX, centerZ, mapRadius, dropZone, extractionSite,
                objectives, sceneryDevices, List.of());
    }

    public MissionWorldLayout(UUID missionId, UUID owner, long layoutSeed, double centerX, double centerZ,
                              int mapRadius, Site dropZone, Site extractionSite, List<Objective> objectives,
                              List<SceneryDevice> sceneryDevices, List<Landmark> landmarks) {
        this(missionId,owner,layoutSeed,centerX,centerZ,mapRadius,dropZone,extractionSite,objectives,
                sceneryDevices,landmarks,null);
    }

    public record Site(int x, int padY, int z, String facing) {
        public BlockPos feet() {
            return new BlockPos(x, padY + 1, z);
        }
    }

    public record Objective(String slotId, String definitionId, String category, BlockPos anchor,
                            String facing, BlockPos terminal, BlockPos valve) {}

    public record SceneryDevice(String block, BlockPos position) {}

    public record Landmark(String id, BlockPos anchor) {}

    public boolean contains(double x, double z) {
        return x >= centerX - mapRadius && x < centerX + mapRadius
                && z >= centerZ - mapRadius && z < centerZ + mapRadius;
    }

    /** Server-thread accessor. Debug worlds without a Worker layout still use their existing paths. */
    public static MissionWorldLayout get(ServerLevel level) {
        if (level == null || !level.dimension().location().getPath().startsWith(PREFIX)) return null;
        Access access = BukkitAccess.INSTANCE;
        boolean viaBridge = PdcBridgeClient.available();
        if (access == null && !viaBridge) return null;

        var dimension = level.dimension();
        Cached cached = CACHE.get(dimension);
        if (cached != null && cached.level().get() == level
                && (cached.layout() != null || level.getGameTime() < cached.retryAt())) return cached.layout();

        MissionWorldLayout layout = null;
        try {
            String identity, json;
            if (viaBridge) {
                identity = PdcBridgeClient.worldGet(level, "hd2game:mission_identity");
                json = PdcBridgeClient.worldGet(level, "hd2game:mission_layout");
            } else {
                Object data = access.container().invoke(access.world().invoke(level));
                identity = access.read(data, access.identity());
                json = access.read(data, access.layout());
            }
            if (identity != null && json != null) layout = decode(dimension.location().getPath(), identity, json);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Older or incomplete worlds have no usable generated layout.
        }
        CACHE.put(dimension, new Cached(new WeakReference<>(level), layout, level.getGameTime() + 20));
        return layout;
    }

    public static MissionWorldLayout decode(String worldPath, String identity, String json) {
        if (identity.length() != 73 || identity.charAt(36) != '/' || json.length() > MAX_JSON_LENGTH) {
            throw new IllegalArgumentException("Invalid Worker layout envelope");
        }
        UUID mission = UUID.fromString(identity.substring(0, 36));
        UUID owner = UUID.fromString(identity.substring(37));
        if (!identity.equals(mission + "/" + owner) || !worldPath.equals(PREFIX + identity.substring(0, 8))) {
            throw new IllegalArgumentException("Layout identity does not match the mission world");
        }
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        int schema=integer(root,"schemaVersion");
        if ((schema!=1 && schema!=2) || !root.get("missionId").getAsString().equals(mission.toString()))
            throw new IllegalArgumentException("Worker mission schema or id mismatch");
        OperationPlan operation=schema==2?OperationPlan.validate(root):null;
        if (operation!=null) root=root.getAsJsonObject("plan");
        if (!root.get("mapPreset").getAsString().equals("STANDARD") || integer(root, "mapRadius") != 256
                || root.get("centerX").getAsDouble() != .5 || root.get("centerZ").getAsDouble() != .5) {
            throw new IllegalArgumentException("Unsupported Worker mission layout");
        }
        Site drop = site(root.getAsJsonObject("dropZone"));
        Site extract = site(root.getAsJsonObject("extractionSite"));
        var entries = root.getAsJsonArray("objectives");
        if (entries.isEmpty() || entries.size() > 8) throw new IllegalArgumentException("Invalid objective count");
        List<Objective> objectives = new ArrayList<>(entries.size());
        var slots = new HashSet<String>();
        for (JsonElement item : entries) {
            var node = item.getAsJsonObject();
            String slot = node.get("slotId").getAsString();
            String definition = node.get("definitionId").getAsString();
            String category = node.get("category").getAsString();
            if (slot.length() > 40 || slot.isBlank() || !slots.add(slot)
                    || operation==null && !(definition.equals("hd2objectives:radar_station") || definition.equals("hd2objectives:terminid_nest"))
                    || !(category.equals("primary") || category.equals("secondary"))) {
                throw new IllegalArgumentException("Invalid layout objective " + slot);
            }
            BlockPos anchor = position(node, "anchorY");
            BlockPos terminal = node.has("terminal") ? position(node.getAsJsonObject("terminal"), "y") : null;
            BlockPos valve = node.has("valve") ? position(node.getAsJsonObject("valve"), "y") : null;
            objectives.add(new Objective(slot, definition, category, anchor, facing(node), terminal, valve));
        }
        List<SceneryDevice> devices = new ArrayList<>();
        if (root.has("sceneryDevices")) {
            var entriesByPosition = root.getAsJsonArray("sceneryDevices");
            if (entriesByPosition.size() > 24) throw new IllegalArgumentException("Too many scenery devices");
            var cells = new HashSet<BlockPos>();
            for (JsonElement item : entriesByPosition) {
                var device = item.getAsJsonObject();
                String block = device.get("block").getAsString();
                BlockPos pos = position(device.getAsJsonObject("pos"), "y");
                if ((!block.equals("hd2objectives:terminal") && !block.equals("hd2objectives:industrial_valve"))
                        || !cells.add(pos)) {
                    throw new IllegalArgumentException("Invalid scenery device");
                }
                devices.add(new SceneryDevice(block, pos));
            }
        }
        List<Landmark> landmarks = new ArrayList<>();
        if (root.has("landmarks")) {
            var arr = root.getAsJsonArray("landmarks");
            if (arr.size() > 24) throw new IllegalArgumentException("Too many landmarks");
            for (JsonElement item : arr) {
                var obj = item.getAsJsonObject();
                String id = obj.get("id").getAsString();
                if (id.isBlank() || id.length() > 64) continue;
                BlockPos anchor = position(obj.getAsJsonObject("anchor"), "padY");
                landmarks.add(new Landmark(id, anchor));
            }
        }
        return new MissionWorldLayout(mission, owner, root.get("layoutSeed").getAsBigDecimal().longValueExact(),
                .5, .5, 256, drop, extract, objectives, devices, landmarks, operation);
    }

    private static Site site(JsonObject object) {
        BlockPos pad = position(object, "padY");
        return new Site(pad.getX(), pad.getY(), pad.getZ(), facing(object));
    }

    private static String facing(JsonObject object) {
        String value = object.has("facing") ? object.get("facing").getAsString() : "north";
        return switch (value) {
            case "north", "south", "west", "east" -> value;
            default -> throw new IllegalArgumentException("Invalid layout direction");
        };
    }

    private static BlockPos position(JsonObject object, String yKey) {
        int x = integer(object, "x"), y = integer(object, yKey), z = integer(object, "z");
        if (x < -256 || x > 256 || z < -256 || z > 256 || y < 55 || y > 132) {
            throw new IllegalArgumentException("Layout position is outside the generated playable area");
        }
        return new BlockPos(x, y, z);
    }

    private static int integer(JsonObject object, String key) {
        return object.get(key).getAsBigDecimal().intValueExact();
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) CACHE.remove(level.dimension());
    }

    @SubscribeEvent
    public static void reap(ServerTickEvent.Post event) {
        if ((event.getServer().getTickCount() & 63) != 0) return;
        CACHE.entrySet().removeIf(entry -> {
            ServerLevel previous = entry.getValue().level().get();
            return previous == null || previous != event.getServer().getLevel(entry.getKey());
        });
    }

    @SubscribeEvent
    public static void clear(ServerStoppedEvent event) {
        CACHE.clear();
    }

    /** One-way acknowledgement. Only an exact Worker challenge may be answered. */
    public void acknowledge(ServerLevel level, boolean ready) {
        if (operation==null || get(level)!=this) return;
        if (PdcBridgeClient.available()) {
            try {
                String accPdc = "hd2game:objective_validation";
                String key = missionId + "/" + operation.digest();
                if (("CHECK/" + key).equals(PdcBridgeClient.worldGet(level, accPdc)))
                    PdcBridgeClient.worldSet(level, accPdc, (ready ? "READY/" : "REJECT/") + key);
            } catch (RuntimeException ignored) {}
            return;
        }
        Access a=BukkitAccess.INSTANCE;
        if (a==null) return;
        try {
            Object data=a.container.invoke(a.world.invoke(level));
            String key=missionId+"/"+operation.digest();
            if (("CHECK/"+key).equals(a.read(data,a.acceptance)))
                a.set.invoke(data,a.acceptance,a.string,(ready?"READY/":"REJECT/")+key);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // No ACK means no transfer. The Worker releases its reservation on timeout.
        }
    }

    private record Cached(WeakReference<ServerLevel> level, MissionWorldLayout layout, long retryAt) {}

    private static final class BukkitAccess {
        private static final Access INSTANCE = lookup();

        private static Access lookup() {
            try {
                Method world = ServerLevel.class.getMethod("getWorld");
                ClassLoader loader = world.getReturnType().getClassLoader();
                Class<?> key = Class.forName("org.bukkit.NamespacedKey", false, loader);
                Class<?> type = Class.forName("org.bukkit.persistence.PersistentDataType", false, loader);
                Class<?> container = Class.forName("org.bukkit.persistence.PersistentDataContainer", false, loader);
                Method fromString = key.getMethod("fromString", String.class);
                return new Access(world, world.getReturnType().getMethod("getPersistentDataContainer"),
                        container.getMethod("get", key, type), type.getField("STRING").get(null),
                        fromString.invoke(null, "hd2game:mission_identity"),
                        fromString.invoke(null, "hd2game:mission_layout"),
                        container.getMethod("set",key,type,Object.class),
                        fromString.invoke(null,"hd2game:objective_validation"));
            } catch (ReflectiveOperationException | LinkageError e) {
                return null;
            }
        }
    }

    private record Access(Method world, Method container, Method get, Object string, Object identity, Object layout, Method set, Object acceptance) {
        String read(Object data, Object key) throws ReflectiveOperationException {
            return (String) get.invoke(data, key, string);
        }
    }
}
