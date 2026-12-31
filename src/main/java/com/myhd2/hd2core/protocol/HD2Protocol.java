package com.myhd2.hd2core.protocol;

import com.myhd2.hd2core.HD2BuildInfo;

/**
 * Central definition of the HD2 network protocol.
 * <p>
 * The protocol version is the compatibility contract between an HD2Core client and an
 * HD2Core server. It is intentionally kept separate from the mod version: two builds with
 * different mod versions may still speak the same protocol, while any wire-format change
 * must bump the protocol version.
 */
public final class HD2Protocol {

    /**
     * Current protocol version.
     * <p>
     * Initial value: 1. Kept in sync with {@code hd2_protocol_version} in gradle.properties
     * (see {@code hd2core-build.properties} / {@link HD2BuildInfo}).
     */
    public static final int VERSION = HD2BuildInfo.PROTOCOL;

    /** Payload ids, namespaced with the mod id. */
    public static final String HELLO_ID = "hd2_hello";
    public static final String WELCOME_ID = "hd2_welcome";

    /**
     * NeoForge payload-channel version.
     * <p>
     * This is deliberately <b>not</b> the HD2 protocol version: the channel version controls
     * NeoForge's own payload negotiation (a mismatch makes NeoForge refuse the connection before
     * we get a chance to explain the problem). HD2 validates its own protocol version inside the
     * payload so that a mismatch can be reported to the player with precise details.
     */
    public static final String CHANNEL_VERSION = "1";

    private HD2Protocol() {
    }

    /**
     * {@return true when a client speaking {@code clientProtocol} can talk to a server speaking {@code serverProtocol}}
     */
    public static boolean isCompatible(int clientProtocol, int serverProtocol) {
        return clientProtocol == serverProtocol;
    }

    /**
     * {@return true when {@code clientProtocol} is compatible with this build}
     */
    public static boolean isCompatible(int clientProtocol) {
        return isCompatible(clientProtocol, VERSION);
    }

    /**
     * Builds the human readable reason used both for the disconnect screen and the chat message.
     */
    public static String mismatchReason(int clientProtocol, int serverProtocol) {
        return "HD2Core protocol mismatch\nClient: " + clientProtocol + "\nServer: " + serverProtocol;
    }
}
