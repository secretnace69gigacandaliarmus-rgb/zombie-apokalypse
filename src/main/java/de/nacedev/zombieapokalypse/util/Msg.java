package de.nacedev.zombieapokalypse.util;

import de.nacedev.zombieapokalypse.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class Msg {
    private Msg() {}

    public static MutableComponent prefix() {
        return Component.literal("☠ ").withStyle(ChatFormatting.DARK_RED)
                .append(Component.translatable("msg.zombieapokalypse.prefix").withStyle(ChatFormatting.RED))
                .append(Component.literal(" » ").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static void send(ServerPlayer p, Component c) {
        p.sendSystemMessage(prefix().append(c));
    }

    public static void lore(ServerPlayer p, Component c) {
        if (!Config.MESSAGES.get()) return;
        send(p, c);
    }

    public static void broadcast(MinecraftServer server, Component c) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) send(p, c);
    }

    public static void actionBar(ServerPlayer p, Component c) {
        p.displayClientMessage(c, true);
    }
}
