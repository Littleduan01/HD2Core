package com.myhd2.hd2core.client.vfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.myhd2.hd2core.HD2Core;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Central per-frame VFX post-processing coordinator shared across ALL MyHD2 client modules
 * (HD2Weapons explosions, HD2Enemies Bile Titan acid & ricochets, HD2Mission starmap/warp,
 * and future HD2Objectives effects).
 *
 * <p>Modules rendering during {@code Stage.AFTER_LEVEL} submit their emissive drawables and
 * world-space shockwave / heat-haze descriptors here. At {@code EventPriority.LOWEST} of
 * {@code AFTER_LEVEL}, this pipeline flushes ONE single batched Selective Bloom pass and ONE
 * single batched Screen-Space Distortion pass for the entire frame.
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = HD2Core.MODID, value = Dist.CLIENT)
public final class HD2VfxPipeline {

    private static final int MAX_EMISSIVE_PER_FRAME = 64;
    private static final int MAX_DISTORT_PER_FRAME = 32;

    private static final List<Runnable> EMISSIVE_QUEUE = new ArrayList<>(16);
    private static float maxBloomStrength = 0.0F;
    private static final List<HD2ScreenDistortion.WaveRequest> WAVE_QUEUE = new ArrayList<>(8);
    private static final List<HD2ScreenDistortion.HeatRequest> HEAT_QUEUE = new ArrayList<>(8);

    private HD2VfxPipeline() {
    }

    /**
     * Submits an emissive draw pass (run during the frame's single batched Selective Bloom).
     * The runnable executes with the level's {@code modelViewMatrix} already applied and
     * depth-testing against the main depth buffer enabled read-only.
     */
    public static void submitEmissive(Runnable draw, float strength) {
        if (draw == null || strength <= 0.001F || !HD2VfxQuality.bloomEnabled()) {
            return;
        }
        if (EMISSIVE_QUEUE.size() < MAX_EMISSIVE_PER_FRAME) {
            EMISSIVE_QUEUE.add(draw);
            if (strength > maxBloomStrength) {
                maxBloomStrength = strength;
            }
        }
    }

    /**
     * Submits a world-space radial shockwave refraction ring (batched into the frame's single
     * screen-space distortion pass).
     */
    public static void submitShockwave(Vec3 worldCenter, float ringRadiusBlocks, float bandWidthBlocks,
                                       float refractStrength, float chroma, float rimGlow,
                                       float r, float g, float b, boolean heavy) {
        if (worldCenter == null || !HD2VfxQuality.distortionEnabled(heavy)) {
            return;
        }
        if (WAVE_QUEUE.size() < MAX_DISTORT_PER_FRAME) {
            WAVE_QUEUE.add(new HD2ScreenDistortion.WaveRequest(
                    worldCenter, ringRadiusBlocks, bandWidthBlocks,
                    refractStrength, chroma, rimGlow, r, g, b, heavy));
        }
    }

    /**
     * Submits a world-space turbulent heat-haze zone (batched into the same screen-space pass).
     */
    public static void submitHeatHaze(Vec3 worldCenter, float radiusBlocks, float strength, boolean heavy) {
        if (worldCenter == null || strength <= 0.001F || !HD2VfxQuality.distortionEnabled(heavy)) {
            return;
        }
        if (HEAT_QUEUE.size() < MAX_DISTORT_PER_FRAME) {
            HEAT_QUEUE.add(new HD2ScreenDistortion.HeatRequest(worldCenter, radiusBlocks, strength, heavy));
        }
    }

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        clearQueues();
        HD2SelectiveBloom.registerShaders(event);
        HD2ScreenDistortion.registerShaders(event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFlushAfterLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        if (EMISSIVE_QUEUE.isEmpty() && WAVE_QUEUE.isEmpty() && HEAT_QUEUE.isEmpty()) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            RenderTarget main = mc.getMainRenderTarget();
            if (main == null || mc.level == null) {
                return;
            }

            if (!EMISSIVE_QUEUE.isEmpty() && HD2VfxQuality.bloomEnabled() && HD2SelectiveBloom.ready()) {
                var mvStack = RenderSystem.getModelViewStack();
                mvStack.pushMatrix();
                try {
                    mvStack.mul(event.getModelViewMatrix());
                    RenderSystem.applyModelViewMatrix();
                    float clampedStrength = Math.clamp(maxBloomStrength, 0.35F, 1.55F);
                    HD2SelectiveBloom.applyBatchedCombat(main, EMISSIVE_QUEUE, clampedStrength);
                } finally {
                    mvStack.popMatrix();
                    RenderSystem.applyModelViewMatrix();
                }
            }

            if ((!WAVE_QUEUE.isEmpty() || !HEAT_QUEUE.isEmpty()) && HD2ScreenDistortion.ready()) {
                float timeSec = (Util.getMillis() % 1_000_000L) * 0.001F;
                HD2ScreenDistortion.apply(main, event.getCamera().getPosition(),
                        event.getModelViewMatrix(), event.getProjectionMatrix(),
                        timeSec, WAVE_QUEUE, HEAT_QUEUE);
            }
        } finally {
            clearQueues();
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearQueues();
        // Keep FBO pools warm across Velocity server transfers; only destroy on true disconnect.
        if (event.getConnection() == null || !event.getConnection().isConnected()) {
            HD2SelectiveBloom.release();
            HD2ScreenDistortion.release();
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) {
            clearQueues();
        }
    }

    private static void clearQueues() {
        EMISSIVE_QUEUE.clear();
        maxBloomStrength = 0.0F;
        WAVE_QUEUE.clear();
        HEAT_QUEUE.clear();
    }
}
