package de.nacedev.zombieapokalypse.world;

import de.nacedev.zombieapokalypse.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Der Timer oben am Bildschirm: Stufe der Zombies und Countdown bis zur naechsten Stufe.
 */
public final class TimerBar {
    private TimerBar() {}

    private static ServerBossEvent bar;

    /** Einmal pro Sekunde. */
    public static void tick(MinecraftServer server) {
        if (!Config.SHOW_TIMER.get()) {
            clear();
            return;
        }
        if (bar == null) {
            bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
        }
        ApocalypseData d = ApocalypseData.get(server);
        int lvl = Evolution.level();
        int max = Config.MAX_LEVEL.get();
        Component name;
        float progress;
        BossEvent.BossBarColor color;
        if (ApocalypseSpawner.isHordeNight()) {
            name = Component.translatable("bossbar.zombieapokalypse.hordenight", lvl, max).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
            progress = 1f;
            color = BossEvent.BossBarColor.RED;
        } else if (d.levelOverride > 0) {
            name = Component.translatable("bossbar.zombieapokalypse.fixed", lvl, max).withStyle(ChatFormatting.LIGHT_PURPLE);
            progress = lvl / (float) Math.max(1, max);
            color = BossEvent.BossBarColor.PURPLE;
        } else if (lvl >= max) {
            name = Component.translatable("bossbar.zombieapokalypse.max", lvl, max).withStyle(ChatFormatting.RED);
            progress = 1f;
            color = BossEvent.BossBarColor.RED;
        } else if (Config.EVOLUTION_SPEED.get() <= 0.0) {
            name = Component.translatable("bossbar.zombieapokalypse.paused", lvl, max).withStyle(ChatFormatting.GRAY);
            progress = (float) d.levelProgress();
            color = BossEvent.BossBarColor.WHITE;
        } else {
            double minutes = d.minutesToNext() / Config.EVOLUTION_SPEED.get();
            name = Component.translatable("bossbar.zombieapokalypse.timer", lvl, max, formatMinutes(minutes)).withStyle(ChatFormatting.GREEN);
            progress = (float) d.levelProgress();
            color = BossEvent.BossBarColor.GREEN;
        }
        bar.setName(name);
        bar.setProgress(Math.max(0f, Math.min(1f, progress)));
        bar.setColor(color);
        // Abgemeldete oder respawnte (alte) Spieler-Objekte entfernen, alle aktuellen Spieler anzeigen
        List<ServerPlayer> shown = new ArrayList<>(bar.getPlayers());
        for (ServerPlayer p : shown) {
            if (server.getPlayerList().getPlayer(p.getUUID()) != p) bar.removePlayer(p);
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            bar.addPlayer(p);
        }
    }

    /** "12:34" oder "1:02:03". */
    public static String formatMinutes(double minutes) {
        long secs = Math.max(0L, (long) Math.ceil(minutes * 60.0));
        long h = secs / 3600;
        long m = (secs % 3600) / 60;
        long s = secs % 60;
        if (h > 0) return String.format("%d:%02d:%02d", h, m, s);
        return String.format("%d:%02d", m, s);
    }

    public static void remove(ServerPlayer p) {
        if (bar != null) bar.removePlayer(p);
    }

    public static void clear() {
        if (bar != null) {
            bar.removeAllPlayers();
            bar = null;
        }
    }
}
