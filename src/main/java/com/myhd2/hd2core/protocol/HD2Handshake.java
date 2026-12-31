package com.myhd2.hd2core.protocol;

import com.myhd2.hd2core.HD2BuildInfo;
import com.myhd2.hd2core.HD2Core;
import com.myhd2.hd2core.config.HD2Config;
import com.myhd2.hd2core.network.HD2HelloPayload;
import com.myhd2.hd2core.network.HD2WelcomePayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * HD2 client/server handshake.
 * <p>
 * Server side flow:
 * <ol>
 *     <li>the client sends {@link HD2HelloPayload} right after joining;</li>
 *     <li>the server compares the protocol version and answers {@link HD2WelcomePayload};</li>
 *     <li>on success the handshake is recorded and the connection is marked as verified;</li>
 *     <li>on mismatch the session is marked incompatible and - depending on the config - the
 *     player is disconnected with a precise reason.</li>
 * </ol>
 */
public final class HD2Handshake {

    private HD2Handshake() {
    }

    /** Result of a handshake attempt. */
    public enum State {
        /** No handshake has been received yet (vanilla client, or still connecting). */
        PENDING,
        /** Handshake completed and protocol versions match. */
        OK,
        /** Handshake completed but the protocol versions differ. */
        MISMATCH
    }

    /** Immutable snapshot of a client view of the handshake. */
    public record ClientView(State state, int protocol, String clientVersion, String serverVersion) {
        public static final ClientView EMPTY = new ClientView(State.PENDING, HD2Protocol.VERSION, "-", "-");

        public boolean isOk() {
            return state == State.OK;
        }
    }

    /** Server side record of a connected player. */
    public record Session(UUID playerId, String playerName, int clientProtocol, String clientVersion, State state) {
        public boolean isOk() {
            return state == State.OK;
        }
    }

    private static final Map<UUID, Session> SERVER_SESSIONS = new ConcurrentHashMap<>();

    /**
     * Brings the protocol layer up: sessions are cleared when a player leaves, otherwise the map
     * would grow forever on a long running server.
     */
    public static void init() {
        NeoForge.EVENT_BUS.addListener(HD2Handshake::onPlayerLoggedOut);
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SERVER_SESSIONS.remove(player.getUUID());
        }
    }

    /**
     * Handles {@code HD2_HELLO} on the server.
     */
    public static void onServerHello(HD2HelloPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            HD2Core.LOGGER.warn("Received HD2_HELLO from a non-server player context - ignoring");
            return;
        }

        int clientProtocol = payload.protocolVersion();
        String clientVersion = payload.modVersion();
        boolean compatible = HD2Protocol.isCompatible(clientProtocol);

        Session session = new Session(player.getUUID(), player.getGameProfile().getName(),
                clientProtocol, clientVersion, compatible ? State.OK : State.MISMATCH);
        SERVER_SESSIONS.put(player.getUUID(), session);

        // Always answer first: the client needs the result to display its own message.
        context.reply(new HD2WelcomePayload(HD2BuildInfo.VERSION, HD2Protocol.VERSION, compatible, clientProtocol));

        if (compatible) {
            if (HD2Config.logSuccessfulHandshake()) {
                HD2Core.LOGGER.info("Player {} connected", session.playerName());
                HD2Core.LOGGER.info("Client version: {}", clientVersion);
                HD2Core.LOGGER.info("Protocol: {}", HD2Protocol.VERSION);
                HD2Core.LOGGER.info("Handshake OK");
            }
        } else {
            String reason = HD2Protocol.mismatchReason(clientProtocol, HD2Protocol.VERSION);
            HD2Core.LOGGER.warn("Player {} rejected: {}", session.playerName(), reason.replace('\n', ' '));
            if (HD2Config.disconnectOnMismatch()) {
                context.disconnect(Component.literal(reason));
            }
        }
    }

    /**
     * {@return the recorded session for a player, if any}
     */
    public static Optional<Session> session(UUID playerId) {
        return Optional.ofNullable(SERVER_SESSIONS.get(playerId));
    }

    /**
     * {@return true when the player completed a compatible handshake and may use HD2 features}
     */
    public static boolean isVerified(UUID playerId) {
        Session session = SERVER_SESSIONS.get(playerId);
        return session != null && session.isOk();
    }

    /**
     * {@return the state recorded for a player, {@link State#PENDING} when unknown}
     */
    public static State state(UUID playerId) {
        Session session = SERVER_SESSIONS.get(playerId);
        return session == null ? State.PENDING : session.state();
    }
}
