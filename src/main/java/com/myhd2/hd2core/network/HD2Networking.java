package com.myhd2.hd2core.network;

import com.myhd2.hd2core.HD2Core;
import com.myhd2.hd2core.protocol.HD2Handshake;
import com.myhd2.hd2core.protocol.HD2Protocol;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registration of the HD2 network channels using the NeoForge {@code Payload} API.
 * <p>
 * Channels:
 * <ul>
 *     <li>{@code hd2_hello} (client -&gt; server, play phase)</li>
 *     <li>{@code hd2_welcome} (server -&gt; client, play phase)</li>
 * </ul>
 * Both directions are registered on both sides so that the codecs are known everywhere; only the
 * receiving side ever runs the handler.
 */
// No explicit bus: NeoForge inspects the subscribed event (RegisterPayloadHandlersEvent is an
// IModBusEvent) and registers this class on the mod bus automatically.
@EventBusSubscriber(modid = HD2Core.MODID)
public final class HD2Networking {

    private HD2Networking() {
    }

    @SubscribeEvent
    static void onRegisterPayloadHandlers(RegisterPayloadHandlersEvent event) {
        // optional(): clients without HD2Core (and vanilla-ish proxies) must still be able to join.
        PayloadRegistrar registrar = event.registrar(HD2Protocol.CHANNEL_VERSION).optional();

        registrar.playToServer(HD2HelloPayload.TYPE, HD2HelloPayload.STREAM_CODEC, HD2Networking::handleHello);
        registrar.playToClient(HD2WelcomePayload.TYPE, HD2WelcomePayload.STREAM_CODEC, HD2Networking::handleWelcome);
    }

    /**
     * Server side: a client announced itself. Runs on the main thread.
     */
    private static void handleHello(HD2HelloPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> HD2Handshake.onServerHello(payload, context));
    }

    /**
     * Client side: the server answered the handshake.
     * <p>
     * This handler never touches a client-only class directly: the call is routed through
     * {@link HD2Bridges}, so a dedicated server can register this channel safely.
     */
    private static void handleWelcome(HD2WelcomePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> HD2Bridges.client().onWelcome(payload));
    }
}
