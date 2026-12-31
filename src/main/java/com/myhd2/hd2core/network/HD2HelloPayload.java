package com.myhd2.hd2core.network;

import com.myhd2.hd2core.HD2Core;
import com.myhd2.hd2core.protocol.HD2Protocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -&gt; server handshake payload ({@code HD2_HELLO}).
 * <p>
 * Sent by the client as soon as it has joined the server, so the server can validate the
 * protocol before any HD2 feature is used.
 *
 * @param protocolVersion protocol version spoken by the client
 * @param modVersion      HD2Core version installed on the client
 */
public record HD2HelloPayload(int protocolVersion, String modVersion) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<HD2HelloPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HD2Core.MODID, HD2Protocol.HELLO_ID));

    public static final StreamCodec<RegistryFriendlyByteBuf, HD2HelloPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HD2HelloPayload::protocolVersion,
            ByteBufCodecs.STRING_UTF8, HD2HelloPayload::modVersion,
            HD2HelloPayload::new
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
