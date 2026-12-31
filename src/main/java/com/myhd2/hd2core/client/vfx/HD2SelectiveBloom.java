/*
 * Adapted from create-xiaoyu/GOCStrike-Minecraft, StrikeBloom.java
 * 7e28f7a0c9834953e833c145d11c8dfb4f6e039b. Copyright (c) 2026 create-xiaoyu.
 * MIT license in META-INF/licenses/GOCStrike-Minecraft-LICENSE.txt.
 * Unified into HD2Core so starmap/bridge/warp, Bile Titan acid, ricochets, and explosions
 * share a single 5-target separable Gaussian Selective Bloom FBO pool and batch combat passes.
 */
package com.myhd2.hd2core.client.vfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.myhd2.hd2core.HD2Core;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.List;

/**
 * Single project-wide isolated 5-target separable Gaussian Selective Bloom engine.
 * Only supplied emissive geometry reaches the off-screen mask; never samples main color directly.
 */
@OnlyIn(Dist.CLIENT)
public final class HD2SelectiveBloom {

    private static ShaderInstance blurShader;
    private static ShaderInstance compositeShader;
    private static final RenderTarget[] TARGETS = new RenderTarget[5];
    private static boolean disabled;
    private static int allocations;
    private static long lastCombatUseMs;
    private static int checkedDepthTexId = -1;

    private HD2SelectiveBloom() {
    }

    static void registerShaders(RegisterShadersEvent event) {
        release();
        disabled = false;
        blurShader = null;
        compositeShader = null;
        try {
            event.registerShader(new ShaderInstance(
                    event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(HD2Core.MODID, "vfx_bloom_blur"),
                    DefaultVertexFormat.POSITION_TEX), shader -> blurShader = shader);
            event.registerShader(new ShaderInstance(
                    event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(HD2Core.MODID, "vfx_bloom_composite"),
                    DefaultVertexFormat.POSITION_TEX), shader -> compositeShader = shader);
        } catch (IOException | RuntimeException ex) {
            fail(ex);
        }
    }

    private static void fail(Exception ex) {
        disabled = true;
        HD2Core.LOGGER.warn("[HD2Vfx] Unified SelectiveBloom disabled until resource reload", ex);
        release();
    }

    public static int allocations() {
        return allocations;
    }

    public static int targets() {
        return TARGETS[0] == null ? 0 : TARGETS.length;
    }

    public static boolean ready() {
        return !disabled && blurShader != null && compositeShader != null;
    }

