package com.myhd2.hd2core.client.vfx;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.Locale;

/**
 * Unified quality tier and feature toggles for all MyHD2 custom GLSL VFX
 * (explosions, ricochets, Bile Titan acid, orbital space/starmap).
 */
@OnlyIn(Dist.CLIENT)
public enum HD2VfxQuality {
    HIGH(1.0F, true, true, true),
    MEDIUM(0.60F, true, true, false),
    LOW(0.30F, false, false, false);

    public final float densityScale;
    public final boolean bloomDefault;
    public final boolean heavyDistortDefault;
    public final boolean fullDistortDefault;

    HD2VfxQuality(float densityScale, boolean bloomDefault,
                  boolean heavyDistortDefault, boolean fullDistortDefault) {
        this.densityScale = densityScale;
        this.bloomDefault = bloomDefault;
        this.heavyDistortDefault = heavyDistortDefault;
        this.fullDistortDefault = fullDistortDefault;
    }

    public static HD2VfxQuality current() {
        String prop = System.getProperty("hd2.vfxQuality", "").trim().toLowerCase(Locale.ROOT);
        if ("low".equals(prop)) return LOW;
        if ("medium".equals(prop) || "med".equals(prop)) return MEDIUM;
        if ("high".equals(prop)) return HIGH;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) return HIGH;
        return switch (mc.options.particles().get()) {
            case MINIMAL -> LOW;
            case DECREASED -> MEDIUM;
            default -> HIGH;
        };
    }

    public static boolean bloomEnabled() {
        String prop = System.getProperty("hd2.vfxBloom");
        if (prop != null && !prop.isBlank()) {
            return Boolean.parseBoolean(prop.trim());
        }
        return current().bloomDefault;
    }

    public static boolean distortionEnabled(boolean heavy) {
        String prop = System.getProperty("hd2.vfxDistort");
        if (prop != null && !prop.isBlank()) {
            return Boolean.parseBoolean(prop.trim());
        }
        HD2VfxQuality q = current();
        return heavy ? q.heavyDistortDefault : q.fullDistortDefault;
    }
}
