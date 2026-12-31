package com.myhd2.hd2core.client;

import com.myhd2.hd2core.command.HD2Command;
import com.myhd2.hd2core.network.HD2ClientBridge;
import com.myhd2.hd2core.network.HD2WelcomePayload;
import com.myhd2.hd2core.protocol.HD2Handshake;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Client implementation of {@link HD2ClientBridge}.
 * <p>
 * Only ever loaded when {@link HD2ClientBootstrap#init()} runs, i.e. on the client distribution.
 */
@OnlyIn(Dist.CLIENT)
final class HD2ClientBridgeImpl implements HD2ClientBridge {

    @Override
    public void onWelcome(HD2WelcomePayload payload) {
        HD2ClientState.apply(payload);

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }

        if (payload.compatible()) {
            chat(player, "Connected", ChatFormatting.GREEN);
            chat(player, "Protocol OK", ChatFormatting.GREEN);
        } else {
            chat(player, "HD2Core protocol mismatch", ChatFormatting.RED);
            chat(player, "Client: " + payload.clientProtocol(), ChatFormatting.RED);
            chat(player, "Server: " + payload.protocolVersion(), ChatFormatting.RED);
            chat(player, "HD2 features are disabled on this connection", ChatFormatting.RED);
        }
    }

    @Override
    public boolean isLocalHandshakeOk() {
        return HD2ClientState.view().isOk();
    }

    @Override
    public HD2Handshake.ClientView localView() {
        return HD2ClientState.view();
    }

    private static void chat(LocalPlayer player, String message, ChatFormatting formatting) {
        player.displayClientMessage(Component.literal(HD2Command.PREFIX + message).withStyle(formatting), false);
    }
}
