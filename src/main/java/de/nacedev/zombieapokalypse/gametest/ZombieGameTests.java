package de.nacedev.zombieapokalypse.gametest;

import de.nacedev.zombieapokalypse.Config;
import de.nacedev.zombieapokalypse.ZombieApokalypse;
import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Role;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.path.BlockInfo;
import de.nacedev.zombieapokalypse.ai.path.TacticalPathfinder;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.task.PortalTask;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import de.nacedev.zombieapokalypse.world.ApocalypseData;
import de.nacedev.zombieapokalypse.world.TimerBar;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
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
    private ZombieGameTests() {}

    private static ZombieBrain brainOf(GameTestHelper helper, Zombie z, Role role) {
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
                + " Knoepfe=" + b.statButtons + " Fehler=" + ZombieBrain.ERRORS;
    }

    private static void reachVillager(GameTestHelper helper, Zombie z, ZombieBrain b, Villager v, String how, BooleanSupplier usedTechnique) {
        helper.succeedWhen(() -> {
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler aufgetreten" + info(z, b));
            boolean near = z.isAlive() && v.isAlive() && z.distanceTo(v) < 2.7;
            boolean hurt = !v.isAlive() || v.getHealth() < v.getMaxHealth();
            helper.assertTrue(near || hurt, "Zombie ist noch nicht beim Dorfbewohner" + info(z, b));
            helper.assertTrue(usedTechnique.getAsBoolean(), "Ziel erreicht, aber nicht durch " + how + info(z, b));
            ZombieApokalypse.LOGGER.info("[ZombieTest] {} geschafft{}", how, info(z, b));
        });
    }

    /** Der Zombie bekommt ein Gehirn und laeuft ohne Fehler. */
    @GameTest(template = "flat", timeoutTicks = 200, batch = "smoke")
    public static void brainWorks(GameTestHelper helper) {
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        ZombieBrain b = brainOf(helper, z);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(b.isActive(), "Gehirn nicht aktiv");
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler" + info(z, b));
            helper.succeed();
        });
    }

    /** Senkrecht nach unten graben zu einem Ziel in einer Hoehle. */
    @GameTest(template = "dig", timeoutTicks = 1200, batch = "dig")
    public static void digsDownToTarget(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(3, 2, 3));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 11, 3));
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
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(9, 2, 3));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 11, 3));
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
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(5, 6, 5));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 5));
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
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(5, 6, 5));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 5));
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
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(10, 4, 2));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 6, 2));
        ZombieBrain b = brainOf(helper, z);
        b.allowClimb = false;
        b.allowDig = false;
        b.inv.add(new ItemStack(Items.COBBLESTONE, 32));
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "Brueckenbau", () -> b.statPlaced >= 3);
    }

    /** Sich durch eine Steinmauer zu einem eingeschlossenen Ziel graben. */
    @GameTest(template = "box", timeoutTicks = 1400, batch = "tunnel")
    public static void tunnelsThroughWall(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(6, 1, 4));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 4));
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
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(6, 1, 4));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 4));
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
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 4));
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
        });
    }

    /** Ein eigenes Netherportal bauen: 10 Obsidian als Rahmen setzen und mit dem Feuerzeug entzuenden. */
    @GameTest(template = "flat", timeoutTicks = 900, batch = "portal")
    public static void buildsNetherPortal(GameTestHelper helper) {
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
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
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(4, 4, 4));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 4));
        z.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ZombieBrain b = brainOf(helper, z);
        b.allowBuild = false;
        b.allowClimb = false;
        b.forceTarget(v);
        reachVillager(helper, z, b, v, "Turm einreissen", () -> b.statUndermined >= 1);
    }

    /** Eisentuer ohne Spitzhacke: den Knopf daneben druecken und durchgehen. */
    @GameTest(template = "box", timeoutTicks = 1200, batch = "button")
    public static void pressesButtonForIronDoor(GameTestHelper helper) {
        BlockPos lower = new BlockPos(4, 1, 4);
        BlockState door = Blocks.IRON_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.EAST)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        helper.setBlock(lower, door);
        helper.setBlock(lower.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.STONE_BUTTON.defaultBlockState()
                .setValue(ButtonBlock.FACE, AttachFace.WALL)
                .setValue(ButtonBlock.FACING, Direction.WEST));
        // Dorfbewohner bleibt hinten im Raum stehen (sonst laeuft er an die Tuer und ist "nah genug")
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(7, 1, 4));
        v.setNoAi(true);
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 4));
        z.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ZombieBrain b = brainOf(helper, z);
        b.allowDig = false;
        b.allowBuild = false;
        b.allowClimb = false;
        b.forceTarget(v);
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == 5) {
                TacticalPathfinder.Caps caps = b.pathCaps();
                TacticalPathfinder pf = new TacticalPathfinder(helper.getLevel(), z.blockPosition(), TacticalPathfinder.attackGoal(v.blockPosition()), caps, 6000);
                for (int i = 0; i < 100 && !pf.finished(); i++) pf.step(1000);
                TacticalPathfinder.Result r = pf.result();
                StringBuilder sb = new StringBuilder();
                if (r != null) for (TacticalPathfinder.Step st : r.steps) sb.append(st.type).append('@').append(st.pos.toShortString()).append(st.breaks.isEmpty() ? "" : "!" + st.breaks.size()).append(' ');
                ZombieApokalypse.LOGGER.info("[ZombieTest] Tuer-Weg: komplett={} schritte=[{}] knoepfe={} graben={} tuerFlags={} zombie={} dorfbewohner={} tuer={} knopf={}",
                        r == null ? "null" : r.complete, sb, caps.canPressButtons, caps.canBreak, BlockInfo.flags(helper.getBlockState(lower)),
                        z.blockPosition().toShortString(), v.blockPosition().toShortString(), helper.absolutePos(lower).toShortString(),
                        helper.absolutePos(new BlockPos(3, 2, 3)).toShortString());
            }
            if (tick[0] % 40 != 0) return;
            TacticalPathfinder.Step st = b.nav.currentStep();
            ZombieApokalypse.LOGGER.info("[ZombieTest] Tuer-Diagnose t={} pos={} y={} ziel={} aufgabe={} absicht={} nav={} taktisch={} unerreichbar={} schritt={} tuerOffen={}",
                    tick[0], z.blockPosition().toShortString(), String.format("%.2f", z.getY()), b.target() == null ? "-" : b.target().blockPosition().toShortString(),
                    b.currentTaskKind(), b.intent(), b.nav.lastStatus(), b.nav.isTactical(), b.nav.isUnreachable(),
                    st == null ? "-" : st.type + " " + st.pos.toShortString() + " breaks=" + st.breaks.size(),
                    helper.getBlockState(lower).getValue(DoorBlock.OPEN));
        });
        reachVillager(helper, z, b, v, "Knopf druecken", () -> b.statButtons >= 1);
    }

    /** Der Schmied gibt seine Ersatz-Ruestung einem Kameraden aus dem Trupp. */
    @GameTest(template = "flat", timeoutTicks = 1600, batch = "team")
    public static void equipsTeammate(GameTestHelper helper) {
        Zombie smith = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 4));
        Zombie mate = helper.spawn(EntityType.ZOMBIE, new BlockPos(6, 2, 4));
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
        });
    }
}
