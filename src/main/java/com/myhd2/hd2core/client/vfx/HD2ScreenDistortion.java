package com.myhd2.hd2core.client.vfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.myhd2.hd2core.HD2Core;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Single project-wide screen-space shockwave refraction, chromatic rim dispersion, and heat-haze
 * post-processing pass. Batches up to 4 radial waves and 4 heat zones into ONE fullscreen pass
 * at the end of {@code Stage.AFTER_LEVEL} (before GUI/HUD rendering).
 */
@OnlyIn(Dist.CLIENT)
public final class HD2ScreenDistortion {

    private static final int MAX_SLOTS = 4;

    record WaveRequest(Vec3 worldCenter, float ringRadiusBlocks, float bandWidthBlocks,
                       float refractStrength, float chroma, float rimGlow,
                       float r, float g, float b, boolean heavy) {
    }

    record HeatRequest(Vec3 worldCenter, float radiusBlocks, float strength, boolean heavy) {
    }

    private record ProjectedWave(float uvX, float uvY, float rad, float width,
                                 float refract, float chroma, float rimGlow,
                                 float r, float g, float b, float score) {
    }

    private record ProjectedHeat(float uvX, float uvY, float rad, float strength, float score) {
    }

    private static ShaderInstance distortShader;
    private static TextureTarget copyTarget;
    private static boolean disabled;
    private static int allocations;

    private HD2ScreenDistortion() {
    }

    static void registerShaders(RegisterShadersEvent event) {
        release();
        disabled = false;
        distortShader = null;
        try {
            event.registerShader(new ShaderInstance(
                    event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(HD2Core.MODID, "vfx_distort"),
                    DefaultVertexFormat.POSITION_TEX), shader -> distortShader = shader);
        } catch (IOException | RuntimeException ex) {
            fail(ex);
        }
    }

    private static void fail(Exception ex) {
        disabled = true;
        HD2Core.LOGGER.warn("[HD2Vfx] Screen-space distortion disabled until resource reload", ex);
        release();
    }

    public static int allocations() {
        return allocations;
    }

    public static boolean ready() {
        return !disabled && distortShader != null;
    }

    public static void release() {
        if (copyTarget != null) {
            copyTarget.destroyBuffers();
            copyTarget = null;
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            if (main != null) {
                main.bindWrite(true);
            }
        }
    }

    private static void ensureCopy(int w, int h) {
        if (copyTarget != null && copyTarget.width == w && copyTarget.height == h) {
            return;
        }
        release();
        copyTarget = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        copyTarget.setFilterMode(GL11.GL_LINEAR);
        allocations++;
    }

