package com.myhd2.hd2core.config;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central registry of JVM {@code -D} feature / diagnostic switches across MyHD2 ( Phase 5 §7.2).
 *
 * <p>Pure JDK, server- and client-safe (no Minecraft or client-only classes referenced).
 * Provides a single catalogue for auditing what flags exist, plus typed lookup helpers.
 * Gameplay tuning belongs in TOML / JSON configs; JVM flags are kept as launch-time escape hatches.
 */
public final class HD2Flags {

    public record FlagInfo(String key, String defaultValue, String scope, String description) {
    }

    private static final Map<String, FlagInfo> REGISTRY = new LinkedHashMap<>();

    private static void reg(String key, String defaultValue, String scope, String description) {
        REGISTRY.put(key, new FlagInfo(key, defaultValue, scope, description));
    }

    static {
        // HD2Core / VFX quality
        reg("hd2.vfxQuality", "high", "hd2core (client)", "Unified VFX quality tier (high/medium/low)");
        reg("hd2.vfxBloom", "true", "hd2core (client)", "Master switch for selective bloom VFX");
        reg("hd2.vfxDistort", "true", "hd2core (client)", "Master switch for screen distortion VFX");
        reg("hd2.hd2blast", "true", "HD2Weapons (client)", "Enables HD2 blast visual pipeline");

        // HD2Weapons
        reg("hd2.vfxShake", "true", "HD2Weapons (client)", "Screen shake on explosions");

        // HD2Enemies physics / combat switches
        reg("hd2enemies.autoRise", "true", "HD2Enemies (server)", "Physics lab knocked-down auto rise");
        reg("hd2enemies.climb", "true", "HD2Enemies (server)", "Terminid climbing controller switch");
        reg("hd2enemies.collapse", "true", "HD2Enemies (server)", "Titan leg-damage collapse policy");
        reg("hd2enemies.combat", "true", "HD2Enemies (server)", "Exact-mesh combat pipeline master switch");
        reg("hd2enemies.combat.parity", "false", "HD2Enemies (server)", "Combat gait parity comparison logging mode");
        reg("hd2enemies.combat.trace", "false", "HD2Enemies (server)", "Legacy combat trace flag (D18: NOT used by combat logs; use /hd2trace combat)");
        reg("hd2enemies.disableCorpseCrush", "false", "HD2Enemies (server)", "Disables corpse crush damage escape hatch");
        reg("hd2enemies.disableGaitAnchor", "false", "HD2Enemies (server)", "Disables gait anchor physics escape hatch");
        reg("hd2enemies.disableGaitImpulse", "false", "HD2Enemies (server)", "Disables gait impulse physics escape hatch");
        reg("hd2enemies.disableGaitPitch", "false", "HD2Enemies (server)", "Disables gait pitch physics escape hatch");
        reg("hd2enemies.disableReactions", "false", "HD2Enemies (server)", "Disables hit reactions escape hatch");
        reg("hd2enemies.patrolAttraction", "true", "HD2Enemies (server)", "Patrol attraction guidance switch");
        reg("hd2enemies.swarm", "true", "HD2Enemies (server)", "Swarm scheduling queue switch");
        reg("hd2lab.clockTrace", "false", "HD2Enemies (client diag)", "AnimClock diagnostic trace");

        // HD2Mission bridge / star map / orbit
        reg("hd2mission.bridge.orbitRadius", "default", "HD2Mission", "Override bridge orbit radius for testing");
        reg("hd2mission.bridge.pitchDeg", "16", "HD2Mission", "Override bridge pitch angle for testing");
        reg("hd2mission.orbit.shake", "true", "HD2Mission (client)", "Orbit camera shake switch");
        reg("hd2mission.starmap.bloom", "true", "HD2Mission (client)", "Star map bloom toggle");
        reg("hd2mission.starmap.legacyBoardingCopy", "false", "HD2Mission", "Use legacy bay prompt copy (compatibility switch)");
        reg("hd2mission.starmap.low", "false", "HD2Mission (client)", "Star map low-spec rendering mode");
        reg("hd2mission.starmap.quick", "false", "HD2Mission (client)", "Star map fast preview mode");

        // Test harness switches
        reg("myhd2.terrain.distinctSeeds", "false", "HD2Game (test)", "FieldTerrainTest distinct seeds harness flag");
        reg("myhd2.terrain.fullTemplate", "false", "HD2Game (test)", "FieldTerrainTest full template harness flag");
    }

    private HD2Flags() {
    }

    public static Map<String, FlagInfo> all() {
        return Collections.unmodifiableMap(REGISTRY);
    }

    public static boolean booleanFlag(String key, boolean fallback) {
        return Boolean.parseBoolean(System.getProperty(key, Boolean.toString(fallback)));
    }

    public static int intFlag(String key, int fallback) {
        try {
            return Integer.parseInt(System.getProperty(key, Integer.toString(fallback)).trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    public static String stringFlag(String key, String fallback) {
        return System.getProperty(key, fallback);
    }
}
