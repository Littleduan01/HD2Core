package com.myhd2.hd2core.client;

import com.myhd2.hd2core.HD2BuildInfo;
import com.myhd2.hd2core.network.HD2WelcomePayload;
import com.myhd2.hd2core.protocol.HD2Handshake;
import com.myhd2.hd2core.protocol.HD2Protocol;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Client-only cache of the last handshake result.
 * <p>
 * Kept in the {@code client} package and marked {@link OnlyIn} so it can never be reached from a
 * dedicated server.
 */
@OnlyIn(Dist.CLIENT)
final class HD2ClientState {

    private static volatile HD2Handshake.ClientView view = HD2Handshake.ClientView.EMPTY;

    private HD2ClientState() {
    }

    static void reset() {
        view = HD2Handshake.ClientView.EMPTY;
    }

    static void apply(HD2WelcomePayload payload) {
        view = new HD2Handshake.ClientView(
                payload.compatible() ? HD2Handshake.State.OK : HD2Handshake.State.MISMATCH,
                HD2Protocol.VERSION,
                HD2BuildInfo.VERSION,
                payload.serverModVersion());
    }

    static HD2Handshake.ClientView view() {
        return view;
    }
}
