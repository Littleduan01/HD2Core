package com.myhd2.hd2core.command;

import com.mojang.brigadier.CommandDispatcher;
import com.myhd2.hd2core.HD2BuildInfo;
import com.myhd2.hd2core.HD2Core;
import com.myhd2.hd2core.debug.CombatTrace;
import com.myhd2.hd2core.protocol.HD2Handshake;
import com.myhd2.hd2core.protocol.HD2Protocol;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Optional;

/**
 * {@code /hd2} command tree.
 * <pre>
 * /hd2           - overview
 * /hd2 version   - build information
 * /hd2 debug     - handshake diagnostics for the executing player
 * </pre>
 */
public final class HD2Command {

    private HD2Command() {
    }

    /** Chat prefix used by every HD2 message. */
    public static final String PREFIX = "[HD2] ";

    /**
     * Registered on the game bus from {@code HD2Core}.
     */
    public static void register(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("hd2")
                .requires(source -> source.hasPermission(0))
                .executes(context -> overview(context.getSource()))
                .then(Commands.literal("version")
                        .executes(context -> version(context.getSource())))
                .then(Commands.literal("debug")
                        .executes(context -> debug(context.getSource()))));

        dispatcher.register(Commands.literal("hd2trace")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("combat")
                        .executes(context -> traceStatus(context.getSource()))
                        .then(Commands.literal("on")
                                .executes(context -> setCombatTrace(context.getSource(), true)))
                        .then(Commands.literal("off")
                                .executes(context -> setCombatTrace(context.getSource(), false)))));
    }

    private static int traceStatus(CommandSourceStack source) {
        boolean on = CombatTrace.combat();
        send(source, "Combat trace is currently " + (on ? "ON" : "OFF"),
                on ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
        return 1;
    }

    private static int setCombatTrace(CommandSourceStack source, boolean enabled) {
        CombatTrace.setCombat(enabled);
        send(source, "Combat trace set to " + (enabled ? "ON" : "OFF"),
                enabled ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
        return 1;
    }

    private static int overview(CommandSourceStack source) {
        send(source, "HD2Core " + HD2BuildInfo.VERSION + " (protocol " + HD2Protocol.VERSION + ")", ChatFormatting.AQUA);
        send(source, "/hd2 version - build information", ChatFormatting.GRAY);
        send(source, "/hd2 debug   - handshake diagnostics", ChatFormatting.GRAY);
        return 1;
    }

    private static int version(CommandSourceStack source) {
        send(source, "HD2Core version: " + HD2BuildInfo.VERSION, ChatFormatting.AQUA);
        send(source, "Protocol version: " + HD2Protocol.VERSION, ChatFormatting.GRAY);
        send(source, "Minecraft version: " + HD2Core.minecraftVersion(), ChatFormatting.GRAY);
        send(source, "NeoForge version: " + HD2Core.neoForgeVersion(), ChatFormatting.GRAY);
        return 1;
    }

    private static int debug(CommandSourceStack source) {
        send(source, "Debug", ChatFormatting.AQUA);
        send(source, "HD2Core version: " + HD2BuildInfo.VERSION, ChatFormatting.GRAY);
        send(source, "Protocol: " + HD2Protocol.VERSION, ChatFormatting.GRAY);

        ServerPlayer player = source.getPlayer();
        if (player == null) {
            send(source, "Handshake: n/a (run this command as a player)", ChatFormatting.GRAY);
            send(source, "Client version: n/a", ChatFormatting.GRAY);
            send(source, "Server version: " + HD2BuildInfo.VERSION, ChatFormatting.GRAY);
            return 1;
        }

        Optional<HD2Handshake.Session> session = HD2Handshake.session(player.getUUID());
        boolean complete = session.isPresent() && session.get().isOk();
        String clientVersion = session.map(HD2Handshake.Session::clientVersion).orElse("-");
        String state = session.map(s -> s.state().name()).orElse(HD2Handshake.State.PENDING.name());

        send(source, "Handshake complete: " + (complete ? "yes" : "no") + " (" + state + ")",
                complete ? ChatFormatting.GREEN : ChatFormatting.RED);
        send(source, "Client version: " + clientVersion, ChatFormatting.GRAY);
        send(source, "Server version: " + HD2BuildInfo.VERSION, ChatFormatting.GRAY);

        if (session.isPresent() && !complete) {
            send(source, "Client protocol: " + session.get().clientProtocol()
                    + " / Server protocol: " + HD2Protocol.VERSION, ChatFormatting.RED);
        }
        return 1;
    }

    private static void send(CommandSourceStack source, String message, ChatFormatting formatting) {
        source.sendSuccess(() -> Component.literal(PREFIX + message).withStyle(formatting), false);
    }
}
