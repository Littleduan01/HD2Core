package com.myhd2.hd2core.client;

import com.myhd2.hd2core.HD2BuildInfo;
import com.myhd2.hd2core.network.HD2Bridges;
import com.myhd2.hd2core.network.HD2HelloPayload;
import com.myhd2.hd2core.protocol.HD2Protocol;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Entry point for client-only setup.
 * <p>
 * This class is only referenced from {@code HD2Core}'s constructor behind a distribution check,
 * and is additionally annotated with {@link OnlyIn} so the NeoForge distribution cleaner strips it
 * on a dedicated server.
 */
@OnlyIn(Dist.CLIENT)
public final class HD2ClientBootstrap {

    private HD2ClientBootstrap() {
    }

    public static void init() {
        HD2Bridges.installClient(new HD2ClientBridgeImpl());
        NeoForge.EVENT_BUS.addListener(HD2ClientBootstrap::onClientLoggingIn);
    }

    /**
     * Sends {@code HD2_HELLO} as soon as the local player has joined a server.
     */
    private static void onClientLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        HD2ClientState.reset();
        if (Minecraft.getInstance().getConnection() == null) {
            return;
        }
        PacketDistributor.sendToServer(new HD2HelloPayload(HD2Protocol.VERSION, HD2BuildInfo.VERSION));
    }
}
