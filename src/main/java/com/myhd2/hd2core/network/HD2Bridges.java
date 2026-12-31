package com.myhd2.hd2core.network;

import com.myhd2.hd2core.protocol.HD2Handshake;

/**
 * Holds the client-side implementation of {@link HD2ClientBridge}.
 * <p>
 * On a dedicated server this always stays the no-op implementation, which guarantees that no
 * client-only class is ever referenced (and therefore never loaded) on the server distribution.
 */
public final class HD2Bridges {

    private static volatile HD2ClientBridge client = NoOpClientBridge.INSTANCE;

    private HD2Bridges() {
    }

    public static HD2ClientBridge client() {
        return client;
    }

    /**
     * Installs the real client implementation. Called once from the client distribution only.
     */
    public static void installClient(HD2ClientBridge bridge) {
        client = bridge == null ? NoOpClientBridge.INSTANCE : bridge;
    }

    private enum NoOpClientBridge implements HD2ClientBridge {
        INSTANCE;

        @Override
        public void onWelcome(HD2WelcomePayload payload) {
            // Server side never handles client-bound payloads.
        }

        @Override
        public boolean isLocalHandshakeOk() {
            return false;
        }

        @Override
        public HD2Handshake.ClientView localView() {
            return HD2Handshake.ClientView.EMPTY;
        }
    }
}
