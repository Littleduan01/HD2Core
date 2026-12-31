package com.myhd2.hd2core.config;

import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * HD2Core configuration (common, synced from {@code config/hd2core-common.toml}).
 */
public final class HD2Config {

    private HD2Config() {
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final ModConfigSpec.BooleanValue DISCONNECT_ON_MISMATCH = BUILDER
            .comment("Disconnect a player immediately when its HD2 protocol version differs from the server's.",
                    "The player is shown the exact client and server protocol versions.",
                    "When disabled, the player stays connected but every HD2 feature is refused.")
            .define("protocol.disconnectOnMismatch", true);

    private static final ModConfigSpec.BooleanValue LOG_SUCCESS_HANDSHAKE = BUILDER
            .comment("Log a summary to the server console every time a client completes the HD2 handshake.")
            .define("protocol.logSuccessfulHandshake", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    private static volatile boolean disconnectOnMismatch = true;
    private static volatile boolean logSuccessfulHandshake = true;

    /**
     * Registers the config with NeoForge and installs a reload listener.
     */
    public static void init(net.neoforged.bus.api.IEventBus modBus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, SPEC);
        modBus.addListener(HD2Config::onLoad);
        modBus.addListener(HD2Config::onReload);
    }

    private static void onLoad(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == SPEC) {
            refresh();
        }
    }

    private static void onReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == SPEC) {
            refresh();
        }
    }

    private static void refresh() {
        disconnectOnMismatch = DISCONNECT_ON_MISMATCH.getAsBoolean();
        logSuccessfulHandshake = LOG_SUCCESS_HANDSHAKE.getAsBoolean();
    }

    public static boolean disconnectOnMismatch() {
        return disconnectOnMismatch;
    }

    public static boolean logSuccessfulHandshake() {
        return logSuccessfulHandshake;
    }
}
