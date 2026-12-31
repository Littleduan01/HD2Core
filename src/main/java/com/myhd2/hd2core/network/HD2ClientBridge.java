package com.myhd2.hd2core.network;

import com.myhd2.hd2core.protocol.HD2Handshake;

/**
 * Bridge to client-only functionality.
 * <p>
 * The interface itself lives outside the {@code client} package and never references any
 * client-only Minecraft class, so it is safe to load on a dedicated server. The real
 * implementation is installed by {@code com.myhd2.hd2core.client.HD2ClientBootstrap}, which is
 * only ever loaded on the client distribution.
 */
public interface HD2ClientBridge {

    /**
     * Called on the client when the server answered the handshake.
     */
    void onWelcome(HD2WelcomePayload payload);

    /**
     * {@return true when the local client considers the handshake completed and compatible}
     */
    boolean isLocalHandshakeOk();

    /**
     * {@return the local client view of the handshake, used by {@code /hd2 debug}}
     */
    HD2Handshake.ClientView localView();
}
