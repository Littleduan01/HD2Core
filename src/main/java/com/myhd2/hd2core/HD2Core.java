package com.myhd2.hd2core;

import com.myhd2.hd2core.client.HD2ClientBootstrap;
import com.myhd2.hd2core.command.HD2Command;
import com.myhd2.hd2core.config.HD2Config;
import com.myhd2.hd2core.protocol.HD2Handshake;
import com.myhd2.hd2core.protocol.HD2Protocol;
import net.minecraft.SharedConstants;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * HD2Core - core library of the MyHD2 project.
 * <p>
 * Responsibilities in this first version:
 * <ul>
 *     <li>the {@code /hd2} command tree;</li>
 *     <li>a custom client/server handshake over the NeoForge payload API;</li>
 *     <li>a protocol version contract that blocks HD2 features on incompatible clients.</li>
 * </ul>
 * The mod has no dependency on TaCZ, GeckoLib, Fabric API or Mixin and can therefore start on its own.
 */
@Mod(HD2Core.MODID)
public final class HD2Core {

    public static final String MODID = "hd2core";
    public static final String DISPLAY_NAME = "HD2Core";

    /** Logger name is {@code HD2Core}, so every line is tagged {@code [HD2Core]} in the console. */
    public static final Logger LOGGER = LoggerFactory.getLogger(DISPLAY_NAME);

    public HD2Core(IEventBus modBus, ModContainer container) {
        HD2Config.init(modBus, container);
        HD2Handshake.init();

        // RegisterCommandsEvent lives on the game bus, not the mod bus.
        NeoForge.EVENT_BUS.addListener(HD2Command::register);

        // Client-only wiring; never executed (and therefore never loaded) on a dedicated server.
        if (FMLEnvironment.dist.isClient()) {
            HD2ClientBootstrap.init();
        }

        LOGGER.info("{} {} initialised (protocol {})", DISPLAY_NAME, HD2BuildInfo.VERSION, HD2Protocol.VERSION);
    }

    /**
     * {@return the running Minecraft version, e.g. {@code 1.21.1}}
     */
    public static String minecraftVersion() {
        return SharedConstants.getCurrentVersion().getName();
    }

    /**
     * {@return the running NeoForge version, e.g. {@code 21.1.249}}
     */
    public static String neoForgeVersion() {
        try {
            return ModList.get()
                    .getModContainerById("neoforge")
                    .map(container -> container.getModInfo().getVersion().toString())
                    .orElse("unknown");
        } catch (Throwable t) {
            LOGGER.debug("Unable to determine the NeoForge version", t);
            return "unknown";
        }
    }
}
