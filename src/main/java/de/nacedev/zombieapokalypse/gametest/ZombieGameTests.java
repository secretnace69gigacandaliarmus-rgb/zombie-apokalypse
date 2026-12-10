package de.nacedev.zombieapokalypse.gametest;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ZombieApokalypse;
import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Role;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.task.PortalTask;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import de.nacedev.zombieapokalypse.world.ApocalypseData;
import de.nacedev.zombieapokalypse.world.TimerBar;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.function.BooleanSupplier;

/**
 * Automatische Tests, die auf GitHub in einer echten Minecraft-Welt laufen.
 * Jeder Test prueft nicht nur das Ergebnis, sondern auch, dass der Zombie es auf die erwartete Art geschafft hat.
 */
@GameTestHolder(ZombieApokalypse.MODID)
@PrefixGameTestTemplate(false)
public final class ZombieGameTests {
    // Hinweis: In 1.20.1 liegt die Teststruktur einen Block ueber dem Test-Ursprung.
    // Strukturschicht L entspricht also y = L + 1 in den Positionen unten (Boden = Schicht 0 -> Stehen auf y = 2).

    private ZombieGameTests() {}

    /** Haelt die Chunks des Testbereichs geladen, damit benachbarte Tests sie nicht entladen. */
    private static void keepLoaded(GameTestHelper helper) {
        BlockPos a = helper.absolutePos(new BlockPos(-4, 0, -4));
        BlockPos c = helper.absolutePos(new BlockPos(16, 0, 16));
        int minX = Math.min(a.getX(), c.getX()) >> 4, maxX = Math.max(a.getX(), c.getX()) >> 4;
        int minZ = Math.min(a.getZ(), c.getZ()) >> 4, maxZ = Math.max(a.getZ(), c.getZ()) >> 4;
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) helper.getLevel().setChunkForced(cx, cz, true);
        }
    }

    private static ZombieBrain brainOf(GameTestHelper helper, Zombie z, Role role) {
        keepLoaded(helper);
        ZombieBrain b = SmartZombies.brain(z);
        if (b == null) {
            helper.fail("Zombie hat kein Gehirn");
            throw new IllegalStateException("kein Gehirn");
        }
        b.levelOverride = 10;
        b.allowEconomy = false;
        b.role = role;
        return b;
    }

    private static ZombieBrain brainOf(GameTestHelper helper, Zombie z) {
        return brainOf(helper, z, Role.HUNTER);
    }

    private static String info(Zombie z, ZombieBrain b) {
        return " | Zombie bei " + z.blockPosition() + " Absicht=" + b.intent() + " Aufgabe=" + b.currentTaskKind()
                + " Nav=" + b.nav.lastStatus() + " abgebaut=" + b.statBroken + " gesetzt=" + b.statPlaced
                + " geklettert=" + b.statClimbs + " TNT=" + b.statTnt + " eingerissen=" + b.statUndermined
                + " Knoepfe=" + b.statButtons + " Fehler=" + ZombieBrain.ERRORS + " Verlauf=[" + b.trace() + "]";
    }

    private static void reachVillager(GameTestHelper helper, Zombie z, ZombieBrain b, Villager v, String how, BooleanSupplier usedTechnique) {
        helper.succeedWhen(() -> {
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler aufgetreten" + info(z, b));
            // "Nah" zaehlt nur ohne Wand dazwischen
            boolean near = z.isAlive() && v.isAlive() && z.distanceTo(v) < 2.7 && z.hasLineOfSight(v);
            boolean hurt = !v.isAlive() || v.getHealth() < v.getMaxHealth();
            helper.assertTrue(near || hurt, "Zombie ist noch nicht beim Dorfbewohner" + info(z, b) + where(helper, z, v));
            helper.assertTrue(usedTechnique.getAsBoolean(), "Ziel erreicht, aber nicht durch " + how + info(z, b) + where(helper, z, v));
            ZombieApokalypse.LOGGER.info("[ZombieTest] {} geschafft{}", how, info(z, b));
            cleanup(z, v);
        });
    }

    /** Positionen relativ zur Teststruktur (Schicht = y - 1) und Zustand des Dorfbewohners. */
    private static String where(GameTestHelper helper, Zombie z, Villager v) {
        BlockPos o = helper.absolutePos(BlockPos.ZERO);
        return " | rel: Zombie " + z.blockPosition().subtract(o).toShortString() + " Dorfbewohner " + v.blockPosition().subtract(o).toShortString()
                + " Abstand=" + String.format("%.1f", z.distanceTo(v)) + " Sicht=" + z.hasLineOfSight(v) + victim(v);
    }

    /** Was ist mit dem Dorfbewohner passiert? */
    private static String victim(Villager v) {
        DamageSource src = v.getLastDamageSource();
        return " | Dorfbewohner: lebt=" + v.isAlive() + " leben=" + v.getHealth() + " bei " + v.blockPosition().toShortString()
                + " schaden=" + (src == null ? "-" : src.getMsgId() + (src.getEntity() == null ? "" : " von " + src.getEntity().getName().getString()
                + " bei " + src.getEntity().blockPosition().toShortString()));
    }

    /** Nach dem Test die eigenen Mobs entfernen, damit sie nicht in spaeteren Tests herumlaufen. */
    private static void cleanup(Entity... entities) {
        for (Entity e : entities) {
            if (e != null && !e.isRemoved()) e.discard();
        }
    }

    /** Der Zombie bekommt ein Gehirn und laeuft ohne Fehler. */
    @GameTest(template = "flat", timeoutTicks = 200, batch = "smoke")
    public static void brainWorks(GameTestHelper helper) {
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 3, 4));
        ZombieBrain b = brainOf(helper, z);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(b.isActive(), "Gehirn nicht aktiv");
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler" + info(z, b));
            cleanup(z);
            helper.succeed();
        });
    }

    /** Senkrecht nach unten graben zu einem Ziel in einer Hoehle. */
    @GameTest(template = "dig", timeoutTicks = 1200, batch = "dig")
    public static void digsDownToTarget(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(3, 3, 3));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 12, 3));
        z.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
        ZombieBrain b = brainOf(helper, z);
        b.allowBuild = false;
        b.allowClimb = false;
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "Graben nach unten", () -> b.statBroken >= 5);
    }

    /** Schraeg nach unten graben (Schacht + Tunnel/Treppe) zu einer entfernten Hoehle. */
    @GameTest(template = "dig2", timeoutTicks = 1600, batch = "dig2")
    public static void digsDiagonallyToTarget(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(9, 3, 3));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 12, 3));
        z.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
        ZombieBrain b = brainOf(helper, z);
        b.allowBuild = false;
        b.allowClimb = false;
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "Graben zur entfernten Hoehle", () -> b.statBroken >= 6);
    }

    /** Ohne Klettern: eine Saeule bauen, um auf einen Turm zu kommen. */
    @GameTest(template = "pillar", timeoutTicks = 1400, batch = "pillar")
    public static void pillarsUpToTarget(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(5, 7, 5));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 5));
        ZombieBrain b = brainOf(helper, z);
        b.allowClimb = false;
        b.allowDig = false;
        b.inv.add(new ItemStack(Items.COBBLESTONE, 32));
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "Saeulenbau", () -> b.statPlaced >= 4);
    }

    /** Ohne Bloecke: die Wand hochklettern. */
    @GameTest(template = "pillar", timeoutTicks = 1400, batch = "climb")
    public static void climbsUpToTarget(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(5, 7, 5));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 5));
        ZombieBrain b = brainOf(helper, z);
        b.allowBuild = false;
        b.allowDig = false;
        b.allowClimb = true;
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "Klettern", () -> b.statClimbs >= 4);
    }

    /** Ueber einen Abgrund eine Bruecke bauen. */
    @GameTest(template = "gap", timeoutTicks = 1400, batch = "bridge")
    public static void bridgesGap(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(10, 5, 2));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 7, 2));
        ZombieBrain b = brainOf(helper, z);
        b.allowClimb = false;
        b.allowDig = false;
        b.inv.add(new ItemStack(Items.COBBLESTONE, 32));
        b.forceTarget(v);
        // 4 Bloecke Abgrund: ohne Bruecke nicht zu schaffen (Sprint-Sprung schafft hoechstens 2)
        reachVillager(helper, z, b, v, "Brueckenbau", () -> b.statPlaced >= 2);
    }

    /** Sich durch eine Steinmauer zu einem eingeschlossenen Ziel graben. */
    @GameTest(template = "box", timeoutTicks = 1400, batch = "tunnel")
    public static void tunnelsThroughWall(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(6, 2, 4));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 4));
        z.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_PICKAXE));
        ZombieBrain b = brainOf(helper, z);
        b.allowBuild = false;
        b.allowClimb = false;
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "Tunnel", () -> b.statBroken >= 1);
    }

    /** Ohne Graben/Bauen/Klettern: TNT an die Bunkerwand legen und sprengen. */
    @GameTest(template = "box", timeoutTicks = 1600, batch = "tnt")
    public static void breachesWithTnt(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(6, 2, 4));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 4));
        ZombieBrain b = brainOf(helper, z, Role.DEMOLISHER);
        b.allowBuild = false;
        b.allowClimb = false;
        b.allowDig = false;
        b.inv.add(new ItemStack(Items.TNT, 2));
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "TNT-Sprengung", () -> b.statTnt >= 1);
    }

    /** Selbst ausruesten: Holz -> Werkbank -> Werkzeug -> Stein abbauen -> Ofen -> Eisen schmelzen -> Eisenschwert. */
    @GameTest(template = "flat", timeoutTicks = 4000, batch = "economy")
    public static void craftsIronSword(GameTestHelper helper) {
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 3, 4));
        z.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ZombieBrain b = brainOf(helper, z);
        b.allowEconomy = true;
        b.inv.add(new ItemStack(Items.OAK_LOG, 3));
        b.inv.add(new ItemStack(Items.COBBLESTONE, 6));
        b.inv.add(new ItemStack(Items.RAW_IRON, 3));
        b.inv.add(new ItemStack(Items.COAL, 2));
        helper.succeedWhen(() -> {
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler aufgetreten" + info(z, b));
            boolean has = z.getMainHandItem().is(Items.IRON_SWORD) || b.inv.has(Items.IRON_SWORD);
            helper.assertTrue(has, "Noch kein Eisenschwert. Rucksack: " + b.inv.nonEmpty() + " Hand: " + z.getMainHandItem()
                    + " Waffe-Stufe: " + Gear.bestTier(b, Gear.Slot.WEAPON) + info(z, b));
            helper.assertTrue(b.statSmelted >= 1 && b.statCrafted >= 3, "Eisenschwert ohne Schmelzen/Craften?" + info(z, b));
            ZombieApokalypse.LOGGER.info("[ZombieTest] Selbst ausgeruestet: {} Rezepte gecraftet, {} Erze geschmolzen{}", b.statCrafted, b.statSmelted, info(z, b));
            cleanup(z);
        });
    }

    /** Ein eigenes Netherportal bauen: 10 Obsidian als Rahmen setzen und mit dem Feuerzeug entzuenden. */
    @GameTest(template = "flat", timeoutTicks = 900, batch = "portal")
    public static void buildsNetherPortal(GameTestHelper helper) {
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 3, 1));
        ZombieBrain b = brainOf(helper, z);
        b.testFrozen = true;
        b.inv.add(new ItemStack(Items.OBSIDIAN, 10));
        b.inv.add(new ItemStack(Items.FLINT_AND_STEEL));
        PortalTask.PortalBuilder builder = new PortalTask.PortalBuilder(b);
        int[] result = {0};
        helper.onEachTick(() -> {
            if (result[0] == 0) result[0] = builder.tick();
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler aufgetreten" + info(z, b));
            helper.assertTrue(builder.inside != null, "Kein Bauplatz fuer das Portal gefunden" + info(z, b));
            helper.assertTrue(result[0] >= 0, "Portalbau gescheitert, Obsidian uebrig: " + b.inv.count(Items.OBSIDIAN) + info(z, b));
            helper.assertTrue(result[0] == 1 && helper.getLevel().getBlockState(builder.inside).is(Blocks.NETHER_PORTAL),
                    "Noch kein Portal, Obsidian uebrig: " + b.inv.count(Items.OBSIDIAN) + info(z, b));
            ZombieApokalypse.LOGGER.info("[ZombieTest] Netherportal gebaut und entzuendet bei {}{}", builder.inside, info(z, b));
            cleanup(z);
        });
    }

    /** Der Timer: alle 30 Minuten Spielzeit eine Stufe, Countdown stimmt. */
    @GameTest(template = "flat", timeoutTicks = 40, batch = "timer")
    public static void evolutionTimer(GameTestHelper helper) {
        int start = Config.START_LEVEL.get();
        int max = Config.MAX_LEVEL.get();
        int per = Config.MINUTES_PER_LEVEL.get();
        helper.assertTrue(per == 30, "Timer sollte standardmaessig 30 Minuten sein, ist " + per);
        helper.assertTrue(ApocalypseData.computeLevel(0) == start, "Start-Stufe falsch: " + ApocalypseData.computeLevel(0));
        helper.assertTrue(ApocalypseData.computeLevel(29.9) == start, "Nach 29,9 Minuten schon aufgestiegen");
        helper.assertTrue(ApocalypseData.computeLevel(30) == start + 1, "Nach 30 Minuten nicht aufgestiegen");
        helper.assertTrue(ApocalypseData.computeLevel(75) == start + 2, "Nach 75 Minuten nicht Stufe " + (start + 2));
        helper.assertTrue(ApocalypseData.computeLevel(100000) == max, "Maximum nicht eingehalten");
        ApocalypseData d = new ApocalypseData();
        d.points = 10;
        helper.assertTrue(Math.abs(d.minutesToNext() - 20) < 1e-6, "Countdown falsch: " + d.minutesToNext());
        helper.assertTrue("20:00".equals(TimerBar.formatMinutes(d.minutesToNext())), "Anzeige falsch: " + TimerBar.formatMinutes(d.minutesToNext()));
        helper.assertTrue("1:05:00".equals(TimerBar.formatMinutes(65)), "Anzeige ueber eine Stunde falsch: " + TimerBar.formatMinutes(65));
        ZombieApokalypse.LOGGER.info("[ZombieTest] Timer: alle {} Minuten eine Stufe, Countdown {}", per, TimerBar.formatMinutes(d.minutesToNext()));
        helper.succeed();
    }

    /** Ziel steht oben auf einer schmalen Saeule: den Block unter seinen Fuessen wegschlagen statt hochzuklettern. */
    @GameTest(template = "tower", timeoutTicks = 900, batch = "undermine")
    public static void underminesTower(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(4, 5, 4));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 4));
        z.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ZombieBrain b = brainOf(helper, z);
        b.allowBuild = false;
        b.allowClimb = false;
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "Turm einreissen", () -> b.statUndermined >= 1);
    }

    /** Eisentuer ohne Spitzhacke: den Knopf daneben druecken und durchgehen. */
    @GameTest(template = "irondoor", timeoutTicks = 1200, batch = "button")
    public static void pressesButtonForIronDoor(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(6, 2, 4));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 4));
        z.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ZombieBrain b = brainOf(helper, z);
        b.allowDig = false;
        b.allowBuild = false;
        b.allowClimb = false;
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "Knopf druecken", () -> b.statButtons >= 1);
    }

    /** Der Schmied gibt seine Ersatz-Ruestung einem Kameraden aus dem Trupp. */
    @GameTest(template = "flat", timeoutTicks = 1600, batch = "team")
    public static void equipsTeammate(GameTestHelper helper) {
        Zombie smith = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 3, 4));
        Zombie mate = helper.spawn(EntityType.ZOMBIE, new BlockPos(6, 3, 4));
        smith.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        mate.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        ZombieBrain a = brainOf(helper, smith, Role.SMITH);
        ZombieBrain m = brainOf(helper, mate, Role.HUNTER);
        a.inv.add(new ItemStack(Items.IRON_CHESTPLATE));
        helper.succeedWhen(() -> {
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler aufgetreten" + info(smith, a));
            helper.assertTrue(mate.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE),
                    "Kamerad hat noch keinen Brustpanzer" + info(smith, a) + " / Kamerad:" + info(mate, m));
            helper.assertTrue(a.statDelivered >= 1, "Brustpanzer nicht vom Schmied?" + info(smith, a));
            ZombieApokalypse.LOGGER.info("[ZombieTest] Schmied hat Kamerad ausgeruestet{}", info(smith, a));
            cleanup(smith, mate);
        });
    }
}
