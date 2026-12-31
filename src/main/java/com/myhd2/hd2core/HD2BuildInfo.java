package com.myhd2.hd2core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Build-time constants for HD2Core.
 * <p>
 * The values are read from {@code hd2core-build.properties}, which is generated from
 * {@code gradle.properties} at build time, so the mod version and the protocol version
 * only ever have a single source of truth.
 */
public final class HD2BuildInfo {

    private static final Logger LOG = LoggerFactory.getLogger(HD2Core.DISPLAY_NAME);
    private static final String RESOURCE = "/hd2core-build.properties";

    /** Fallbacks used only when the resource is missing (e.g. inside an IDE without processResources). */
    private static final String FALLBACK_VERSION = "0.1.0";
    private static final int FALLBACK_PROTOCOL = 1;

    /** Mod version, e.g. {@code 0.1.0}. */
    public static final String VERSION = read("version", FALLBACK_VERSION);
    /** Network protocol version, e.g. {@code 1}. */
    public static final int PROTOCOL = readInt("protocol", FALLBACK_PROTOCOL);

    private HD2BuildInfo() {
    }

    private static Properties load() {
        Properties properties = new Properties();
        try (InputStream stream = HD2BuildInfo.class.getResourceAsStream(RESOURCE)) {
            if (stream != null) {
                properties.load(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
            } else {
                LOG.warn("{} not found - falling back to built-in defaults", RESOURCE);
            }
        } catch (IOException e) {
            LOG.warn("Failed to read {} - falling back to built-in defaults", RESOURCE, e);
        }
        return properties;
    }

    private static String read(String key, String fallback) {
        String value = load().getProperty(key);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static int readInt(String key, int fallback) {
        try {
            return Integer.parseInt(read(key, Integer.toString(fallback)));
        } catch (NumberFormatException e) {
            LOG.warn("Invalid integer for '{}' - falling back to {}", key, fallback);
            return fallback;
        }
    }
}