    public static void release() {
        checkedDepthTexId = -1;
        if (TARGETS[0] == null) {
            return;
        }
        for (int i = 0; i < TARGETS.length; i++) {
            if (TARGETS[i] != null) {
                TARGETS[i].destroyBuffers();
                TARGETS[i] = null;
            }
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (main != null) {
            main.bindWrite(true);
        }
    }

    /**
     * Safe idle release for callers like starmap/bridge so switching into a mission world
     * never thrashes bloom targets actively used by combat VFX.
     */
    public static void releaseIfIdle() {
        if (System.currentTimeMillis() - lastCombatUseMs < 5000L) {
            return;
        }
        release();
    }

    private static void ensure(int w, int h) {
        if (TARGETS[0] != null && TARGETS[0].width == w && TARGETS[0].height == h) {
            return;
        }
        release();
        for (int i = 0; i < TARGETS.length; i++) {
            int shift = (i + 1) / 2;
            RenderTarget t = new TextureTarget(
                    Math.max(1, w >> shift),
                    Math.max(1, h >> shift),
                    false,
                    Minecraft.ON_OSX);
            t.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            t.setFilterMode(GL11.GL_LINEAR);
            TARGETS[i] = t;
        }
        allocations++;
    }

    /** Immediate selective bloom onto main framebuffer (depth-tested, standard alpha mask). */
    public static void apply(Runnable emissive, float amount) {
        applyTo(Minecraft.getInstance().getMainRenderTarget(), emissive, amount, true);
    }

    /**
     * Immediate selective bloom onto an arbitrary destination RenderTarget (main framebuffer or
     * off-screen WarpCinema FBO). Preserves exact HD2Mission starmap/bridge/warp calibration.
     */
    public static void applyTo(RenderTarget destination, Runnable emissive, float amount, boolean useDepth) {
        if (emissive == null || amount <= 0.001F) return;
        runPass(destination, List.of(emissive), amount, useDepth, false, 1.30F, 0.88F, 0.64F);
    }

    /**
     * Batched per-frame combat bloom: draws EVERY combat emissive layer (explosions, Bile Titan
     * acid, ricochets, etc.) into the shared mask in one pass and executes ONE 4-pass Gaussian blur
     * + composite per frame.
     */
    static void applyBatchedCombat(RenderTarget destination, List<Runnable> emitters, float strength) {
        if (emitters == null || emitters.isEmpty() || strength <= 0.001F) return;
        lastCombatUseMs = System.currentTimeMillis();
        runPass(destination, emitters, strength, true, true, 1.45F, 0.92F, 0.68F);
    }

    private static void runPass(RenderTarget destination, List<Runnable> emitters, float amount,
                                boolean useDepth, boolean additiveMask,
                                float blurSpread, float tap1Weight, float tap2Weight) {
        if (disabled || blurShader == null || compositeShader == null || destination == null) {
            return;
        }
        if (destination.width < 2 || destination.height < 2) {
            return;
        }
        if (useDepth && destination.getDepthTextureId() <= 0) {
            return;
        }

        ShaderInstance prevShader = RenderSystem.getShader();
        int prevTex0 = RenderSystem.getShaderTexture(0);
        float[] prevTint = RenderSystem.getShaderColor();
        float tintR = prevTint[0], tintG = prevTint[1], tintB = prevTint[2], tintA = prevTint[3];

        try {
            ensure(destination.width, destination.height);
            RenderTarget mask = TARGETS[0];
            mask.clear(Minecraft.ON_OSX);
            mask.bindWrite(true);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            if (additiveMask) {
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            } else {
                RenderSystem.defaultBlendFunc();
            }
            if (useDepth) {
                RenderSystem.enableDepthTest();
                GlStateManager._glFramebufferTexture2D(
                        GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
                        GL11.GL_TEXTURE_2D, destination.getDepthTextureId(), 0);
            } else {
                RenderSystem.disableDepthTest();
            }
            try {
                if (useDepth) {
                    int depthTex = destination.getDepthTextureId();
                    if (depthTex != checkedDepthTexId) {
                        mask.checkStatus();
                        checkedDepthTexId = depthTex;
                    }
                }
                for (int i = 0; i < emitters.size(); i++) {
                    emitters.get(i).run();
                }
            } finally {
                if (useDepth) {
                    GlStateManager._glFramebufferTexture2D(
                            GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
                            GL11.GL_TEXTURE_2D, 0, 0);
                }
            }

            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShader(() -> blurShader);
            for (int i = 1; i < TARGETS.length; i++) {
                RenderTarget target = TARGETS[i];
                target.bindWrite(true);
                RenderSystem.setShaderTexture(0, TARGETS[i - 1].getColorTextureId());
                boolean horizontal = (i & 1) == 1;
                blurShader.safeGetUniform("Step").set(
                        horizontal ? blurSpread / target.width : 0.0F,
                        horizontal ? 0.0F : blurSpread / target.height);
                drawScreenQuad();
            }

            destination.bindWrite(true);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR);
            RenderSystem.setShader(() -> compositeShader);
            for (int i = 2; i < 5; i += 2) {
                RenderSystem.setShaderTexture(0, TARGETS[i].getColorTextureId());
                compositeShader.safeGetUniform("Strength").set(amount * (i == 2 ? tap1Weight : tap2Weight));
                drawScreenQuad();
            }
        } catch (RuntimeException ex) {
            fail(ex);
        } finally {
            // Restore known Blaze3D state directly without synchronous glGet*/glIsEnabled stalls.
            destination.bindWrite(true);
            RenderSystem.setShader(() -> prevShader);
            RenderSystem.setShaderTexture(0, prevTex0);
            RenderSystem.setShaderColor(tintR, tintG, tintB, tintA);
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    static void drawScreenQuad() {
        var q = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        q.addVertex(-1.0F, -1.0F, 0.0F).setUv(0.0F, 0.0F);
        q.addVertex(1.0F, -1.0F, 0.0F).setUv(1.0F, 0.0F);
        q.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F);
        q.addVertex(-1.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F);
        BufferUploader.drawWithShader(q.buildOrThrow());
    }
}
