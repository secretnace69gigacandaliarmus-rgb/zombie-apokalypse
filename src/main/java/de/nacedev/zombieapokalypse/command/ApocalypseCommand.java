package de.nacedev.zombieapokalypse.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ai.Role;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import de.nacedev.zombieapokalypse.world.Adapt;
import de.nacedev.zombieapokalypse.world.ApocalypseData;
import de.nacedev.zombieapokalypse.world.ApocalypseSpawner;
import de.nacedev.zombieapokalypse.world.Evolution;
import de.nacedev.zombieapokalypse.world.HordeManager;
import de.nacedev.zombieapokalypse.world.PlayerProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /apokalypse [status|lernen|stufe|horde|zombie|hordennacht|debug|zuruecksetzen]
 */
public final class ApocalypseCommand {
    private ApocalypseCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("apokalypse")
                .executes(ApocalypseCommand::status)
                .then(Commands.literal("status").executes(ApocalypseCommand::status))
                .then(Commands.literal("lernen").executes(ApocalypseCommand::learned))
                .then(Commands.literal("stufe").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("auto").executes(c -> setLevel(c, -1)))
                        .then(Commands.argument("stufe", IntegerArgumentType.integer(1, 10))
                                .executes(c -> setLevel(c, IntegerArgumentType.getInteger(c, "stufe")))))
                .then(Commands.literal("horde").requires(s -> s.hasPermission(2))
                        .executes(c -> horde(c, 8))
                        .then(Commands.argument("anzahl", IntegerArgumentType.integer(1, 100))
                                .executes(c -> horde(c, IntegerArgumentType.getInteger(c, "anzahl")))))
                .then(Commands.literal("zombie").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("rolle", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Role.values()).map(r -> r.name().toLowerCase(Locale.ROOT)), b))
                                .executes(c -> spawnRole(c, StringArgumentType.getString(c, "rolle")))))
                .then(Commands.literal("hordennacht").requires(s -> s.hasPermission(2)).executes(ApocalypseCommand::hordeNight))
                .then(Commands.literal("debug").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("an", BoolArgumentType.bool())
                                .executes(c -> debug(c, BoolArgumentType.getBool(c, "an")))))
                .then(Commands.literal("zuruecksetzen").requires(s -> s.hasPermission(2)).executes(ApocalypseCommand::reset)));
    }

    private static int status(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        ApocalypseData data = ApocalypseData.get(src.getServer());
        int lvl = Evolution.level();
        src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.status.level", lvl, Config.MAX_LEVEL.get()).withStyle(ChatFormatting.RED), false);
        double next = data.minutesToNext();
        if (next > 0) {
            int mins = (int) Math.ceil(next / Math.max(0.01, Config.EVOLUTION_SPEED.get()));
            src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.status.next", mins).withStyle(ChatFormatting.GRAY), false);
        }
        List<Skill> skills = Evolution.skillsBetween(0, lvl);
        src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.status.skills", Evolution.skillList(skills)).withStyle(ChatFormatting.GRAY), false);
        List<Skill> coming = Evolution.skillsBetween(lvl, 10);
        if (!coming.isEmpty()) {
            src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.status.coming", Evolution.skillList(coming)).withStyle(ChatFormatting.DARK_GRAY), false);
        }
        int squads = HordeManager.get(src.getLevel()).squadCount();
        src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.status.zombies", ZombieBrain.ACTIVE, squads).withStyle(ChatFormatting.GRAY), false);
        if (ApocalypseSpawner.isHordeNight()) {
            src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.status.hordenight").withStyle(ChatFormatting.DARK_RED), false);
        }
        if (src.getEntity() instanceof ServerPlayer p) showLearned(src, p);
        return lvl;
    }

    private static int learned(CommandContext<CommandSourceStack> ctx) {
        if (ctx.getSource().getEntity() instanceof ServerPlayer p) {
            showLearned(ctx.getSource(), p);
            return 1;
        }
        return 0;
    }

    private static void showLearned(CommandSourceStack src, ServerPlayer p) {
        PlayerProfile prof = ApocalypseData.get(src.getServer()).profile(p.getUUID());
        double strength = Math.min(1.0, Evolution.level() / 6.0);
        List<Adapt> list = new ArrayList<>(Arrays.asList(Adapt.values()));
        list.sort((a, c) -> Double.compare(prof.weight(c), prof.weight(a)));
        src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.learned.title", prof.zombieKills, prof.deathsByZombies).withStyle(ChatFormatting.GOLD), false);
        int shown = 0;
        for (Adapt a : list) {
            double w = prof.weight(a) * strength;
            if (w < 0.05) continue;
            int pct = (int) Math.round(w * 100);
            MutableComponent line = Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable(a.key()).withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal(" " + pct + "%").withStyle(ChatFormatting.GRAY));
            src.sendSuccess(() -> line, false);
            if (++shown >= 5) break;
        }
        if (shown == 0) {
            src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.learned.none").withStyle(ChatFormatting.GRAY), false);
        }
    }

    private static int setLevel(CommandContext<CommandSourceStack> ctx, int level) {
        ApocalypseData data = ApocalypseData.get(ctx.getSource().getServer());
        data.levelOverride = level;
        if (level > 0) data.lastAnnouncedLevel = Math.max(data.lastAnnouncedLevel, level - 1);
        data.setDirty();
        Evolution.tick(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> level > 0
                ? Component.translatable("commands.zombieapokalypse.level.set", level)
                : Component.translatable("commands.zombieapokalypse.level.auto", data.level()), true);
        return 1;
    }

    private static int horde(CommandContext<CommandSourceStack> ctx, int count) {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        Vec3 c = src.getPosition();
        ServerPlayer target = src.getEntity() instanceof ServerPlayer p ? p : null;
        int spawned = 0;
        for (int i = 0; i < count * 4 && spawned < count; i++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            double d = 14 + level.random.nextDouble() * 10;
            int x = Mth.floor(c.x + Math.cos(a) * d);
            int z = Mth.floor(c.z + Math.sin(a) * d);
            BlockPos pos = findStand(level, x, Mth.floor(c.y), z);
            if (pos == null) continue;
            ApocalypseSpawner.spawnZombie(level, pos, target);
            spawned++;
        }
        final int n = spawned;
        src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.horde", n), true);
        return spawned;
    }

    private static BlockPos findStand(ServerLevel level, int x, int y, int z) {
        BlockPos col = new BlockPos(x, y, z);
        if (!level.hasChunkAt(col)) return null;
        for (int dy = 0; dy <= 12; dy++) {
            for (int sign : new int[]{1, -1}) {
                BlockPos q = new BlockPos(x, y + dy * sign, z);
                if (level.getBlockState(q).getCollisionShape(level, q).isEmpty()
                        && level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty()
                        && level.getFluidState(q).isEmpty()
                        && level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP)) {
                    return q;
                }
            }
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new BlockPos(x, top, z);
    }

    private static int spawnRole(CommandContext<CommandSourceStack> ctx, String roleName) {
        CommandSourceStack src = ctx.getSource();
        Role role = Role.byName(roleName);
        if (role == null) {
            src.sendFailure(Component.translatable("commands.zombieapokalypse.role.unknown", roleName));
            return 0;
        }
        ServerLevel level = src.getLevel();
        Vec3 look = src.getEntity() != null ? src.getEntity().getLookAngle() : new Vec3(1, 0, 0);
        Vec3 at = src.getPosition().add(look.x * 3, 0, look.z * 3);
        BlockPos pos = findStand(level, Mth.floor(at.x), Mth.floor(at.y), Mth.floor(at.z));
        if (pos == null) pos = BlockPos.containing(at);
        Zombie z = EntityType.ZOMBIE.create(level);
        if (z == null) return 0;
        z.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
        ForgeEventFactory.onFinalizeSpawn(z, level, level.getCurrentDifficultyAt(pos), MobSpawnType.COMMAND, null, null);
        z.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        level.addFreshEntity(z);
        ZombieBrain b = SmartZombies.brain(z);
        if (b != null) {
            b.role = role;
            switch (role) {
                case MINER -> b.inv.add(new ItemStack(Items.IRON_PICKAXE));
                case BUILDER -> {
                    b.inv.add(new ItemStack(Items.COBBLESTONE, 64));
                    b.inv.add(new ItemStack(Items.WATER_BUCKET));
                }
                case DEMOLISHER -> {
                    b.inv.add(new ItemStack(Items.TNT, 3));
                    b.inv.add(new ItemStack(Items.FLINT_AND_STEEL));
                }
                case SMITH -> {
                    b.inv.add(new ItemStack(Items.IRON_INGOT, 16));
                    b.inv.add(new ItemStack(Items.OAK_LOG, 4));
                    b.inv.add(new ItemStack(Items.COAL, 4));
                    b.inv.add(new ItemStack(Items.COBBLESTONE, 16));
                }
                case GUARD -> {
                    b.inv.add(new ItemStack(Items.SHIELD));
                    b.inv.add(new ItemStack(Items.IRON_CHESTPLATE));
                    b.inv.add(new ItemStack(Items.IRON_SWORD));
                }
                case HUNTER -> {
                    b.inv.add(new ItemStack(Items.BOW));
                    b.inv.add(new ItemStack(Items.ARROW, 32));
                    b.inv.add(new ItemStack(Items.ENDER_PEARL, 2));
                }
            }
            z.setPersistenceRequired();
        }
        src.sendSuccess(() -> Component.translatable("commands.zombieapokalypse.role.spawned", Component.translatable(role.key())), true);
        return 1;
    }

    private static int hordeNight(CommandContext<CommandSourceStack> ctx) {
        ApocalypseSpawner.forceHordeNight(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.zombieapokalypse.hordenight"), true);
        return 1;
    }

    private static int debug(CommandContext<CommandSourceStack> ctx, boolean on) {
        ZombieBrain.DEBUG_NAMES = on;
        ctx.getSource().sendSuccess(() -> Component.translatable(on ? "commands.zombieapokalypse.debug.on" : "commands.zombieapokalypse.debug.off"), true);
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) {
        ApocalypseData.get(ctx.getSource().getServer()).resetAll();
        Evolution.reset();
        Evolution.init(ctx.getSource().getServer());
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.zombieapokalypse.reset"), true);
        return 1;
    }
}
