package com.myhd2.hd2core.client.camera;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Client camera arbiter.
 *
 * <p>Lives in {@code hd2core.client.camera} so both {@code HD2Mission} and {@code HD2Objectives}
 * (radar valve view) can share the CameraType stack without a cross-module dependency. This class
 * never imports {@code HD2Mission} or {@code HD2Objectives}; per-owner lens providers are registered
 * by the owning mission module.
 *
 * <p>All entry points run on the Minecraft client main thread (render and tick). Synchronization on
 * the small lock only guards stack consistency against unexpected early calls.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientCameraArbiter {
    private ClientCameraArbiter() {
    }

    public enum CameraOwner {
        PELICAN,
        BOARDING,
        STAR_MAP
    }

    /**
     * Explicit override priority, highest first. Matches the pre-merge net outcome of the three
     * Camera.setup TAIL injectors (Sponge Mixin priority 1000 orders BoardCameraMixin ->
     * PelicanCameraMixin -> StarCameraMixin; Star map shoulder and boarding/homecoming cuts cannot
     * overlap with Pelican passenger boarding because StarMapScreen/BoardingScene require the deck
     * and Homecoming/BoardingScene gates guard their own windows).
     */
    private static final List<CameraOwner> PRIORITY = List.of(
            CameraOwner.STAR_MAP, CameraOwner.BOARDING, CameraOwner.PELICAN);

    private static final Map<CameraOwner, LensFrameSource> SOURCES = new EnumMap<>(CameraOwner.class);

    @FunctionalInterface
    public interface LensFrameSource {
        LensFrame frame(Camera camera, Entity entity, float partialTick);
    }

    /**
     * Immutable camera pose result.
     *
     * @param forceDetached   true -> force {@code detached = true} (Boarding / StarCamera); false -> leave detached untouched (Pelican)
     * @param threeAxisRotation true -> setRotation(yaw, pitch, 0); false -> setRotation(yaw, pitch) (Pelican 2-arg overload)
     */
    public record LensFrame(Vec3 eye, float yaw, float pitch, boolean forceDetached, boolean threeAxisRotation) {
        public static LensFrame detached(Vec3 eye, float yaw, float pitch) {
            return new LensFrame(eye, yaw, pitch, true, true);
        }

        public static LensFrame pelican(Vec3 eye, float yaw, float pitch) {
            return new LensFrame(eye, yaw, pitch, false, false);
        }
    }

    /** Bridge implemented by CameraArbiterMixin over its @Shadow methods. */
    public interface CameraFrameSink {
        void applyDetached(boolean detached);

        void applyPosition(Vec3 position);

        void applyRotation(float yaw, float pitch);

        void applyRotation(float yaw, float pitch, float roll);
    }

    public static void registerSource(CameraOwner owner, LensFrameSource source) {
        synchronized (SOURCES) {
            if (source == null) {
                SOURCES.remove(owner);
            } else {
                SOURCES.put(owner, source);
            }
        }
    }

    /** Returns the first non-null frame in explicit priority order. Pure selection; no Camera mutation. */
    public static LensFrame resolveFrame(Camera camera, Entity entity, float partialTick) {
        for (CameraOwner owner : PRIORITY) {
            LensFrameSource source;
            synchronized (SOURCES) {
                source = SOURCES.get(owner);
            }
            if (source == null) continue;
            LensFrame frame = source.frame(camera, entity, partialTick);
            if (frame != null) return frame;
        }
        return null;
    }

    /** Single Camera.setup TAIL entry point replacing the three legacy camera mixins. */
    public static void applyCameraFrame(Camera camera, Entity entity, float partialTick, CameraFrameSink sink) {
        LensFrame frame = resolveFrame(camera, entity, partialTick);
        if (frame == null) return;
        if (frame.forceDetached()) sink.applyDetached(true);
        sink.applyPosition(frame.eye());
        if (frame.threeAxisRotation()) {
            sink.applyRotation(frame.yaw(), frame.pitch(), 0.0F);
        } else {
            sink.applyRotation(frame.yaw(), frame.pitch());
        }
    }

    /**
     * Pure stack/bottom-save state machine for reference-counted CameraType overrides.
     * Idempotent per identity token; when the last token pops, restores the stack-bottom CameraType
     * captured at the first push (which is the user's own camera before entering any scene).
     */
    public static final class CameraTypeStack {
        private final List<Object> order = new ArrayList<>();
        private final IdentityHashMap<Object, CameraType> types = new IdentityHashMap<>();
        private CameraType base;

        /** @return the CameraType the caller should apply now, or null if unchanged. */
        public synchronized CameraType onPush(Object token, CameraType type, CameraType current) {
            if (token == null || type == null) return null;
            if (order.isEmpty()) base = current;
            if (!types.containsKey(token)) {
                order.add(token);
            }
            types.put(token, type);
            CameraType top = types.get(order.get(order.size() - 1));
            return current != top ? top : null;
        }

        /** @return the CameraType the caller should apply now, or null if unchanged / unknown token. */
        public synchronized CameraType onPop(Object token, CameraType current) {
            if (token == null || !types.containsKey(token)) return null;
            types.remove(token);
            for (int i = 0; i < order.size(); i++) {
                if (order.get(i) == token) {
                    order.remove(i);
                    break;
                }
            }
            if (order.isEmpty()) {
                CameraType restore = base != null ? base : current;
                base = null;
                return current != restore ? restore : null;
            }
            CameraType top = types.get(order.get(order.size() - 1));
            return current != top ? top : null;
        }

        public synchronized boolean isEmpty() {
            return order.isEmpty();
        }

        public synchronized int size() {
            return order.size();
        }
    }

    private static final CameraTypeStack TYPE_STACK = new CameraTypeStack();
    private static final Object TYPE_LOCK = new Object();

    public static void pushCameraType(Object token, CameraType type) {
        Minecraft mc = Minecraft.getInstance();
        synchronized (TYPE_LOCK) {
            CameraType apply = TYPE_STACK.onPush(token, type, mc.options.getCameraType());
            if (apply != null && mc.options.getCameraType() != apply) {
                mc.options.setCameraType(apply);
            }
        }
    }

    public static void popCameraType(Object token) {
        Minecraft mc = Minecraft.getInstance();
        synchronized (TYPE_LOCK) {
            CameraType apply = TYPE_STACK.onPop(token, mc.options.getCameraType());
            if (apply != null && mc.options.getCameraType() != apply) {
                mc.options.setCameraType(apply);
            }
        }
    }
}
