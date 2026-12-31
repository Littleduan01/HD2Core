package com.myhd2.hd2core.network;

import com.myhd2.hd2core.HD2Core;
import com.myhd2.hd2core.protocol.HD2Protocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -&gt; client handshake payload ({@code HD2_WELCOME}).
 *
 * @param serverModVersion HD2Core version running on the server
 * @param protocolVersion  protocol version required by the server
 * @param compatible       {@code true} when the client may use HD2 features
 * @param clientProtocol   protocol version the client reported, echoed back for diagnostics
 */
public record HD2WelcomePayload(String serverModVersion, int protocolVersion, boolean compatible, int clientProtocol)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<HD2WelcomePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HD2Core.MODID, HD2Protocol.WELCOME_ID));

    public static final StreamCodec<RegistryFriendlyByteBuf, HD2WelcomePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, HD2WelcomePayload::serverModVersion,
            ByteBufCodecs.VAR_INT, HD2WelcomePayload::protocolVersion,
            ByteBufCodecs.BOOL, HD2WelcomePayload::compatible,
            ByteBufCodecs.VAR_INT, HD2WelcomePayload::clientProtocol,
            HD2WelcomePayload::new
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