    static void apply(RenderTarget main, Vec3 camPos, Matrix4f modelView, Matrix4f projection,
                      float timeSec, List<WaveRequest> waveReqs, List<HeatRequest> heatReqs) {
        if (disabled || distortShader == null || main == null || main.width < 2 || main.height < 2) {
            return;
        }
        float aspect = main.width / (float) main.height;
        float focalY = Math.max(0.25F, Math.abs(projection.m11()));

        List<ProjectedWave> projWaves = new ArrayList<>(Math.min(waveReqs.size(), 8));
        for (WaveRequest w : waveReqs) {
            if (!HD2VfxQuality.distortionEnabled(w.heavy())) continue;
            Vector4f view = modelView.transform(new Vector4f(
                    (float) (w.worldCenter().x - camPos.x),
                    (float) (w.worldCenter().y - camPos.y),
                    (float) (w.worldCenter().z - camPos.z), 1.0F));
            float depth = -view.z;
            if (depth < 0.35F) continue;
            Vector4f clip = projection.transform(new Vector4f(view));
            if (clip.w <= 1e-4F) continue;
            float ndcX = clip.x / clip.w;
            float ndcY = clip.y / clip.w;
            float uvX = ndcX * 0.5F + 0.5F;
            float uvY = ndcY * 0.5F + 0.5F;
            float screenRad = (w.ringRadiusBlocks() / depth) * focalY * 0.5F;
            float screenBand = Math.clamp((w.bandWidthBlocks() / depth) * focalY * 0.5F, 0.010F, 0.22F);
            // Skip waves completely outside viewport + ring margin.
            float margin = screenRad + screenBand * 2.5F + 0.15F;
            if (uvX < -margin || uvX > 1.0F + margin || uvY < -margin || uvY > 1.0F + margin) continue;
            if (screenRad < 0.005F && screenBand < 0.012F) continue;

            float distAtten = 1.0F / (1.0F + depth * 0.022F);
            float refract = w.refractStrength() * distAtten;
            float chroma = w.chroma() * distAtten;
            float rimGlow = w.rimGlow() * distAtten;
            float score = (Math.abs(refract) * 18.0F + rimGlow) * Math.min(1.5F, screenRad + 0.2F);
            projWaves.add(new ProjectedWave(uvX, uvY, Math.min(screenRad, 2.2F), screenBand,
                    refract, chroma, rimGlow, w.r(), w.g(), w.b(), score));
        }

        List<ProjectedHeat> projHeats = new ArrayList<>(Math.min(heatReqs.size(), 8));
        for (HeatRequest h : heatReqs) {
            if (!HD2VfxQuality.distortionEnabled(h.heavy())) continue;
            Vector4f view = modelView.transform(new Vector4f(
                    (float) (h.worldCenter().x - camPos.x),
                    (float) (h.worldCenter().y - camPos.y),
                    (float) (h.worldCenter().z - camPos.z), 1.0F));
            float depth = -view.z;
            if (depth < 0.35F) continue;
            Vector4f clip = projection.transform(new Vector4f(view));
            if (clip.w <= 1e-4F) continue;
            float uvX = (clip.x / clip.w) * 0.5F + 0.5F;
            float uvY = (clip.y / clip.w) * 0.5F + 0.5F;
            float screenRad = Math.clamp((h.radiusBlocks() / depth) * focalY * 0.5F, 0.012F, 0.65F);
            float margin = screenRad * 2.0F + 0.1F;
            if (uvX < -margin || uvX > 1.0F + margin || uvY < -margin || uvY > 1.0F + margin) continue;
            float distAtten = 1.0F / (1.0F + depth * 0.030F);
            float strength = h.strength() * distAtten;
            if (strength < 0.015F) continue;
            projHeats.add(new ProjectedHeat(uvX, uvY, screenRad, strength, strength * screenRad));
        }

        if (projWaves.isEmpty() && projHeats.isEmpty()) {
            return;
        }

        if (projWaves.size() > MAX_SLOTS) {
            projWaves.sort(Comparator.comparingDouble(ProjectedWave::score).reversed());
        }
        if (projHeats.size() > MAX_SLOTS) {
            projHeats.sort(Comparator.comparingDouble(ProjectedHeat::score).reversed());
        }
        int wc = Math.min(MAX_SLOTS, projWaves.size());
        int hc = Math.min(MAX_SLOTS, projHeats.size());

        ShaderInstance prevShader = RenderSystem.getShader();
        int prevTex0 = RenderSystem.getShaderTexture(0);
        float[] prevTint = RenderSystem.getShaderColor();
        float tintR = prevTint[0], tintG = prevTint[1], tintB = prevTint[2], tintA = prevTint[3];

        try {
            ensureCopy(main.width, main.height);
            // Hardware color-only blit from main framebuffer to copyTarget (preserves main depth untouched).
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copyTarget.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, main.width, main.height,
                    0, 0, copyTarget.width, copyTarget.height,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

            main.bindWrite(true);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setShader(() -> distortShader);
            RenderSystem.setShaderTexture(0, copyTarget.getColorTextureId());

            distortShader.safeGetUniform("DistortMeta").set(aspect, timeSec, (float) wc, (float) hc);
            for (int i = 0; i < MAX_SLOTS; i++) {
                if (i < wc) {
                    ProjectedWave w = projWaves.get(i);
                    distortShader.safeGetUniform("WaveGeo" + i).set(w.uvX(), w.uvY(), w.rad(), w.width());
                    distortShader.safeGetUniform("WaveFx" + i).set(w.refract(), w.chroma(), w.rimGlow(), 0.0F);
                    distortShader.safeGetUniform("WaveCol" + i).set(w.r(), w.g(), w.b(), 1.0F);
                } else {
                    distortShader.safeGetUniform("WaveFx" + i).set(0.0F, 0.0F, 0.0F, 0.0F);
                }
                if (i < hc) {
                    ProjectedHeat h = projHeats.get(i);
                    distortShader.safeGetUniform("Heat" + i).set(h.uvX(), h.uvY(), h.rad(), h.strength());
                } else {
                    distortShader.safeGetUniform("Heat" + i).set(0.5F, 0.5F, 0.0F, 0.0F);
                }
            }
            HD2SelectiveBloom.drawScreenQuad();
        } catch (RuntimeException ex) {
            fail(ex);
        } finally {
            // Restore known Blaze3D state directly without synchronous glGet*/glIsEnabled stalls.
            main.bindWrite(true);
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
}
