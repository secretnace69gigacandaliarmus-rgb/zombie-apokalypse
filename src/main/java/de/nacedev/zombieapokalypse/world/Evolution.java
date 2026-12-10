package de.nacedev.zombieapokalypse.world;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.util.Msg;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.List;

/**
 * Die Zombies werden mit der Zeit schlauer (Stufe 1-10).
 */
public final class Evolution {
    private Evolution() {}

    private static int cachedLevel = -1;

    public static int level() {
        return cachedLevel < 1 ? Config.START_LEVEL.get() : cachedLevel;
    }

    public static void init(MinecraftServer server) {
        ApocalypseData d = ApocalypseData.get(server);
        cachedLevel = d.level();
        if (d.lastAnnouncedLevel < cachedLevel) {
            d.lastAnnouncedLevel = cachedLevel;
            d.setDirty();
        }
    }

    public static void reset() {
        cachedLevel = -1;
    }

    public static void addPoints(MinecraftServer server, double p) {
        ApocalypseData d = ApocalypseData.get(server);
        d.points += p * Config.EVOLUTION_SPEED.get();
        d.setDirty();
    }

    public static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 20 != 0) return;
        ApocalypseData data = ApocalypseData.get(server);
        // Der Timer laeuft sekundengenau, solange jemand online ist
        if (!server.getPlayerList().getPlayers().isEmpty() && data.levelOverride <= 0) {
            data.points += Config.EVOLUTION_SPEED.get() / 60.0;
            data.setDirty();
        }
        if (t % 6000 == 0) data.decayProfiles(0.93);
        int lvl = data.level();
        if (lvl != cachedLevel) {
            int old = cachedLevel < 1 ? lvl : cachedLevel;
            cachedLevel = lvl;
            if (lvl > old && data.lastAnnouncedLevel < lvl) {
                announce(server, Math.max(old, data.lastAnnouncedLevel), lvl);
                data.lastAnnouncedLevel = lvl;
                data.setDirty();
            }
        }
        TimerBar.tick(server);
    }

    /** Neue Faehigkeiten zwischen zwei Stufen. */
    public static List<Skill> skillsBetween(int fromExclusive, int toInclusive) {
        List<Skill> out = new ArrayList<>();
        for (Skill s : Skill.values()) {
            if (s.minLevel > fromExclusive && s.minLevel <= toInclusive && s.configEnabled()) out.add(s);
        }
        return out;
    }

    public static MutableComponent skillList(List<Skill> skills) {
        MutableComponent list = Component.empty();
        for (int i = 0; i < skills.size(); i++) {
            list.append(Component.translatable(skills.get(i).key()));
            if (i < skills.size() - 1) list.append(Component.literal(", "));
        }
        return list;
    }

    static void announce(MinecraftServer server, int from, int to) {
        if (!Config.MESSAGES.get()) return;
        MutableComponent c = Component.translatable("msg.zombieapokalypse.levelup", to).withStyle(ChatFormatting.RED);
        List<Skill> news = skillsBetween(from, to);
        if (!news.isEmpty()) {
            c.append(Component.literal(" "));
            c.append(Component.translatable("msg.zombieapokalypse.levelup.skills", skillList(news)).withStyle(ChatFormatting.GRAY));
        }
        Msg.broadcast(server, c);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.playNotifySound(SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.HOSTILE, 0.8f, 0.6f);
        }
    }
}
